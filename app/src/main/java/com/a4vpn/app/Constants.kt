package com.a4vpn.app

object Constants {
    /** Only the app owner changes this endpoint. Server-list contents update without an APK rebuild. */
    const val SERVER_JSON_URL = "https://raw.githubusercontent.com/ictorgeel/A4-VPN/main/kkvpn_config.json"
    const val PREFS = "a4_preferences"
    const val SERVER_CACHE = "server_cache"
    const val SERVER_CACHE_FETCHED_AT = "server_cache_fetched_at"
    const val SELECTED_SERVER = "selected_server"
    const val LOGS = "a4_logs"
    const val NOTIFICATION_CHANNEL = "a4_vpn"
    const val DEFAULT_MTU = 1500
    const val SERVER_CONNECT_TIMEOUT_MS = 10_000
    const val SERVER_READ_TIMEOUT_MS = 15_000
    const val SERVER_MAX_BYTES = 1_048_576
}
