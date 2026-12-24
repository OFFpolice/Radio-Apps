package com.offpolice.webradiobot.shared

import java.util.Locale

data class SharedLegalSection(
    val heading: String,
    val body: String
)

data class SharedLegalDocument(
    val title: String,
    val updatedLabel: String,
    val sections: List<SharedLegalSection>
)

enum class SharedLegalDocType {
    PRIVACY_POLICY,
    TERMS_OF_USE
}

object SharedLoc {
    private val en = mapOf(
        "app_subtitle" to "Thousands of stations from around the world",
        "search_placeholder" to "Search stations...",
        "all_stations" to "All Radio Stations",
        "nothing_found" to "Nothing found",
        "select_station" to "Select a station",
        "playing" to "Playing",
        "buffering" to "Buffering...",
        "paused" to "Paused",
        "error" to "Error",
        "idle" to "Idle",
        "tab_radio" to "Radio",
        "tab_favorites" to "Favorites",
        "tab_settings" to "Settings",
        "empty_favorites" to "No favorite stations",
        "about_text" to "Listen to thousands of radio stations from all over the world. Add your favorites for quick access.",
        "version_info" to "Version %s • Desktop App",
        "api_error" to "Network error loading stations",
        "retry" to "Retry",
        "load_more" to "Load more",
        "prev_page" to "Prev",
        "next_page" to "Next",
        "setting_language" to "Language",
        "setting_theme" to "Theme",
        "about_heading" to "About Us",
        "language_auto" to "System",
        "language_default_hint" to "System default",
        "language_en" to "English",
        "language_ru" to "Russian",
        "language_uk" to "Ukrainian",
        "language_ja" to "Japanese",
        "language_ko" to "Korean",
        "language_zh_cn" to "Chinese (Simplified)",
        "language_zh_tw" to "Chinese (Traditional)",
        "theme_system" to "System",
        "theme_light" to "Light",
        "theme_dark" to "Dark",
        "socials_heading" to "Useful Links",
        "link_dev_api" to "API for Developers!",
        "live_radio" to "LIVE",
        "tap_to_play" to "Select a station to listen",
        "no_track_metadata" to "Live Internet Radio",
        "volume" to "Volume",
        "mute" to "Mute",
        "open_fullscreen" to "Expand player",
        "close_fullscreen" to "Collapse player",
        "vlc_required" to "This codec requires VLC Media Player installed on your PC (MP3 streams play built-in).",
        "stream_error" to "Unable to play stream",
        "eq_title" to "Equalizer",
        "eq_enabled" to "Active",
        "eq_disabled" to "Off",
        "eq_reset" to "Reset",
        "eq_preset_flat" to "Flat",
        "eq_preset_bass" to "Bass Boost",
        "eq_preset_vocal" to "Vocal",
        "eq_preset_rock" to "Rock",
        "eq_preset_pop" to "Pop",
        "eq_preset_electronic" to "Electronic",
        "eq_preset_jazz" to "Jazz",
        "eq_preset_classical" to "Classical",
        "eq_preset_deep_bass" to "Deep Bass",
        "eq_preset_treble" to "Treble",
        "eq_preset_hip_hop" to "Hip-Hop",
        "eq_preset_dance" to "Dance",
        "eq_preset_lounge" to "Lounge",
        "eq_preset_acoustic" to "Acoustic",
        "eq_preset_metal" to "Metal",
        "eq_preset_rnb" to "R&B",
        "eq_preset_podcast" to "Podcast",
        "eq_preset_car" to "Car Audio",
        "eq_preset_headphones" to "Headphones",
        "eq_preset_night" to "Late Night",
        "eq_preset_custom" to "Custom",
        "track_actions_title" to "Track Actions",
        "action_copy" to "Copy",
        "action_copied" to "Copied",
        "action_search_google" to "Search in Google",
        "action_search_youtube" to "Search in YouTube",
        "action_search_yt_music" to "Search in YouTube Music",
        "legal_heading" to "Legal",
        "privacy_policy" to "Privacy Policy",
        "terms_of_use" to "Terms of Use",
        "legal_close" to "Close",
        "legal_consent_title" to "Welcome to WebRadioBot",
        "legal_consent_body" to "Before you start listening, please review and accept our Privacy Policy and Terms of Use.",
        "legal_consent_checkbox" to "I have read and accept the Privacy Policy and Terms of Use",
        "legal_consent_accept" to "Accept & Continue",
        "add_favorite" to "Add to favorites",
        "remove_favorite" to "Remove from favorites",
        "previous_station" to "Previous station",
        "next_station" to "Next station",
        "clear_search" to "Clear search",
        "setting_updates" to "Updates",
        "check_updates" to "Check for updates",
        "checking_updates" to "Checking for updates...",
        "current_version" to "Current version",
        "latest_version_installed" to "You have the latest version installed",
        "new_version_available" to "New version available",
        "update_now" to "Update now",
        "update_later" to "Later",
        "downloading_update" to "Downloading update...",
        "install_update" to "Install",
        "update_downloaded" to "Update downloaded",
        "update_error" to "Update error",
        "changelog_title" to "What's new:",
        "no_changelog" to "No release notes provided",
        "update_size" to "Size",
        "no_exe_found" to "No Windows installer found in this release",
        "btn_cancel" to "Cancel",
        "ok" to "OK",
        "retry_download" to "Retry",
        "update_type_major" to "MAJOR",
        "update_type_minor" to "MINOR",
        "update_type_patch" to "PATCH",
        "update_type_micro_patch" to "MICRO-PATCH",
        "update_phase_connecting" to "Connecting to server...",
        "update_phase_downloading" to "Downloading update...",
        "update_phase_verifying" to "Verifying package integrity...",
        "update_phase_ready" to "Ready to install",
        "update_verified_sha" to "SHA-256 verified",
        "update_verified_package" to "Package verified",
        "update_integrity_failed" to "Integrity verification failed",
        "update_installer_hint" to "The app will close while the installer updates your files. Your favorites and settings are preserved.",
        "installer_title" to "WebRadioBot Setup",
        "installer_subtitle" to "Install or update WebRadioBot Desktop",
        "installer_step_welcome" to "Welcome",
        "installer_step_options" to "Options",
        "installer_step_install" to "Install",
        "installer_step_done" to "Done",
        "installer_welcome_desc" to "Welcome to the WebRadioBot Desktop setup wizard. Your favorite stations and settings are always kept safe during updates and patches.",
        "installer_feature_audio" to "Built-in MP3 engine & 12-band equalizer",
        "installer_feature_updates" to "Verified updates, patches & micro-patches",
        "installer_feature_radio" to "Listen to MANGORADIO live while installing",
        "installer_install_dir" to "Installation folder",
        "installer_browse" to "Browse",
        "installer_desktop_shortcut" to "Create desktop shortcut",
        "installer_start_shortcut" to "Create Start Menu shortcut",
        "installer_launch_after" to "Launch WebRadioBot after setup",
        "installer_btn_start" to "Install",
        "installer_btn_next" to "Continue",
        "installer_btn_back" to "Back",
        "installer_btn_finish" to "Launch WebRadioBot",
        "installer_btn_close" to "Finish",
        "installer_preparing" to "Preparing installation...",
        "installer_downloading_payload" to "Downloading WebRadioBot package...",
        "installer_closing_app" to "Closing running WebRadioBot instance...",
        "installer_extracting" to "Installing files...",
        "installer_shortcuts" to "Creating shortcuts & registering app...",
        "installer_complete_title" to "Installation complete!",
        "installer_complete_desc" to "WebRadioBot Desktop is ready to use.",
        "installer_mode_bundled" to "Offline package ready",
        "installer_mode_online" to "Online download via GitHub Releases",
        "installer_radio_badge" to "LIVE IN INSTALLER",
        "installer_error_title" to "Installation failed"
    )

    private val ru = mapOf(
        "app_subtitle" to "Тысячи станций со всего мира",
        "search_placeholder" to "Поиск станций...",
        "all_stations" to "Все радиостанции",
        "nothing_found" to "Ничего не найдено",
        "select_station" to "Выберите станцию",
        "playing" to "Играет",
        "buffering" to "Буфер...",
        "paused" to "Пауза",
        "error" to "Ошибка",
        "idle" to "Ожидание",
        "tab_radio" to "Радио",
        "tab_favorites" to "Избранное",
        "tab_settings" to "Настройки",
        "empty_favorites" to "Нет избранных станций",
        "about_text" to "Слушайте тысячи радиостанций со всего мира. Добавляйте любимые в избранное для быстрого доступа.",
        "version_info" to "Версия %s • Desktop",
        "api_error" to "Ошибка сети при загрузке станций",
        "retry" to "Повторить",
        "load_more" to "Загрузить ещё",
        "prev_page" to "Назад",
        "next_page" to "Далее",
        "setting_language" to "Язык",
        "setting_theme" to "Тема",
        "about_heading" to "О нас",
        "language_auto" to "Системный",
        "language_default_hint" to "Система по умолчанию",
        "language_en" to "Английский",
        "language_ru" to "Русский",
        "language_uk" to "Украинский",
        "language_ja" to "Японский",
        "language_ko" to "Корейский",
        "language_zh_cn" to "Китайский (упрощённый)",
        "language_zh_tw" to "Китайский (традиционный)",
        "theme_system" to "Системная",
        "theme_light" to "Светлая",
        "theme_dark" to "Тёмная",
        "socials_heading" to "Полезные ссылки",
        "link_dev_api" to "API для разработчиков!",
        "live_radio" to "ЭФИР",
        "tap_to_play" to "Выберите станцию для прослушивания",
        "no_track_metadata" to "Интернет-радио онлайн",
        "volume" to "Громкость",
        "mute" to "Без звука",
        "open_fullscreen" to "Развернуть плеер",
        "close_fullscreen" to "Свернуть плеер",
        "vlc_required" to "Для этого формата нужен установленный VLC Media Player (MP3 работает встроенно).",
        "stream_error" to "Не удалось воспроизвести поток",
        "eq_title" to "Эквалайзер",
        "eq_enabled" to "Включён",
        "eq_disabled" to "Выключен",
        "eq_reset" to "Сброс",
        "eq_preset_flat" to "Ровный",
        "eq_preset_bass" to "Бас",
        "eq_preset_vocal" to "Вокал",
        "eq_preset_rock" to "Рок",
        "eq_preset_pop" to "Поп",
        "eq_preset_electronic" to "Электро",
        "eq_preset_jazz" to "Джаз",
        "eq_preset_classical" to "Классика",
        "eq_preset_deep_bass" to "Глубокий бас",
        "eq_preset_treble" to "Высокие",
        "eq_preset_hip_hop" to "Хип-хоп",
        "eq_preset_dance" to "Танцевальная",
        "eq_preset_lounge" to "Лаунж",
        "eq_preset_acoustic" to "Акустика",
        "eq_preset_metal" to "Метал",
        "eq_preset_rnb" to "R&B",
        "eq_preset_podcast" to "Подкаст",
        "eq_preset_car" to "Авто",
        "eq_preset_headphones" to "Наушники",
        "eq_preset_night" to "Ночной",
        "eq_preset_custom" to "Свой",
        "track_actions_title" to "Действия с треком",
        "action_copy" to "Копировать",
        "action_copied" to "Скопировано",
        "action_search_google" to "Найти в Google",
        "action_search_youtube" to "Найти в YouTube",
        "action_search_yt_music" to "Найти в YouTube Music",
        "legal_heading" to "Правовая информация",
        "privacy_policy" to "Политика конфиденциальности",
        "terms_of_use" to "Условия использования",
        "legal_close" to "Закрыть",
        "legal_consent_title" to "Добро пожаловать в WebRadioBot",
        "legal_consent_body" to "Перед началом использования ознакомьтесь и примите «Политику конфиденциальности» и «Условия использования».",
        "legal_consent_checkbox" to "Я прочитал(а) и принимаю Политику конфиденциальности и Условия использования",
        "legal_consent_accept" to "Принять и продолжить",
        "add_favorite" to "Добавить в избранное",
        "remove_favorite" to "Убрать из избранного",
        "previous_station" to "Предыдущая станция",
        "next_station" to "Следующая станция",
        "clear_search" to "Очистить поиск",
        "setting_updates" to "Обновления",
        "check_updates" to "Проверить обновления",
        "checking_updates" to "Проверка обновлений...",
        "current_version" to "Текущая версия",
        "latest_version_installed" to "Установлена последняя версия",
        "new_version_available" to "Доступна новая версия",
        "update_now" to "Обновить",
        "update_later" to "Позже",
        "downloading_update" to "Загрузка обновления...",
        "install_update" to "Установить",
        "update_downloaded" to "Обновление загружено",
        "update_error" to "Ошибка обновления",
        "changelog_title" to "Что нового:",
        "no_changelog" to "Описание изменений не указано",
        "update_size" to "Размер",
        "no_exe_found" to "В этом релизе не найден установщик для Windows",
        "btn_cancel" to "Отмена",
        "ok" to "ОК",
        "retry_download" to "Повторить",
        "update_type_major" to "МАЖОРНОЕ",
        "update_type_minor" to "ОБНОВЛЕНИЕ",
        "update_type_patch" to "ПАТЧ",
        "update_type_micro_patch" to "МИКРОПАТЧ",
        "update_phase_connecting" to "Подключение к серверу...",
        "update_phase_downloading" to "Загрузка обновления...",
        "update_phase_verifying" to "Проверка целостности пакета...",
        "update_phase_ready" to "Готово к установке",
        "update_verified_sha" to "SHA-256 подтверждён",
        "update_verified_package" to "Пакет проверен",
        "update_integrity_failed" to "Ошибка проверки целостности",
        "update_installer_hint" to "Приложение закроется на время установки. Избранное и настройки полностью сохранятся.",
        "installer_title" to "Установка WebRadioBot",
        "installer_subtitle" to "Установка и обновление WebRadioBot Desktop",
        "installer_step_welcome" to "Обзор",
        "installer_step_options" to "Параметры",
        "installer_step_install" to "Установка",
        "installer_step_done" to "Готово",
        "installer_welcome_desc" to "Добро пожаловать в мастер установки WebRadioBot Desktop. Ваши избранные станции и настройки полностью сохраняются при обновлениях и патчах.",
        "installer_feature_audio" to "Встроенный аудиодвижок MP3 и 12-полосный эквалайзер",
        "installer_feature_updates" to "Проверка SHA-256 для патчей и микропатчей",
        "installer_feature_radio" to "Слушайте MANGORADIO прямо во время установки",
        "installer_install_dir" to "Папка установки",
        "installer_browse" to "Обзор",
        "installer_desktop_shortcut" to "Создать ярлык на рабочем столе",
        "installer_start_shortcut" to "Добавить в меню «Пуск»",
        "installer_launch_after" to "Запустить WebRadioBot после завершения",
        "installer_btn_start" to "Установить",
        "installer_btn_next" to "Продолжить",
        "installer_btn_back" to "Назад",
        "installer_btn_finish" to "Запустить WebRadioBot",
        "installer_btn_close" to "Готово",
        "installer_preparing" to "Подготовка к установке...",
        "installer_downloading_payload" to "Загрузка пакета WebRadioBot...",
        "installer_closing_app" to "Завершение работающего WebRadioBot...",
        "installer_extracting" to "Копирование файлов...",
        "installer_shortcuts" to "Создание ярлыков и регистрация...",
        "installer_complete_title" to "Установка завершена!",
        "installer_complete_desc" to "WebRadioBot Desktop готов к работе.",
        "installer_mode_bundled" to "Автономный пакет готов",
        "installer_mode_online" to "Загрузка через GitHub Releases",
        "installer_radio_badge" to "ЭФИР В УСТАНОВЩИКЕ",
        "installer_error_title" to "Ошибка установки"
    )

    private val uk = en + mapOf(
        "app_subtitle" to "Тисячі станцій з усього світу",
        "search_placeholder" to "Пошук станцій...",
        "all_stations" to "Усі радіостанції",
        "nothing_found" to "Нічого не знайдено",
        "select_station" to "Виберіть станцію",
        "playing" to "Грає",
        "buffering" to "Буфер...",
        "paused" to "Пауза",
        "error" to "Помилка",
        "idle" to "Очікування",
        "tab_radio" to "Радіо",
        "tab_favorites" to "Улюблене",
        "tab_settings" to "Налаштування",
        "empty_favorites" to "Немає улюблених станцій",
        "version_info" to "Версія %s • Desktop",
        "setting_language" to "Мова",
        "language_auto" to "Система",
        "language_default_hint" to "Система за замовчуванням",
        "setting_theme" to "Тема",
        "socials_heading" to "Корисні посилання",
        "about_heading" to "Про нас",
        "eq_title" to "Еквалайзер",
        "eq_enabled" to "Увімкнено",
        "eq_disabled" to "Вимкнено",
        "eq_reset" to "Скинути",
        "eq_preset_flat" to "Рівний",
        "eq_preset_bass" to "Бас",
        "eq_preset_vocal" to "Вокал",
        "eq_preset_rock" to "Рок",
        "eq_preset_pop" to "Поп",
        "eq_preset_electronic" to "Електро",
        "eq_preset_jazz" to "Джаз",
        "eq_preset_classical" to "Класика",
        "eq_preset_deep_bass" to "Глибокий бас",
        "eq_preset_treble" to "Високі",
        "eq_preset_hip_hop" to "Хіп-хоп",
        "eq_preset_dance" to "Танцювальна",
        "eq_preset_lounge" to "Лаунж",
        "eq_preset_acoustic" to "Акустика",
        "eq_preset_metal" to "Метал",
        "eq_preset_rnb" to "R&B",
        "eq_preset_podcast" to "Подкаст",
        "eq_preset_car" to "Авто",
        "eq_preset_headphones" to "Навушники",
        "eq_preset_night" to "Нічний",
        "eq_preset_custom" to "Власний",
        "track_actions_title" to "Дії з треком",
        "action_copy" to "Копіювати",
        "action_copied" to "Скопійовано",
        "action_search_google" to "Знайти в Google",
        "action_search_youtube" to "Знайти в YouTube",
        "action_search_yt_music" to "Знайти в YouTube Music",
        "legal_heading" to "Правова інформація",
        "privacy_policy" to "Політика конфіденційності",
        "terms_of_use" to "Умови використання",
        "legal_close" to "Закрити",
        "legal_consent_title" to "Ласкаво просимо до WebRadioBot",
        "legal_consent_body" to "Перед початком використання ознайомтеся та прийміть Політику конфіденційності та Умови використання.",
        "legal_consent_checkbox" to "Я прочитав(ла) і приймаю Політику конфіденційності та Умови використання",
        "legal_consent_accept" to "Прийняти та продовжити",
        "setting_updates" to "Оновлення",
        "check_updates" to "Перевірити оновлення",
        "checking_updates" to "Перевірка оновлень...",
        "current_version" to "Поточна версія",
        "latest_version_installed" to "Встановлено останню версію",
        "new_version_available" to "Доступна нова версія",
        "update_now" to "Оновити",
        "update_later" to "Пізніше",
        "downloading_update" to "Завантаження оновлення...",
        "install_update" to "Встановити",
        "update_downloaded" to "Оновлення завантажено",
        "update_error" to "Помилка оновлення",
        "changelog_title" to "Що нового:",
        "no_changelog" to "Опис змін не вказано",
        "update_size" to "Розмір",
        "no_exe_found" to "У цьому релізі не знайдено інсталятор для Windows",
        "btn_cancel" to "Скасувати",
        "ok" to "ОК",
        "retry_download" to "Повторити",
        "update_type_major" to "МАЖОРНЕ",
        "update_type_minor" to "ОНОВЛЕННЯ",
        "update_type_patch" to "ПАТЧ",
        "update_type_micro_patch" to "МІКРОПАТЧ",
        "update_phase_connecting" to "Підключення до сервера...",
        "update_phase_downloading" to "Завантаження оновлення...",
        "update_phase_verifying" to "Перевірка цілісності пакета...",
        "update_phase_ready" to "Готово до встановлення",
        "update_verified_sha" to "SHA-256 підтверджено",
        "update_verified_package" to "Пакет перевірено",
        "update_integrity_failed" to "Помилка перевірки цілісності",
        "installer_title" to "Встановлення WebRadioBot",
        "installer_subtitle" to "Встановлення та оновлення WebRadioBot Desktop",
        "installer_step_welcome" to "Огляд",
        "installer_step_options" to "Параметри",
        "installer_step_install" to "Встановлення",
        "installer_step_done" to "Готово",
        "installer_complete_title" to "Встановлення завершено!",
        "installer_radio_badge" to "ЕФІР В ІНСТАЛЯТОРІ"
    )

    private val ja = en + mapOf(
        "search_placeholder" to "放送局を検索...",
        "all_stations" to "すべてのラジオ局",
        "tab_radio" to "ラジオ",
        "tab_favorites" to "お気に入り",
        "tab_settings" to "設定",
        "setting_language" to "言語",
        "language_auto" to "システム",
        "language_default_hint" to "システムのデフォルト",
        "setting_theme" to "テーマ",
        "socials_heading" to "便利なリンク",
        "eq_title" to "イコライザー",
        "eq_enabled" to "オン",
        "eq_disabled" to "オフ",
        "eq_reset" to "リセット",
        "eq_preset_flat" to "フラット",
        "eq_preset_deep_bass" to "重低音",
        "eq_preset_lounge" to "ラウンジ",
        "eq_preset_podcast" to "ポッドキャスト",
        "privacy_policy" to "プライバシーポリシー",
        "terms_of_use" to "利用規約",
        "legal_close" to "閉じる",
        "retry_download" to "再試行",
        "update_type_major" to "メジャー",
        "update_type_minor" to "アップデート",
        "update_type_patch" to "パッチ",
        "update_type_micro_patch" to "マイクロパッチ",
        "update_phase_connecting" to "サーバーに接続中...",
        "update_phase_verifying" to "整合性を検証中...",
        "update_phase_ready" to "インストール準備完了",
        "update_verified_sha" to "SHA-256 検証済み"
    )

    private val ko = en + mapOf(
        "search_placeholder" to "방송국 검색...",
        "all_stations" to "모든 라디오 방송국",
        "tab_radio" to "라디오",
        "tab_favorites" to "즐겨찾기",
        "tab_settings" to "설정",
        "setting_language" to "언어",
        "language_auto" to "시스템",
        "language_default_hint" to "시스템 기본값",
        "setting_theme" to "테마",
        "socials_heading" to "유용한 링크",
        "eq_title" to "이퀄라이저",
        "eq_enabled" to "켜짐",
        "eq_disabled" to "꺼짐",
        "eq_reset" to "초기화",
        "eq_preset_flat" to "플랫",
        "privacy_policy" to "개인정보 처리방침",
        "terms_of_use" to "이용약관",
        "legal_close" to "닫기",
        "retry_download" to "다시 시도",
        "update_type_major" to "메이저",
        "update_type_minor" to "업데이트",
        "update_type_patch" to "패치",
        "update_type_micro_patch" to "마이크로 패치",
        "update_phase_connecting" to "서버에 연결 중...",
        "update_phase_verifying" to "무결성 검증 중...",
        "update_phase_ready" to "설치 준비 완료",
        "update_verified_sha" to "SHA-256 검증됨"
    )

    private val zhCn = en + mapOf(
        "search_placeholder" to "搜索电台...",
        "all_stations" to "全部电台",
        "tab_radio" to "电台",
        "tab_favorites" to "收藏",
        "tab_settings" to "设置",
        "setting_language" to "语言",
        "language_auto" to "跟随系统",
        "language_default_hint" to "系统默认",
        "setting_theme" to "主题",
        "socials_heading" to "实用链接",
        "eq_title" to "均衡器",
        "eq_enabled" to "已开启",
        "eq_disabled" to "已关闭",
        "eq_reset" to "重置",
        "privacy_policy" to "隐私政策",
        "terms_of_use" to "使用条款",
        "legal_close" to "关闭",
        "retry_download" to "重试",
        "update_type_major" to "重大更新",
        "update_type_minor" to "功能更新",
        "update_type_patch" to "补丁",
        "update_type_micro_patch" to "微补丁",
        "update_phase_connecting" to "正在连接服务器...",
        "update_phase_verifying" to "正在校验安装包完整性...",
        "update_phase_ready" to "准备安装",
        "update_verified_sha" to "SHA-256 已验证"
    )

    private val zhTw = en + mapOf(
        "search_placeholder" to "搜尋電台...",
        "all_stations" to "全部電台",
        "tab_radio" to "電台",
        "tab_favorites" to "最愛",
        "tab_settings" to "設定",
        "setting_language" to "語言",
        "language_auto" to "跟隨系統",
        "language_default_hint" to "系統預設",
        "setting_theme" to "主題",
        "socials_heading" to "實用連結",
        "eq_title" to "等化器",
        "eq_enabled" to "已開啟",
        "eq_disabled" to "已關閉",
        "eq_reset" to "重設",
        "eq_preset_lounge" to "沙發音樂",
        "eq_preset_podcast" to "播客",
        "privacy_policy" to "隱私權政策",
        "terms_of_use" to "使用條款",
        "legal_close" to "關閉",
        "retry_download" to "重試",
        "update_type_major" to "重大更新",
        "update_type_minor" to "功能更新",
        "update_type_patch" to "修補程式",
        "update_type_micro_patch" to "微型修補",
        "update_phase_connecting" to "正在連線至伺服器...",
        "update_phase_verifying" to "正在驗證安裝套件完整性...",
        "update_phase_ready" to "準備安裝",
        "update_verified_sha" to "SHA-256 已驗證"
    )

    fun resolve(setting: SharedLanguageSetting): SharedLanguageSetting {
        if (setting != SharedLanguageSetting.AUTO) return setting
        val locale = Locale.getDefault()
        return when (locale.language.lowercase(Locale.ROOT)) {
            "ru" -> SharedLanguageSetting.RU
            "uk" -> SharedLanguageSetting.UK
            "ja" -> SharedLanguageSetting.JA
            "ko" -> SharedLanguageSetting.KO
            "zh" -> if (locale.country.equals("TW", true) || locale.country.equals("HK", true)) {
                SharedLanguageSetting.ZH_TW
            } else {
                SharedLanguageSetting.ZH_CN
            }
            else -> SharedLanguageSetting.EN
        }
    }

    fun get(setting: SharedLanguageSetting, key: String): String {
        val map = when (resolve(setting)) {
            SharedLanguageSetting.RU -> ru
            SharedLanguageSetting.UK -> uk
            SharedLanguageSetting.JA -> ja
            SharedLanguageSetting.KO -> ko
            SharedLanguageSetting.ZH_CN -> zhCn
            SharedLanguageSetting.ZH_TW -> zhTw
            else -> en
        }
        return map[key] ?: en[key] ?: key
    }

    fun legalDocument(type: SharedLegalDocType, setting: SharedLanguageSetting): SharedLegalDocument {
        val lang = resolve(setting)
        return if (type == SharedLegalDocType.PRIVACY_POLICY) {
            privacyPolicy(lang)
        } else {
            termsOfUse(lang)
        }
    }

    private fun privacyPolicy(lang: SharedLanguageSetting): SharedLegalDocument = when (lang) {
        SharedLanguageSetting.RU -> SharedLegalDocument(
            title = "Политика конфиденциальности",
            updatedLabel = "WebRadioBot • Обновлено: декабрь 2026",
            sections = listOf(
                SharedLegalSection(
                    "1. Общие положения",
                    "WebRadioBot не требует регистрации, не собирает личные данные пользователей на собственных серверах и не использует сторонние SDK аналитики или отслеживания."
                ),
                SharedLegalSection(
                    "2. Локальное хранение данных",
                    "Избранные станции, кэш каталога, последняя выбранная станция, тема, язык и настройки 12-полосного эквалайзера хранятся исключительно на вашем устройстве и не передаются разработчику."
                ),
                SharedLegalSection(
                    "3. Сетевые подключения",
                    "Для загрузки списка станций приложение обращается к публичному каталогу Radio Browser (radio-browser.info). Воспроизведение аудио идёт напрямую с серверов выбранных радиостанций, которые могут видеть стандартные сетевые данные (например, IP-адрес и заголовок User-Agent)."
                ),
                SharedLegalSection(
                    "4. Обработка аудио",
                    "Визуализация ритма и 12-полосный эквалайзер работают локально с аудиопотоком внутри приложения без доступа к микрофону."
                ),
                SharedLegalSection(
                    "5. Внешние переходы",
                    "При нажатии на поиск трека в Google, YouTube или YouTube Music либо на внешние ссылки открываются сторонние сервисы, на которые распространяются их собственные политики конфиденциальности."
                ),
                SharedLegalSection(
                    "6. Изменения и связь",
                    "Политика может обновляться вместе с новыми версиями приложения. По вопросам конфиденциальности вы можете обратиться к нам через Настройки / Полезные ссылки."
                )
            )
        )
        SharedLanguageSetting.UK -> SharedLegalDocument(
            title = "Політика конфіденційності",
            updatedLabel = "WebRadioBot • Оновлено: грудень 2026",
            sections = listOf(
                SharedLegalSection(
                    "1. Загальні положення",
                    "WebRadioBot не вимагає реєстрації, не збирає особисті дані на власних серверах та не використовує сторонні SDK аналітики чи відстеження."
                ),
                SharedLegalSection(
                    "2. Локальне зберігання",
                    "Улюблені станції, кеш каталогу, остання вибрана станція, тема, мова та налаштування 12-смугового еквалайзера зберігаються виключно на вашому пристрої."
                ),
                SharedLegalSection(
                    "3. Мережеві з'єднання",
                    "Каталог станцій завантажується через публічний сервіс Radio Browser (radio-browser.info). Аудіо відтворюється напряму з серверів обраних радіостанцій, які можуть отримувати стандартні технічні дані (IP-адресу, User-Agent)."
                ),
                SharedLegalSection(
                    "4. Обробка аудіо",
                    "Візуалізація ритму та еквалайзер обробляють звук локально всередині застосунку без доступу до мікрофона."
                ),
                SharedLegalSection(
                    "5. Зовнішні сервіси",
                    "Перехід до пошуку в Google, YouTube, YouTube Music або за зовнішніми посиланнями відкриває сторонні сервіси з їхніми власними правилами конфіденційності."
                ),
                SharedLegalSection(
                    "6. Оновлення та контакти",
                    "Політика може оновлюватися разом із застосунком. З питань конфіденційності ви можете звернутися до нас через Налаштування / Корисні посилання."
                )
            )
        )
        else -> SharedLegalDocument(
            title = "Privacy Policy",
            updatedLabel = "WebRadioBot • Updated: December 2026",
            sections = listOf(
                SharedLegalSection(
                    "1. Overview",
                    "WebRadioBot does not require an account, does not collect personal information on developer servers, and uses no third-party analytics or tracking SDKs."
                ),
                SharedLegalSection(
                    "2. Local Storage",
                    "Favorite stations, cached listings, last played station, theme, language, and 12-band equalizer settings are stored strictly on your device."
                ),
                SharedLegalSection(
                    "3. Network Connections",
                    "Station listings are fetched from the public Radio Browser directory (radio-browser.info). Audio streams connect directly to third-party radio servers, which may receive standard connection details such as IP address and User-Agent."
                ),
                SharedLegalSection(
                    "4. Audio Processing",
                    "The real-time rhythm visualizer and 12-band equalizer process audio locally inside the app without microphone access."
                ),
                SharedLegalSection(
                    "5. External Services",
                    "Searching track names on Google, YouTube, or YouTube Music or opening external links launches third-party services governed by their own privacy policies."
                ),
                SharedLegalSection(
                    "6. Updates & Contact",
                    "This policy may be updated with new releases. For privacy inquiries, you can contact us via Settings / Useful Links."
                )
            )
        )
    }

    private fun termsOfUse(lang: SharedLanguageSetting): SharedLegalDocument = when (lang) {
        SharedLanguageSetting.RU -> SharedLegalDocument(
            title = "Условия использования",
            updatedLabel = "WebRadioBot • Обновлено: декабрь 2026",
            sections = listOf(
                SharedLegalSection(
                    "1. Принятие условий",
                    "Используя приложение WebRadioBot, вы соглашаетесь с настоящими условиями использования."
                ),
                SharedLegalSection(
                    "2. Назначение сервиса",
                    "WebRadioBot — это плеер для прослушивания общедоступных интернет-радиостанций из каталога Radio Browser. Приложение не размещает и не транслирует собственный аудиоконтент."
                ),
                SharedLegalSection(
                    "3. Сторонние потоки и права",
                    "Доступность, качество, содержание эфира и метаданные треков полностью зависят от соответствующих радиостанций. Все права на аудиоматериалы, названия и логотипы принадлежат их правообладателям."
                ),
                SharedLegalSection(
                    "4. Отказ от гарантий",
                    "Приложение предоставляется «как есть». Разработчик не гарантирует бесперебойную работу сторонних потоков или серверов каталога."
                )
            )
        )
        else -> SharedLegalDocument(
            title = "Terms of Use",
            updatedLabel = "WebRadioBot • Updated: December 2026",
            sections = listOf(
                SharedLegalSection(
                    "1. Acceptance",
                    "By using WebRadioBot, you agree to these Terms of Use."
                ),
                SharedLegalSection(
                    "2. Service Purpose",
                    "WebRadioBot is a player for listening to publicly available internet radio stations listed in the Radio Browser directory. The app does not host its own audio content."
                ),
                SharedLegalSection(
                    "3. Third-Party Streams & Rights",
                    "Station availability, audio quality, broadcast content, and track metadata are managed by the respective radio stations. All rights belong to their rightful owners."
                ),
                SharedLegalSection(
                    "4. Disclaimer",
                    "The app is provided \"as is\" without warranties regarding uninterrupted availability of third-party streams or directory servers."
                )
            )
        )
    }
}
