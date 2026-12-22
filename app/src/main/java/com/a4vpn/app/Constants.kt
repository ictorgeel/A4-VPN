package com.a4vpn.app

object Constants {
    /** Only the app owner changes this endpoint. Server-list contents update without an APK rebuild. */
    const val SERVER_JSON_URL = "https://raw.githubusercontent.com/ictorgeel/A4-VPN/main/a4_config.json"
    /** Public service origin; no API credentials are embedded in this URL. */
    const val VIP_API_BASE_URL = "https://a4vipapi-377pa6j6.manus.space"
    const val GITHUB_OWNER = "ictorgeel"
    const val GITHUB_REPO = "A4-VPN"
    const val GITHUB_BRANCH = "main"
    const val GITHUB_FILE_PATH = "a4_config.json"
    /** Leave empty in source; an owner-controlled build or local preference may provide a token. */
    const val GITHUB_API_TOKEN = ""
    const val GITHUB_API_TOKEN_PREF = "github_api_token"
    const val PREFS = "a4_preferences"
    const val DARK_THEME = "dark_theme"
    const val LANGUAGE = "language"
    const val SERVER_CACHE = "server_cache"
    const val SERVER_CACHE_FETCHED_AT = "server_cache_fetched_at"
    const val SELECTED_SERVER = "selected_server"
    const val LAST_SERVER_ID = "last_server_id"
    /** Legacy migration key retained for installs created before LAST_SERVER_ID. */
    const val LAST_CONNECTED_SERVER_ID = "last_connected_server_id"
    const val LAST_CONNECTED_SERVER_JSON = "last_connected_server_json"
    const val VPN_AUTO_RECONNECT = "vpn_auto_reconnect"
    const val WAS_CONNECTED_BEFORE_LOSS = "was_connected_before_loss"
    const val WAS_CONNECTED_BEFORE_KILL = "was_connected_before_kill"
    const val USER_REQUESTED_DISCONNECT = "user_requested_disconnect"
    const val NETWORK_LOST_AT_MS = "network_lost_at_ms"
    const val VPN_LAST_NETWORK_HANDLE = "vpn_last_network_handle"
    const val VPN_SESSION_STARTED_AT_MS = "vpn_session_started_at_ms"
    const val LOGS = "a4_logs"
    const val NOTIFICATION_CHANNEL = "a4_vpn"
    const val ACTION_DISCONNECT = "com.a4vpn.app.ACTION_DISCONNECT"
    const val ACTION_REFRESH_NOTIFICATION = "com.a4vpn.app.ACTION_REFRESH_NOTIFICATION"
    const val ACTION_VPN_STATE = "com.a4vpn.app.ACTION_VPN_STATE"
    const val EXTRA_VPN_CONNECTED = "connected"
    const val EXTRA_VPN_ERROR = "error"
    const val EXTRA_VPN_RECONNECTING = "reconnecting"
    // Leave headroom for mobile transport and WebSocket/TLS encapsulation.
    const val DEFAULT_MTU = 1400
    /** Mobile-network fallback: omit IPv6 TUN routes and request IPv4-only DNS answers. */
    const val DISABLE_IPV6 = true
    const val SERVER_CONNECT_TIMEOUT_MS = 10_000
    const val SERVER_READ_TIMEOUT_MS = 15_000
    const val SERVER_MAX_BYTES = 1_048_576
}
