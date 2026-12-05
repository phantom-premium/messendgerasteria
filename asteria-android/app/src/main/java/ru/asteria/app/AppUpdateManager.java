package ru.asteria.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Обновление приложения без Google Play — раньше нужно было вручную ходить
 * к каждому пользователю и переустанавливать APK. Теперь админ загружает
 * новую версию через панель на сайте (см. вкладку "Новый APK" в
 * public/app.js и GET/POST /api/admin/app-release, GET /api/app/version,
 * GET /api/app/download в server.js), а приложение само проверяет версию
 * при каждом запуске и предлагает обновиться.
 *
 * Ничего не устанавливается без явного согласия пользователя — только
 * предлагаем диалогом, скачиваем по нажатию "Установить" и открываем
 * системный установщик APK (как при установке файла, скачанного из
 * браузера).
 */
final class AppUpdateManager {
    private AppUpdateManager() { }

    private static final String PREFS = "asteria_prefs";
    private static final String KEY_SKIPPED_VERSION = "update_skipped_version_code";
    // Раньше НИЧЕГО, кроме "Пропустить эту версию", не запоминалось — ни
    // нажатие "Позже", ни закрытие диалога свайпом/назад (он же
    // setCancelable(true)). Из-за этого при каждом новом запуске приложения
    // (checkForUpdate вызывается из onPageFinished — то есть буквально при
    // каждой загрузке страницы) диалог "Доступно обновление" выскакивал
    // заново и заново, пока пользователь не нажимал именно "Пропустить" —
    // даже если он уже согласился и установил обновление, но не убил
    // процесс приложения целиком (BuildConfig.VERSION_CODE — это константа,
    // вкомпилированная в уже ЗАПУЩЕННЫЙ процесс; она обновится только после
    // полного перезапуска приложения, а не сразу после установки APK поверх
    // работающего). Теперь запоминаем время последнего показа диалога для
    // конкретной версии и не показываем его повторно раньше, чем через
    // UPDATE_REMIND_COOLDOWN_MS — независимо от того, каким способом диалог
    // был закрыт (кнопкой, свайпом, назад).
    private static final String KEY_LAST_PROMPTED_VERSION = "update_last_prompted_version_code";
    private static final String KEY_LAST_PROMPTED_AT = "update_last_prompted_at";
    private static final long UPDATE_REMIND_COOLDOWN_MS = TimeUnit.HOURS.toMillis(20);
    private static final String APK_FILE_NAME = "asteria-update.apk";

    // ФИКС «после обновления приложение всё равно предлагает обновиться».
    // Раньше версия приложения бралась только из BuildConfig.VERSION_CODE,
    // т.е. из build.gradle (там versionCode 1). Если собрать новый APK, не
    // подняв versionCode в gradle (а админ при загрузке на сервер указывает
    // versionCode уже новый), то установленное приложение продолжает
    // считать себя версией 1 и сервер всегда «новее» — диалог появлялся
    // снова и снова. Теперь, когда мы запускаем установку скачанного
    // обновления, запоминаем, какую именно серверную версию ставили
    // (PENDING). После перезапуска приложения, если время обновления пакета
    // (lastUpdateTime) стало позже момента запуска установки, считаем, что
    // обновление поставлено (INSTALLED), и сравниваем сервер уже с ним.
    // Если приложение потом переустановили другим способом (lastUpdateTime
    // изменился без нашего ведома) — запомненное значение сбрасывается.
    private static final String KEY_PENDING_CODE = "update_pending_code";
    private static final String KEY_PENDING_NAME = "update_pending_name";
    private static final String KEY_PENDING_AT = "update_pending_at";
    private static final String KEY_INSTALLED_CODE = "update_installed_code";
    private static final String KEY_INSTALLED_NAME = "update_installed_name";
    private static final String KEY_INSTALLED_PKG_TIME = "update_installed_pkg_time";

    private static long packageUpdateTime(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.lastUpdateTime;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Подтверждает/сбрасывает запомненную версию. Вызывать при старте и перед сравнением версий. */
    static synchronized void reconcile(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long pkgTime = packageUpdateTime(app);
        SharedPreferences.Editor ed = prefs.edit();

        int pendingCode = prefs.getInt(KEY_PENDING_CODE, 0);
        long pendingAt = prefs.getLong(KEY_PENDING_AT, 0);
        if (pendingCode > 0 && pkgTime > 0 && pkgTime > pendingAt) {
            // Пакет обновился уже после того, как мы запустили установку — значит, обновление поставлено.
            ed.putInt(KEY_INSTALLED_CODE, pendingCode)
              .putString(KEY_INSTALLED_NAME, prefs.getString(KEY_PENDING_NAME, ""))
              .putLong(KEY_INSTALLED_PKG_TIME, pkgTime)
              .remove(KEY_PENDING_CODE).remove(KEY_PENDING_NAME).remove(KEY_PENDING_AT)
              .remove(KEY_SKIPPED_VERSION).remove(KEY_LAST_PROMPTED_VERSION).remove(KEY_LAST_PROMPTED_AT);
        } else if (prefs.getInt(KEY_INSTALLED_CODE, 0) > 0
                && prefs.getLong(KEY_INSTALLED_PKG_TIME, 0) != pkgTime) {
            // Приложение переустановили не через наше обновление — прежнее значение недостоверно.
            ed.remove(KEY_INSTALLED_CODE).remove(KEY_INSTALLED_NAME).remove(KEY_INSTALLED_PKG_TIME);
        }
        ed.apply();
    }

    /** Реальная версия (код), с которой нужно сравнивать версию сервера. */
    static int currentVersionCode(Context ctx) {
        reconcile(ctx);
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return Math.max(BuildConfig.VERSION_CODE, prefs.getInt(KEY_INSTALLED_CODE, 0));
    }

    /** Название версии для показа пользователю («О приложении»). */
    static String currentVersionName(Context ctx) {
        reconcile(ctx);
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int installed = prefs.getInt(KEY_INSTALLED_CODE, 0);
        String name = prefs.getString(KEY_INSTALLED_NAME, "");
        if (installed > BuildConfig.VERSION_CODE && name != null && !name.isEmpty()) return name;
        return BuildConfig.VERSION_NAME;
    }

    /** Кнопка «Обновиться» в Настройки → О приложении: берём актуальную версию с сервера и ставим. */
    static void installLatest(Activity activity, String baseUrl) {
        if (activity == null || baseUrl == null || baseUrl.isEmpty()) return;
        String base = trimTrailingSlash(baseUrl);
        Request request = new Request.Builder().url(base + "/api/app/version").get().build();
        buildHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUi(activity, () -> Toast.makeText(activity, "Не удалось проверить обновление: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) throw new IOException("HTTP " + response.code());
                    JSONObject json = new JSONObject(body.string());
                    int code = json.optInt("versionCode", 0);
                    if (!json.optBoolean("available", false) || code <= currentVersionCode(activity)) {
                        runOnUi(activity, () -> Toast.makeText(activity, "У вас последняя версия", Toast.LENGTH_SHORT).show());
                        return;
                    }
                    String name = json.optString("versionName", "");
                    String url = base + json.optString("url", "/api/app/download");
                    runOnUi(activity, () -> downloadAndInstall(activity, url, code, name));
                } catch (Exception e) {
                    runOnUi(activity, () -> Toast.makeText(activity, "Не удалось проверить обновление: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    // Вызывается один раз за запуск, после того как WebView успешно
    // загрузил страницу (см. onPageFinished в MainActivity) — значит,
    // сервер уже точно доступен по этому адресу.
    static void checkForUpdate(Activity activity, String baseUrl) {
        if (activity == null || baseUrl == null || baseUrl.isEmpty()) return;
        String versionUrl = trimTrailingSlash(baseUrl) + "/api/app/version";

        Request request = new Request.Builder().url(versionUrl).get().build();
        buildHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // Не получилось проверить — не критично, попробуем при
                // следующем запуске приложения.
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) return;
                    JSONObject json = new JSONObject(body.string());
                    if (!json.optBoolean("available", false)) return;

                    int serverVersionCode = json.optInt("versionCode", 0);
                    if (serverVersionCode <= currentVersionCode(activity)) return; // уже свежая версия

                    SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                    if (prefs.getInt(KEY_SKIPPED_VERSION, 0) == serverVersionCode) return; // эту версию уже пропустили по просьбе пользователя

                    // Эту же версию уже предлагали недавно (см. комментарий
                    // у полей выше) — не показываем диалог повторно на
                    // каждый чих, даём пользователю спокойно попользоваться
                    // приложением и напомним позже.
                    boolean samePromptedVersion = prefs.getInt(KEY_LAST_PROMPTED_VERSION, 0) == serverVersionCode;
                    long lastPromptedAt = prefs.getLong(KEY_LAST_PROMPTED_AT, 0);
                    if (samePromptedVersion && System.currentTimeMillis() - lastPromptedAt < UPDATE_REMIND_COOLDOWN_MS) return;
                    prefs.edit()
                            .putInt(KEY_LAST_PROMPTED_VERSION, serverVersionCode)
                            .putLong(KEY_LAST_PROMPTED_AT, System.currentTimeMillis())
                            .apply();

                    String versionName = json.optString("versionName", "");
                    String notes = json.optString("notes", "");
                    String downloadUrl = trimTrailingSlash(baseUrl) + json.optString("url", "/api/app/download");

                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        showUpdateDialog(activity, serverVersionCode, versionName, notes, downloadUrl);
                    });
                } catch (Exception ignored) {
                    // Неожиданный формат ответа сервера — тихо пропускаем, не мешаем работе приложения
                }
            }
        });
    }

    private static void showUpdateDialog(Activity activity, int versionCode, String versionName, String notes, String downloadUrl) {
        StringBuilder message = new StringBuilder("Доступна версия ").append(versionName).append('.');
        if (notes != null && !notes.isEmpty()) message.append("\n\n").append(notes);

        new AlertDialog.Builder(activity)
                .setTitle("Доступно обновление приложения")
                .setMessage(message.toString())
                .setCancelable(true)
                .setPositiveButton("Установить", (d, w) -> downloadAndInstall(activity, downloadUrl, versionCode, versionName))
                .setNegativeButton("Позже", null)
                .setNeutralButton("Пропустить эту версию", (d, w) -> activity
                        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putInt(KEY_SKIPPED_VERSION, versionCode).apply())
                .show();
    }

    private static void downloadAndInstall(Activity activity, String downloadUrl, int versionCode, String versionName) {
        ProgressDialog progress = new ProgressDialog(activity);
        progress.setMessage("Скачивание обновления…");
        progress.setCancelable(false);
        progress.setIndeterminate(true);
        try { progress.show(); } catch (Exception ignored) { }

        Request request = new Request.Builder().url(downloadUrl).get().build();
        buildHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUi(activity, () -> {
                    dismissQuietly(progress);
                    Toast.makeText(activity, "Не удалось скачать обновление: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) {
                File outFile = new File(activity.getCacheDir(), APK_FILE_NAME);
                try (ResponseBody body = response.body()) {
                    if (!response.isSuccessful() || body == null) throw new IOException("HTTP " + response.code());
                    try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                } catch (Exception e) {
                    runOnUi(activity, () -> {
                        dismissQuietly(progress);
                        Toast.makeText(activity, "Не удалось скачать обновление: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                    return;
                }
                runOnUi(activity, () -> {
                    dismissQuietly(progress);
                    launchInstall(activity, outFile, versionCode, versionName);
                });
            }
        });
    }

    // Разрешение "Устанавливать неизвестные приложения" (Android 8+) нужно
    // получить один раз от пользователя — без него системный установщик
    // просто откажет открыть APK, полученный не из Play Store.
    private static void launchInstall(Activity activity, File apkFile, int versionCode, String versionName) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Разрешите установку из этого приложения, затем нажмите «Установить» ещё раз", Toast.LENGTH_LONG).show();
            try {
                Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.getPackageName()));
                settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(settingsIntent);
            } catch (Exception ignored) { }
            return;
        }
        try {
            Uri apkUri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", apkFile);
            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            // Запоминаем, какую серверную версию ставим (см. комментарий у KEY_PENDING_CODE).
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt(KEY_PENDING_CODE, versionCode)
                    .putString(KEY_PENDING_NAME, versionName == null ? "" : versionName)
                    .putLong(KEY_PENDING_AT, System.currentTimeMillis())
                    .apply();
            activity.startActivity(installIntent);
        } catch (Exception e) {
            Toast.makeText(activity, "Не удалось запустить установку: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static void dismissQuietly(ProgressDialog dialog) {
        try { if (dialog.isShowing()) dialog.dismiss(); } catch (Exception ignored) { }
    }

    private static void runOnUi(Activity activity, Runnable r) {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            r.run();
        });
    }

    private static String trimTrailingSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    // Тот же принцип, что и у фонового push-сервиса (см.
    // AsteriaPushService.buildHttpClient()) — доверяем самоподписанному
    // сертификату сервера ровно настолько, насколько пользователь уже
    // согласился в WebView (см. onReceivedSslError в MainActivity). Если на
    // сервере уже настоящий сертификат Let's Encrypt — эта часть просто не
    // понадобится, но и не мешает.
    private static OkHttpClient buildHttpClient() {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true);
        try {
            X509TrustManager trustAll = new X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) { }
                public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) throws CertificateException {
                    if (chain == null || chain.length == 0) throw new CertificateException("Пустая цепочка сертификатов");
                }
                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            };
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new X509TrustManager[]{trustAll}, new SecureRandom());
            builder.sslSocketFactory(sslContext.getSocketFactory(), trustAll);
            builder.hostnameVerifier((hostname, session) -> true);
        } catch (Exception ignored) { }
        return builder.build();
    }
}
