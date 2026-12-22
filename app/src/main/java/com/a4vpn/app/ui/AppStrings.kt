package com.a4vpn.app.ui

import java.util.Locale

data class UiMessage(val key: String, val arguments: List<Any?> = emptyList()) {
    fun resolve(language: String): String = AppStrings.text(key, language, *arguments.toTypedArray())
}

/** All app-owned, user-visible labels and messages for the supported languages. */
object AppStrings {
    private val en = mapOf(
        "servers" to "Servers", "settings" to "Settings", "logs" to "Connection logs", "home" to "Home",
        "tagline" to "Your private connection, one tap away", "connected" to "CONNECTED", "connecting" to "CONNECTING", "disconnected" to "DISCONNECTED",
        "connect" to "CONNECT", "disconnect" to "Disconnect", "wait" to "PLEASE WAIT", "duration" to "Connection time", "status" to "Status",
        "connecting_server" to "Connecting to server…", "ready" to "Ready to connect", "connected_server" to "Connected server", "selected_server" to "Selected server",
        "choose_server" to "Choose a server", "no_server_selected" to "Choose a server before connecting.",
        "download_speed" to "Download Speed", "upload_speed" to "Upload Speed", "downloaded" to "Downloaded", "uploaded" to "Uploaded",
        "select_server_title" to "Choose a server", "available_servers" to "%1\$d servers available", "loading" to "Loading…", "refresh" to "Refresh",
        "unavailable" to "This server is unavailable.", "selected" to "SELECTED", "free" to "Free", "vip" to "VIP", "other_regions" to "Other regions",
        "disconnect_before_switching" to "Disconnect from the VPN before switching servers.", "vip_checking" to "Checking VIP access…",
        "vip_active_until" to "Active · expires %1\$s", "vip_active_label" to "Active", "vip_expiry_line" to "Expires %1\$s", "vip_active" to "VIP access is active", "vip_inactive" to "VIP access is not active",
        "vip_locked_connect" to "VIP locked · verify access in Settings to connect", "vip_locked_card" to "Locked · VIP access required",
        "vip_check_failed" to "Could not verify VIP access. Check your connection and retry.", "vip_check_api_error" to "VIP verification failed (%1\$s). Check your connection and retry.", "vip_cached_active" to "Using saved VIP access · expires %1\$s", "vip_expired" to "VIP access is locked or expired. Refresh your status.",
        "check_vip" to "Check VIP status", "refresh_vip" to "Refresh VIP status", "vip_status_title" to "VIP Access",
        "server_list_updated" to "Server list updated.", "server_list_saved" to "Using the saved server list.", "server_list_default" to "Using the default server list.",
        "server_refresh_saved" to "Could not refresh servers. Showing the saved list.", "server_refresh_default" to "Could not refresh servers. Showing the default list.",
        "server_list_read_failed" to "Could not read the server list.", "server_removed_disconnected" to "The selected server was removed. VPN disconnected.",
        "server_unavailable" to "This server is unavailable.", "server_config_incomplete" to "This server configuration is incomplete.",
        "unsupported_xhttp" to "Xray XHTTP is not supported by this sing-box version. Use HTTPUpgrade or WebSocket.",
        "vip_expired_select" to "VIP access is required to select this server.", "vip_check_wait" to "VIP access is being checked. Please wait.",
        "service_start_failed" to "Could not start the VPN service.", "vpn_start_failed" to "Could not connect to the VPN.", "vip_server_start_failed" to "Could not connect to this VIP server. Check its configuration or try another VIP server; diagnostic details are in Connection logs.",
        "language_setting" to "Language", "myanmar" to "မြန်မာ", "english" to "English", "device_id" to "Device ID",
        "device_id_unavailable" to "Unavailable", "copy_device_id" to "Copy device ID", "device_id_copied" to "Device ID copied",
        "appearance" to "Light / Dark Theme", "appearance_subtitle" to "Light-Dark", "light_mode" to "Light", "dark_mode" to "Dark", "contact" to "Contact",
        "contact_telegram" to "Contact us on Telegram", "app_version" to "Version %1\$s", "copy_logs" to "Copy logs", "back" to "Back",
        "choose_server_title" to "Choose a server", "fetching" to "Refreshing…", "refresh_servers" to "Refresh server list",
        "online_list" to "Online list", "saved_list" to "Saved list", "default_list" to "Default list", "last_fetched" to "Last updated",
        "country_flag_description" to "%1\$s flag", "ping" to "Ping", "signal_strength" to "Signal quality", "ping_pending" to "Checking…", "ping_unavailable" to "— ms", "ping_ms" to "%1\$d ms",
        "vpn_saved_offline" to "VPN profile saved · no internet connection", "notification_connecting" to "Connecting securely…", "reconnecting" to "RECONNECTING", "waiting_for_network" to "Waiting for internet · will reconnect automatically", "network_restored" to "Internet restored · reconnecting…", "reconnect_timed_out" to "Still trying in the background. Check your connection or tap Connect to retry.", "recovery_in_progress" to "VPN recovery is in progress. Wait before switching servers."
    )

    private val my = mapOf(
        "servers" to "ဆာဗာများ", "settings" to "ဆက်တင်များ", "logs" to "ချိတ်ဆက်မှုမှတ်တမ်း", "home" to "ပင်မ",
        "tagline" to "တစ်ချက်နှိပ်ရုံဖြင့် လုံခြုံစွာချိတ်ဆက်ပါ", "connected" to "ချိတ်ဆက်ပြီး", "connecting" to "ချိတ်ဆက်နေသည်", "disconnected" to "မချိတ်ဆက်ရသေးပါ",
        "connect" to "ချိတ်ဆက်ရန်", "disconnect" to "အဆက်ဖြတ်ရန်", "wait" to "ခဏစောင့်ပါ", "duration" to "ချိတ်ဆက်ထားချိန်", "status" to "အခြေအနေ",
        "connecting_server" to "ဆာဗာသို့ ချိတ်ဆက်နေသည်…", "ready" to "ချိတ်ဆက်ရန် အသင့်ဖြစ်ပါပြီ", "connected_server" to "ချိတ်ဆက်ထားသော ဆာဗာ", "selected_server" to "ရွေးထားသော ဆာဗာ",
        "choose_server" to "ဆာဗာရွေးပါ", "no_server_selected" to "ချိတ်ဆက်ရန် ဆာဗာကို အရင်ရွေးချယ်ပါ။",
        "download_speed" to "ဒေါင်းလုဒ်အမြန်နှုန်း", "upload_speed" to "အပ်လုဒ်အမြန်နှုန်း", "downloaded" to "ဒေါင်းလုဒ်အသုံးပြုပြီး", "uploaded" to "အပ်လုဒ်အသုံးပြုပြီး",
        "select_server_title" to "ဆာဗာရွေးရန်", "available_servers" to "ဆာဗာ %1\$d ခု ရရှိနိုင်သည်", "loading" to "ဖတ်နေသည်…", "refresh" to "အသစ်ပြန်ယူရန်",
        "unavailable" to "ဤဆာဗာကို အသုံးမပြုနိုင်ပါ။", "selected" to "ရွေးထားသည်", "free" to "အခမဲ့", "vip" to "VIP", "other_regions" to "အခြားဒေသများ",
        "disconnect_before_switching" to "ဆာဗာပြောင်းရန် VPN ကို အရင်ဖြုတ်ပါ။", "vip_checking" to "VIP အသုံးပြုခွင့် စစ်ဆေးနေသည်…",
        "vip_active_until" to "အသုံးပြုခွင့်ရှိသည် · သက်တမ်းကုန်ချိန် %1\$s", "vip_active_label" to "အသုံးပြုခွင့်ရှိသည်", "vip_expiry_line" to "သက်တမ်းကုန်ချိန် %1\$s", "vip_active" to "VIP အသုံးပြုခွင့်ရှိသည်", "vip_inactive" to "VIP အသုံးပြုခွင့်မရှိပါ",
        "vip_locked_connect" to "VIP ဆာဗာပိတ်ထားသည် · ချိတ်ဆက်ရန် ဆက်တင်တွင် အသုံးပြုခွင့်စစ်ပါ", "vip_locked_card" to "ပိတ်ထားသည် · VIP အသုံးပြုခွင့်လိုအပ်သည်",
        "vip_check_failed" to "VIP အသုံးပြုခွင့် မစစ်ဆေးနိုင်ပါ။ အင်တာနက်စစ်ပြီး ထပ်ကြိုးစားပါ။", "vip_check_api_error" to "VIP စစ်ဆေးမှု မအောင်မြင်ပါ (%1\$s)။ အင်တာနက်စစ်ပြီး ထပ်ကြိုးစားပါ။", "vip_cached_active" to "သိမ်းထားသော VIP အသုံးပြုခွင့်ကို သုံးနေသည် · သက်တမ်းကုန်ချိန် %1\$s", "vip_expired" to "VIP အသုံးပြုခွင့် ပိတ်ထားသည် သို့မဟုတ် သက်တမ်းကုန်ပါပြီ။ အခြေအနေပြန်စစ်ပါ။",
        "check_vip" to "VIP အခြေအနေစစ်ဆေးရန်", "refresh_vip" to "VIP အခြေအနေပြန်စစ်ရန်", "vip_status_title" to "VIP အသုံးပြုခွင့်",
        "server_list_updated" to "ဆာဗာစာရင်း အသစ်ရပါပြီ။", "server_list_saved" to "သိမ်းထားသော ဆာဗာစာရင်းကို အသုံးပြုနေပါသည်။", "server_list_default" to "မူလ ဆာဗာစာရင်းကို အသုံးပြုနေပါသည်။",
        "server_refresh_saved" to "ဆာဗာစာရင်း အသစ်မရပါ။ သိမ်းထားသောစာရင်းကို ပြနေပါသည်။", "server_refresh_default" to "ဆာဗာစာရင်း အသစ်မရပါ။ မူလစာရင်းကို ပြနေပါသည်။",
        "server_list_read_failed" to "ဆာဗာစာရင်းကို ဖတ်၍မရပါ။", "server_removed_disconnected" to "ရွေးထားသော ဆာဗာကို ဖယ်ရှားလိုက်ပါပြီ။ VPN ကို ဖြုတ်လိုက်ပါသည်။",
        "server_unavailable" to "ဤဆာဗာကို အသုံးမပြုနိုင်ပါ။", "server_config_incomplete" to "ဤဆာဗာ၏ ချိတ်ဆက်မှုအချက်အလက် မပြည့်စုံပါ။",
        "unsupported_xhttp" to "ဤ sing-box ဗားရှင်းတွင် Xray XHTTP ကို မပံ့ပိုးပါ။ HTTPUpgrade သို့မဟုတ် WebSocket ကို သုံးပါ။",
        "vip_expired_select" to "ဤဆာဗာကို ရွေးရန် VIP အသုံးပြုခွင့်လိုအပ်ပါသည်။", "vip_check_wait" to "VIP အသုံးပြုခွင့် စစ်ဆေးနေသည်။ ခဏစောင့်ပါ။",
        "service_start_failed" to "VPN ဝန်ဆောင်မှုကို စတင်၍မရပါ။", "vpn_start_failed" to "VPN ချိတ်ဆက်၍မရပါ။", "vip_server_start_failed" to "ဤ VIP ဆာဗာသို့ ချိတ်ဆက်၍မရပါ။ ၎င်း၏ဖွဲ့စည်းပုံကို စစ်ဆေးပါ သို့မဟုတ် အခြား VIP ဆာဗာကို ရွေးပါ။ အသေးစိတ်မှတ်တမ်းကို Connection logs တွင် ကြည့်ပါ။",
        "language_setting" to "ဘာသာစကားပြောင်းရန်", "myanmar" to "မြန်မာ", "english" to "English", "device_id" to "စက်အမှတ်အသား",
        "device_id_unavailable" to "မရရှိနိုင်ပါ", "copy_device_id" to "စက်အမှတ်အသား ကူးယူရန်", "device_id_copied" to "စက်အမှတ်အသားကို ကူးယူပြီးပါပြီ",
        "appearance" to "နေ့ / ည အပြင်အဆင်", "appearance_subtitle" to "အလင်း-မှောင်", "light_mode" to "အလင်းမုဒ်", "dark_mode" to "အမှောင်မုဒ်", "contact" to "ဆက်သွယ်ရန်",
        "contact_telegram" to "Telegram မှတစ်ဆင့် ဆက်သွယ်ရန်", "app_version" to "ဗားရှင်း %1\$s", "copy_logs" to "မှတ်တမ်းကူးရန်", "back" to "နောက်သို့",
        "choose_server_title" to "ဆာဗာရွေးရန်", "fetching" to "အသစ်ယူနေသည်…", "refresh_servers" to "ဆာဗာစာရင်းအသစ်ယူရန်",
        "online_list" to "အွန်လိုင်းစာရင်း", "saved_list" to "သိမ်းထားသောစာရင်း", "default_list" to "မူလစာရင်း", "last_fetched" to "နောက်ဆုံးအသစ်ယူချိန်",
        "country_flag_description" to "%1\$s အလံ", "ping" to "တုံ့ပြန်ချိန်", "signal_strength" to "ဆက်သွယ်မှုအရည်အသွေး", "ping_pending" to "စစ်ဆေးနေသည်…", "ping_unavailable" to "— ms", "ping_ms" to "%1\$d ms",
        "vpn_saved_offline" to "VPN အချက်အလက်ကို သိမ်းထားသည် · အင်တာနက်မရှိပါ", "notification_connecting" to "လုံခြုံစွာ ချိတ်ဆက်နေသည်…", "reconnecting" to "ပြန်လည်ချိတ်ဆက်နေသည်", "waiting_for_network" to "အင်တာနက်ကို စောင့်နေသည် · အလိုအလျောက် ပြန်ချိတ်ဆက်ပါမည်", "network_restored" to "အင်တာနက် ပြန်ရပါပြီ · ပြန်ချိတ်ဆက်နေသည်…", "reconnect_timed_out" to "နောက်ကွယ်တွင် ဆက်လက်ကြိုးစားနေပါသည်။ အင်တာနက်စစ်ဆေးပါ သို့မဟုတ် ပြန်ချိတ်ဆက်ရန် နှိပ်ပါ။", "recovery_in_progress" to "VPN ပြန်လည်ချိတ်ဆက်ရန် ကြိုးစားနေပါသည်။ ဆာဗာမပြောင်းမီ ခဏစောင့်ပါ။"
    )

    fun text(key: String, language: String, vararg arguments: Any?): String {
        val template = (if (language == "my") my else en)[key] ?: en[key] ?: key
        if (arguments.isEmpty()) return template
        return runCatching { String.format(Locale.ROOT, template, *arguments) }.getOrDefault(template)
    }
}
