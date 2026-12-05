// ---------- Локализация интерфейса ----------
// Полный перевод каждой строки во всём приложении (тысячи мест — чаты,
// звонки, админ-панель, всплывающие сообщения) — отдельная большая задача.
// Сейчас переведена основная "рамка" интерфейса: нижняя панель, заголовки
// разделов, экран входа, список настроек и подстраницы устройств/языка —
// то, что видно постоянно и сразу. Остальные экраны и сообщения по-прежнему
// на русском и будут переводиться постепенно.
//
// Как это работает:
// - I18N[lang][key] — сам словарь.
// - t(key) — вернуть перевод под текущий язык (или сам key, если перевода нет —
//   так отсутствие строки в словаре не ломает интерфейс, просто виден ключ).
// - translateStaticDom() — проходит по всем [data-i18n]/[data-i18n-placeholder]
//   элементам и подставляет текущий перевод. Вызывается один раз при
//   загрузке и заново при каждой смене языка.
// - applyLanguagePref(lang) — переключить язык: применить, закэшировать в
//   localStorage (для мгновенной отрисовки на следующей загрузке ДО ответа
//   сервера — так же, как currentThemePref в app.js) и обновить DOM.

const I18N = {
  ru: {
    nav_chats: 'Чаты', nav_calls: 'Звонки', nav_settings: 'Настройки',
    call_slide_answer: 'Проведите чтобы ответить', call_hint_decline: 'Чтобы сбросить нажмите два раза по экрану',
    header_calls: 'Звонки', header_settings: 'Настройки', header_admin: '🛡 Админ-панель',

    auth_tab_login: 'Войти', auth_tab_register: 'Регистрация', auth_tab_qr: 'По QR-коду',
    auth_username_ph: 'Логин', auth_password_ph: 'Пароль', auth_login_btn: 'Войти',
    auth_displayname_ph: 'Ваше имя', auth_register_password_ph: 'Пароль (мин. 4 символа)',
    auth_register_btn: 'Зарегистрироваться',
    auth_qr_hint: 'Отсканируйте код камерой телефона, на котором вы уже вошли в Asteria, либо в этом устройстве откройте Настройки → Устройства → «Подтвердить вход по коду» и введите код ниже.',

    auth_brand: 'Asteria',
    auth_action_login: 'Войти', auth_action_register: 'Зарегистрироваться',
    auth_next_btn: 'Далее',
    auth_login_username_prompt: 'Введите логин',
    auth_login_password_prompt: 'Введите пароль',
    auth_reg_username_prompt: 'Придумайте логин',
    auth_reg_password_prompt: 'Придумайте пароль',
    auth_reg_name_label: 'Укажите имя',
    auth_reg_bio_label: 'Добавьте описание',
    auth_reg_bio_ph: 'Немного о себе (необязательно)',
    auth_err_enter_username: 'Введите логин',
    auth_err_user_not_found: 'Пользователь с таким логином не найден',
    auth_err_username_taken: 'Такой логин уже используется',
    auth_err_password_short: 'Пароль должен быть не короче 4 символов',
    auth_err_enter_name: 'Укажите имя',

    settings_change_photo: 'Изменить фотографию',
    settings_my_profile: 'Мой профиль',
    settings_wallet: 'Кошелёк',
    settings_favorites: 'Избранное',
    settings_recent_calls: 'Недавние звонки',
    settings_devices: 'Устройства',
    settings_folders: 'Папки с чатами',
    settings_notifications: 'Уведомления и звуки',
    settings_privacy: 'Конфиденциальность',
    settings_storage: 'Данные и память',
    settings_about: 'О приложении',
    miniapp_open: 'Открыть',
    about_section: 'Версия приложения',
    about_version_label: 'Версия',
    about_latest: 'У вас последняя версия',
    about_update_available: 'Доступна новая версия',
    about_checking: 'Проверка обновлений…',
    about_check_failed: 'Не удалось проверить обновления',
    about_update_btn: 'Обновиться',
    about_update_btn_to: 'Обновиться до',
    about_update_hint: 'Приложение скачает новую версию и откроет системный установщик. Ваши чаты и вход в аккаунт сохранятся.',
    about_unknown_version: 'не определена',
    about_old_build: 'Установлена старая версия приложения',
    about_download_btn: 'Скачать обновление',
    about_download_btn_to: 'Скачать версию',
    about_old_update_hint: 'Эта сборка не умеет обновляться сама. Скачайте новую версию, откройте скачанный файл и установите поверх — чаты и вход в аккаунт сохранятся.',
    cache_title: 'Управление кешем',
    cache_android_only: 'Доступно в Android-приложении',
    cache_section_app: 'Кеш приложения',
    cache_media: 'Медиа и временные файлы',
    cache_media_sub: 'Картинки, видео, голосовые, файлы обновлений',
    cache_clear: 'Очистить кеш',
    cache_section_offline: 'Офлайн-копия',
    cache_offline: 'Чаты на телефоне',
    cache_offline_sub: 'Сообщения и аватарки для работы без сети',
    cache_clear_offline: 'Очистить офлайн-копию',
    cache_section_limit: 'Лимит кеша',
    cache_limit_none: 'Без лимита',
    cache_limit_hint: 'Если кеш больше лимита, при следующем запуске приложения он очистится. Вход в аккаунт и скачанные вами файлы не затрагиваются.',
    cache_cleared: 'Кеш очищен · освобождено',
    cache_offline_cleared: 'Офлайн-копия очищена',
    cache_offline_confirm: 'Удалить сохранённые на телефоне чаты и аватарки? Они снова загрузятся при подключении к сети.',
    cache_error: 'Не удалось очистить кеш',
    settings_appearance: 'Оформление',
    ap_color_theme: 'Цветовая тема', ap_personal: 'Персональные цвета', ap_mode: 'Режим',
    ap_mode_system: 'Системная', ap_mode_light: 'Светлая', ap_mode_dark: 'Тёмная',
    ap_mode_hint: 'Цветовая тема сама подстраивается под режим: выберите «Розу» — и она будет светлой днём и тёмной ночью, если включён системный режим.',
    ap_wallpapers: 'Обои для чатов', ap_app_icon: 'Иконка приложения', ap_icon_new: 'Новая', ap_icon_old: 'Старая',
    ap_icon_hint: 'Значок меняется только на этом устройстве. На главном экране он обновится через пару секунд — в некоторых лаунчерах после перезапуска.',
    ap_icon_done: 'Готово. Значок на главном экране обновится через пару секунд.',
    ap_icon_fail: 'Не удалось сменить значок на этом устройстве.',
    ap_icon_need_update: 'Смена значка доступна в новой версии приложения — обновите его в Настройки → О приложении.',
    ap_tab_bg: 'Фон', ap_tab_accent: 'Акцент', ap_tab_messages: 'Сообщения', ap_cancel: 'Отмена', ap_apply: 'Применить',
    sel_select: 'Выбрать', sel_read_more: 'Читать далее', sel_reply: 'Ответить', sel_forward: 'Переслать',
    ap_pal_default: 'Стандарт', ap_pal_midnight: 'Полночь', ap_pal_sunset: 'Закат', ap_pal_forest: 'Лес', ap_pal_rose: 'Роза',
    ap_pal_aurora: 'Аврора', ap_pal_gold: 'Золото', ap_pal_ocean: 'Океан', ap_pal_emerald: 'Изумруд', ap_pal_custom: 'Свои',
    ap_prev_name: 'Боб Харрис', ap_prev_quote: 'Доброе утро! 👋', ap_prev_q: 'Знаешь, который час?', ap_prev_a: 'В Токио утро 😎',
    settings_powersaving: 'Энергосбережение',
    settings_language: 'Язык',
    settings_admin_panel: 'Админ-панель',
    settings_logout: 'Выйти из аккаунта',

    lang_ru: 'Русский', lang_en: 'English',
    lang_footnote: 'Переведена основная часть интерфейса; отдельные экраны и сообщения пока на русском.',

    devices_this_device: 'Это устройство',
    devices_other_sessions: 'Другие сеансы',
    devices_revoke_others: 'Завершить все другие сеансы',
    devices_confirm_by_code: '📷 Подтвердить вход по коду',
  },
  en: {
    nav_chats: 'Chats', nav_calls: 'Calls', nav_settings: 'Settings',
    call_slide_answer: 'Slide to answer', call_hint_decline: 'Double-tap the screen to decline',
    header_calls: 'Calls', header_settings: 'Settings', header_admin: '🛡 Admin panel',

    auth_tab_login: 'Log in', auth_tab_register: 'Sign up', auth_tab_qr: 'QR code',
    auth_username_ph: 'Username', auth_password_ph: 'Password', auth_login_btn: 'Log in',
    auth_displayname_ph: 'Your name', auth_register_password_ph: 'Password (4+ characters)',
    auth_register_btn: 'Sign up',
    auth_qr_hint: 'Scan this code with the camera on a phone where you\u2019re already signed in to Asteria, or on that device open Settings → Devices → "Confirm sign-in by code" and enter the code below.',

    auth_brand: 'Asteria',
    auth_action_login: 'Log in', auth_action_register: 'Sign up',
    auth_next_btn: 'Next',
    auth_login_username_prompt: 'Enter your username',
    auth_login_password_prompt: 'Enter your password',
    auth_reg_username_prompt: 'Choose a username',
    auth_reg_password_prompt: 'Choose a password',
    auth_reg_name_label: 'Enter your name',
    auth_reg_bio_label: 'Add a description',
    auth_reg_bio_ph: 'A little about you (optional)',
    auth_err_enter_username: 'Enter a username',
    auth_err_user_not_found: 'No user found with this username',
    auth_err_username_taken: 'This username is already taken',
    auth_err_password_short: 'Password must be at least 4 characters',
    auth_err_enter_name: 'Enter your name',

    settings_change_photo: 'Change photo',
    settings_my_profile: 'My profile',
    settings_wallet: 'Wallet',
    settings_favorites: 'Favorites',
    settings_recent_calls: 'Recent calls',
    settings_devices: 'Devices',
    settings_folders: 'Chat folders',
    settings_notifications: 'Notifications and sounds',
    settings_privacy: 'Privacy',
    settings_storage: 'Data and storage',
    settings_about: 'About the app',
    miniapp_open: 'Open',
    about_section: 'App version',
    about_version_label: 'Version',
    about_latest: 'You have the latest version',
    about_update_available: 'A new version is available',
    about_checking: 'Checking for updates…',
    about_check_failed: 'Could not check for updates',
    about_update_btn: 'Update',
    about_update_btn_to: 'Update to',
    about_update_hint: 'The app will download the new version and open the system installer. Your chats and sign-in are kept.',
    about_unknown_version: 'unknown',
    about_old_build: 'An old version of the app is installed',
    about_download_btn: 'Download update',
    about_download_btn_to: 'Download version',
    about_old_update_hint: 'This build cannot update itself. Download the new version, open the downloaded file and install it over the old one — your chats and sign-in are kept.',
    cache_title: 'Cache management',
    cache_android_only: 'Available in the Android app',
    cache_section_app: 'App cache',
    cache_media: 'Media and temporary files',
    cache_media_sub: 'Images, videos, voice messages, update files',
    cache_clear: 'Clear cache',
    cache_section_offline: 'Offline copy',
    cache_offline: 'Chats on this phone',
    cache_offline_sub: 'Messages and avatars for working without network',
    cache_clear_offline: 'Clear offline copy',
    cache_section_limit: 'Cache limit',
    cache_limit_none: 'No limit',
    cache_limit_hint: 'If the cache is larger than the limit, it is cleared the next time the app starts. Your sign-in and files you downloaded are not affected.',
    cache_cleared: 'Cache cleared · freed',
    cache_offline_cleared: 'Offline copy cleared',
    cache_offline_confirm: 'Delete chats and avatars saved on this phone? They will load again when you are online.',
    cache_error: 'Could not clear the cache',
    settings_appearance: 'Appearance',
    ap_color_theme: 'Color theme', ap_personal: 'Custom colors', ap_mode: 'Mode',
    ap_mode_system: 'System', ap_mode_light: 'Light', ap_mode_dark: 'Dark',
    ap_mode_hint: 'The color theme adapts to the mode: pick “Rose” and it is light by day and dark by night when System mode is on.',
    ap_wallpapers: 'Chat wallpapers', ap_app_icon: 'App icon', ap_icon_new: 'New', ap_icon_old: 'Classic',
    ap_icon_hint: 'The icon changes on this device only. It updates on the home screen in a couple of seconds — on some launchers after a restart.',
    ap_icon_done: 'Done. The home screen icon will update in a couple of seconds.',
    ap_icon_fail: 'Could not change the icon on this device.',
    ap_icon_need_update: 'Changing the icon is available in the new app version — update it in Settings → About.',
    ap_tab_bg: 'Background', ap_tab_accent: 'Accent', ap_tab_messages: 'Messages', ap_cancel: 'Cancel', ap_apply: 'Apply',
    sel_select: 'Select', sel_read_more: 'Read more', sel_reply: 'Reply', sel_forward: 'Forward',
    ap_pal_default: 'Default', ap_pal_midnight: 'Midnight', ap_pal_sunset: 'Sunset', ap_pal_forest: 'Forest', ap_pal_rose: 'Rose',
    ap_pal_aurora: 'Aurora', ap_pal_gold: 'Gold', ap_pal_ocean: 'Ocean', ap_pal_emerald: 'Emerald', ap_pal_custom: 'Custom',
    ap_prev_name: 'Bob Harris', ap_prev_quote: 'Good morning! 👋', ap_prev_q: 'Do you know what time it is?', ap_prev_a: "It's morning in Tokyo 😎",
    settings_powersaving: 'Power saving',
    settings_language: 'Language',
    settings_admin_panel: 'Admin panel',
    settings_logout: 'Log out',

    lang_ru: 'Русский', lang_en: 'English',
    lang_footnote: 'The main interface is translated; some screens and messages are still in Russian.',

    devices_this_device: 'This device',
    devices_other_sessions: 'Other sessions',
    devices_revoke_others: 'Log out of all other sessions',
    devices_confirm_by_code: '📷 Confirm sign-in by code',
  },
};

const LANGUAGE_STORAGE_KEY = 'asteria_language_pref';
let currentLanguagePref = 'ru';

function t(key) {
  const dict = I18N[currentLanguagePref] || I18N.ru;
  return (dict && dict[key]) || (I18N.ru[key]) || key;
}

function translateStaticDom() {
  document.querySelectorAll('[data-i18n]').forEach((el) => {
    el.textContent = t(el.dataset.i18n);
  });
  document.querySelectorAll('[data-i18n-placeholder]').forEach((el) => {
    el.setAttribute('placeholder', t(el.dataset.i18nPlaceholder));
  });
  document.documentElement.lang = currentLanguagePref;
}

function applyLanguagePref(lang) {
  currentLanguagePref = (lang === 'en') ? 'en' : 'ru';
  try { localStorage.setItem(LANGUAGE_STORAGE_KEY, currentLanguagePref); } catch (e) { /* localStorage недоступен — просто не кэшируем */ }
  translateStaticDom();
  // подписи нижней панели сменились — пересчитать ширины кнопок и плашку
  // (при самом первом вызове, до загрузки app.js, функции ещё нет — это нормально)
  if (typeof window.relayoutBottomNav === 'function') window.relayoutBottomNav();
  if (typeof highlightActiveLanguageRadio === 'function') highlightActiveLanguageRadio();
}

// Применяем как можно раньше — до логина, до ответа сервера (см. ту же
// логику для темы оформления в app.js).
try { applyLanguagePref(localStorage.getItem(LANGUAGE_STORAGE_KEY) || 'ru'); } catch (e) { applyLanguagePref('ru'); }
