package dev.ragnarok.fenrir

object Constants {
    const val API_VERSION = "5.186"
    const val AUTH_API_VERSION = API_VERSION

    const val DATABASE_FENRIR_VERSION = 52
    const val DATABASE_TEMPORARY_VERSION = 17
    const val EXPORT_SETTINGS_FORMAT = 1
    const val forceDeveloperMode: Boolean = BuildConfig.FORCE_DEVELOPER_MODE

    @AccountType
    val DEFAULT_ACCOUNT_TYPE: Int = AccountType.toAccountType(BuildConfig.DEFAULT_ACCOUNT_TYPE)

    const val FILE_PROVIDER_AUTHORITY: String = "${BuildConfig.APPLICATION_ID}.file_provider"
    const val VK_ANDROID_APP_VERSION_NAME = "10.0"
    const val VK_ANDROID_APP_VERSION_CODE = 62457
    const val AUTH_VK_ANDROID_APP_VERSION_NAME = "10.0"
    const val AUTH_VK_ANDROID_APP_VERSION_CODE = 62457
    const val VK_ANDROID_APP_SAK_VERSION = "24.0.6"
    const val KATE_APP_VERSION_NAME = "129 lite"
    const val KATE_APP_VERSION_CODE = 604
    const val IOS_APP_VERSION_CODE = 3893

    const val WEB_ORIGIN = "https://static.vk.ru"
    const val WEB_REFERER = "https://static.vk.ru/"

    const val API_ID: Int = BuildConfig.VK_API_APP_ID
    const val API_GROUP_ADMIN_ID: Int = BuildConfig.VK_API_GROUP_ADMIN_APP_ID
    const val SECRET: String = BuildConfig.VK_CLIENT_SECRET
    const val PHOTOS_PATH = "DCIM/Fenrir"
    const val AUDIO_PLAYER_SERVICE_IDLE = 300000
    const val PIN_DIGITS_COUNT = 4
    const val MAX_RECENT_CHAT_COUNT = 4
    const val FRAGMENT_CHAT_APP_BAR_VIEW_COUNT = 1
    const val FRAGMENT_CHAT_DOWN_MENU_VIEW_COUNT = 0
    const val PICASSO_TAG = "picasso_tag"

    val IS_DEBUG: Boolean = BuildConfig.DEBUG

    var DEVICE_COUNTRY_CODE = "ru"

    const val API_TIMEOUT = 25L
    const val EXO_PLAYER_TIMEOUT = 60L
    const val UPLOAD_TIMEOUT = 3600L
    const val DOWNLOAD_TIMEOUT = 3600L
    const val GIF_TIMEOUT = 5L
    const val LONGPOLL_TIMEOUT = 45L
    const val LONGPOLL_WAIT = 25L
    const val PICASSO_TIMEOUT = 15L
    const val MAX_AUTOPLAY_VIDEO_IN_POST = 1
    const val MAX_TEXT_LENGTH_FOR_STICKER_HELP = 20

    val CATALOG_V2_IGNORE_SECTIONS = arrayOf("podcasts", "radiostations", "audio_kids")
    const val CATALOG_V2_APPLIED_TOGGLES =
        "[{\"enabled\":1,\"name\":\"ctlg_audio_header_redesign\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_android_auto_shows_tab\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_friends_and_followers\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_object_history\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_mm_search_entry\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_search_blended\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_search_blended_glob\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_mm_tracks_filters\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_com_subscriptions\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_mm_redesign\",\"value\":\"\"},{\"enabled\":1,\"name\":\"ctlg_audio_main_mix_expansion\",\"value\":\"\"}]"
}