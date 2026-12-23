package ru.asteria.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import androidx.core.app.ActivityCompat;
import org.json.JSONObject;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * Мост JS -> Android.
 *
 * Раньше здесь же показывалось системное уведомление (show()) — обычный
 * android.webkit.WebView не реализует Web Notifications API, поэтому без
 * этого моста notifyNewMessage() в app.js не мог показать ничего, ни в
 * фоне, ни даже пока страница была открыта.
 *
 * Показ уведомлений теперь полностью взял на себя AsteriaPushService — у
 * него собственное WebSocket-соединение с сервером, которое живёт в
 * foreground-сервисе независимо от того, открыт ли сейчас WebView (и
 * переживает закрытие приложения — то, ради чего раньше был нужен
 * Firebase). Чтобы сервис не показывал уведомление о чате, который
 * пользователь и так смотрит на экране, страница сообщает об этом через
 * setActiveConversation() — см. reportActiveChatToNative() в public/app.js.
 */
public class WebAppInterface {
    private final Context appContext;
    private final Activity activity;

    public WebAppInterface(Activity activity) {
        this.activity = activity;
        this.appContext = activity.getApplicationContext();
    }

    /**
     * @param conversationId id открытого сейчас чата, либо "" если сейчас
     *                       не в разделе "Чаты" ни в одном конкретном чате.
     */
    @JavascriptInterface
    public void setActiveConversation(String conversationId) {
        AppState.activeConversationId = conversationId == null ? "" : conversationId;
    }

    /**
     * Скачивание фото/видео из чата (кнопка "⬇" в лайтбоксе, см.
     * downloadCurrentLightboxMedia() в public/app.js).
     *
     * ФИКС ("Загрузка начата" и файл так и не появляется): раньше файл качал
     * системный android.app.DownloadManager — отдельный процесс со своим
     * TLS-стеком, который ничего не знает про self-signed/ещё не
     * провалидированный сертификат сервера, даже если пользователь уже
     * согласился ему доверять внутри WebView (см. onReceivedSslError в
     * MainActivity). DownloadManager.enqueue() при этом не бросает ошибку
     * сразу — она проявляется только асинхронно, на самом TLS-рукопожатии,
     * без единого сообщения об ошибке. Подробный разбор — см. FileDownloader.
     */
    @JavascriptInterface
    public void downloadMedia(String url, String filename, String mimeType) {
        boolean isVideo = mimeType != null && mimeType.startsWith("video/");
        String safeName = (filename == null || filename.isEmpty()) ? ("asteria-" + System.currentTimeMillis()) : filename;
        FileDownloader.download(appContext, activity, url, safeName, mimeType, isVideo ? "video" : "image");
    }

    /**
     * ФИКС "верх/низ экрана не совпадают с выбранной внутри приложения
     * темой" (например: у пользователя светлая тема чата, а системная
     * панель навигации внизу экрана остаётся чёрной). Раньше цвет
     * статус-бара и панели навигации был жёстко зашит в нативном коде и
     * никогда не менялся — теперь сама веб-страница при каждой смене темы
     * И при открытии/закрытии конкретного чата (см. updateNativeSystemBars()
     * в public/app.js) сообщает сюда РЕАЛЬНЫЙ отрисованный цвет верхней и
     * нижней панели текущего экрана — верхней шапки с именем собеседника
     * (или общего фона в списке чатов) и нижнего поля ввода — и системные
     * панели перекрашиваются под них в реальном времени. Верх и низ могут
     * отличаться друг от друга, поэтому оба цвета передаются раздельно.
     *
     * @param topColorHex      цвет верхней панели, формат "#RRGGBB" (или null/некорректный — не трогаем статус-бар)
     * @param bottomColorHex   цвет нижней панели, формат "#RRGGBB" (или null/некорректный — не трогаем панель навигации)
     * @param topLightIcons    true — значки статус-бара делаем светлыми (тёмный фон сверху)
     * @param bottomLightIcons true — значки панели навигации делаем светлыми (тёмный фон снизу)
     */
    @JavascriptInterface
    public void setSystemBarColors(String topColorHex, String bottomColorHex, boolean topLightIcons, boolean bottomLightIcons) {
        if (activity == null) return;
        Integer topColor = safeParseColor(topColorHex);
        Integer bottomColor = safeParseColor(bottomColorHex);
        if (topColor == null && bottomColor == null) return;
        activity.runOnUiThread(() -> {
            Window window = activity.getWindow();
            if (window == null) return;
            if (topColor != null) window.setStatusBarColor(topColor);
            if (bottomColor != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.setNavigationBarColor(bottomColor);
            }
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
            if (controller != null) {
                // "lightIcons" в нашем смысле (светлые значки для тёмного
                // фона) — это ИНВЕРСИЯ isAppearanceLightStatusBars/
                // isAppearanceLightNavigationBars ("true" там означает
                // "тёмные значки для светлого фона", а не наоборот).
                if (topColor != null) controller.setAppearanceLightStatusBars(!topLightIcons);
                if (bottomColor != null) controller.setAppearanceLightNavigationBars(!bottomLightIcons);
            }
        });
    }

    /** true — у телефона есть сеть (см. NetUtil). Страница использует это для плашки «Ожидание сети». */
    @JavascriptInterface
    public boolean isOnline() {
        return NetUtil.isOnline(appContext);
    }

    // ---------------- AirPin (связь без интернета через mesh) ----------------
    // Вся криптография и очередь — в public/airpin.js; здесь только мост к
    // нативному транспорту AirPinService (Nearby Connections).

    static final int REQ_AIRPIN = 3001;

    private void bindAirPinSink() {
        AirPinService.sink = (type, json) -> activity.runOnUiThread(() -> {
            WebView w = activity.findViewById(R.id.webView);
            if (w == null) return;
            w.evaluateJavascript("window.AirPinNative&&window.AirPinNative.onEvent("
                    + JSONObject.quote(type) + "," + JSONObject.quote(json) + ")", null);
        });
    }

    /** true — на устройстве есть Google Play Services (нужны Nearby Connections). */
    @JavascriptInterface
    public boolean airpinAvailable() {
        try {
            return com.google.android.gms.common.GoogleApiAvailability.getInstance()
                    .isGooglePlayServicesAvailable(appContext) == com.google.android.gms.common.ConnectionResult.SUCCESS;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Включить AirPin для пользователя userId. since — время последнего известного сообщения (мс). */
    @JavascriptInterface
    public void airpinStart(String userId, long since) {
        if (userId == null || userId.isEmpty()) return;
        bindAirPinSink();
        appContext.getSharedPreferences(AirPinService.PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(AirPinService.KEY_ENABLED, true)
                .putString(AirPinService.KEY_USER_ID, userId)
                .putLong(AirPinService.KEY_SINCE, since).apply();
        if (AirPinService.hasPermissions(appContext)) {
            AirPinService.start(appContext, userId, since);
        } else {
            activity.runOnUiThread(() -> ActivityCompat.requestPermissions(activity, AirPinService.requiredPermissions(), REQ_AIRPIN));
        }
    }

    @JavascriptInterface
    public void airpinStop() {
        AirPinService.stop(appContext);
    }

    /** Страница загрузилась: подключаем приёмник событий и отдаём накопленное. */
    @JavascriptInterface
    public void airpinAttach() {
        bindAirPinSink();
        AirPinService s = AirPinService.instance;
        if (s != null) s.replayToPage();
    }

    /** Отправить в mesh конверт, созданный на этом устройстве. */
    @JavascriptInterface
    public boolean airpinSend(String envelopeJson) {
        AirPinService s = AirPinService.instance;
        if (s == null) return false;
        s.injectLocal(envelopeJson);
        return true;
    }

    /** Страница обработала конверт (расшифровала или он ей не нужен). */
    @JavascriptInterface
    public void airpinConsumed(String id) {
        AirPinService s = AirPinService.instance;
        if (s != null) s.markConsumed(id);
    }

    @JavascriptInterface
    public void airpinSince(long since) {
        AirPinService s = AirPinService.instance;
        if (s != null) s.setSince(since);
    }

    @JavascriptInterface
    public String airpinStatus() {
        AirPinService s = AirPinService.instance;
        return s == null ? "{\"running\":false}" : s.statusJson();
    }

    // ---------------- Кеш (Настройки → Данные и память; только в Android-приложении) ----------------

    /** JSON {"cacheBytes":N,"limitMb":M} — размер кеша приложения и выбранный лимит (0 — без лимита). */
    @JavascriptInterface
    public String getCacheInfo() {
        return CacheManager.infoJson(appContext);
    }

    /** Очищает кеш (HTTP-кеш WebView + временные файлы). Возвращает, сколько байт освободилось. */
    @JavascriptInterface
    public long clearCache() {
        if (activity == null) return 0;
        return CacheManager.clear(activity);
    }

    /** Лимит кеша в МБ (0 — без ограничения). Применяется при следующем запуске приложения. */
    @JavascriptInterface
    public void setCacheLimitMb(int mb) {
        CacheManager.setLimitMb(appContext, mb);
    }

    // ---------------- О приложении (Настройки → О приложении; только в Android-приложении) ----------------

    /** JSON {"versionName":"1.1","versionCode":2} — реальная версия установленного приложения. */
    @JavascriptInterface
    public String getAppInfo() {
        try {
            JSONObject o = new JSONObject();
            o.put("versionName", AppUpdateManager.currentVersionName(appContext));
            o.put("versionCode", AppUpdateManager.currentVersionCode(appContext));
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /** Кнопка «Обновиться»: скачивает и запускает установку последней версии с сервера. */
    @JavascriptInterface
    public void startAppUpdate() {
        if (!(activity instanceof MainActivity)) return;
        final MainActivity main = (MainActivity) activity;
        activity.runOnUiThread(() -> AppUpdateManager.installLatest(main, main.currentServerBaseUrl()));
    }

    // ---------------- Иконка приложения (Настройки → Оформление; только Android) ----------------
    // Два activity-alias в AndroidManifest.xml: LauncherNew (по умолчанию) и
    // LauncherOld. Включён всегда ровно один; состояние хранит сама система
    // (PackageManager) — на устройстве пользователя, не на сервере.

    private static final String ICON_NEW_CLASS = "ru.asteria.app.LauncherNew";
    private static final String ICON_OLD_CLASS = "ru.asteria.app.LauncherOld";

    /** "new" — новая иконка (по умолчанию), "old" — старая. */
    @JavascriptInterface
    public String getAppIcon() {
        try {
            PackageManager pm = appContext.getPackageManager();
            int old = pm.getComponentEnabledSetting(new ComponentName(appContext, ICON_OLD_CLASS));
            return old == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ? "old" : "new";
        } catch (Throwable t) {
            return "new";
        }
    }

    /** Переключить иконку: "new" или "old". true — получилось. Приложение не перезапускается. */
    @JavascriptInterface
    public boolean setAppIcon(String which) {
        final boolean toOld = "old".equals(which);
        if (!toOld && !"new".equals(which)) return false;
        try {
            PackageManager pm = appContext.getPackageManager();
            ComponentName target = new ComponentName(appContext, toOld ? ICON_OLD_CLASS : ICON_NEW_CLASS);
            ComponentName other = new ComponentName(appContext, toOld ? ICON_NEW_CLASS : ICON_OLD_CLASS);
            // Сначала включаем нужный, потом выключаем другой — чтобы ни на миг
            // не остаться совсем без значка запуска.
            pm.setComponentEnabledSetting(target, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            pm.setComponentEnabledSetting(other, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private Integer safeParseColor(String hex) {
        if (hex == null) return null;
        try {
            return Color.parseColor(hex);
        } catch (IllegalArgumentException e) {
            return null; // страница прислала что-то не похожее на #RRGGBB — просто игнорируем
        }
    }
}
