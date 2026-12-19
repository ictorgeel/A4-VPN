package com.a4vpn.admin.ui

/** Strings introduced for reseller administration; language is persisted by CredentialStore. */
object AdminStrings {
    private val en = mapOf(
        "settings" to "Settings", "configs" to "Configs", "users" to "Users", "device_id" to "Device ID",
        "reseller_logs" to "Reseller Logs", "audit_logs" to "Audit Logs", "resellers" to "Resellers",
        "language" to "Language", "english" to "English", "burmese" to "မြန်မာ",
        "filter_reseller" to "Filter by reseller", "all_resellers" to "All resellers", "search_device" to "Search Device ID",
        "all" to "All", "grant" to "Grant", "extend" to "Extend", "revoke" to "Revoke",
        "duration" to "Duration", "new_expiry" to "New expiry", "created" to "Created", "no_logs" to "No audit logs found",
        "name" to "Reseller name", "create" to "Create reseller", "active" to "Active", "inactive" to "Inactive",
        "rotate" to "Rotate token", "token_title" to "One-time token", "token_warning" to "Copy this token now. It will not be shown again.",
        "copy" to "Copy", "close" to "Close", "copied" to "Token copied", "no_resellers" to "No resellers found"
    )
    private val my = mapOf(
        "settings" to "ဆက်တင်များ", "configs" to "ဖွဲ့စည်းပုံများ", "users" to "အသုံးပြုသူများ", "device_id" to "Device ID",
        "reseller_logs" to "ပြန်လည်ရောင်းချသူ မှတ်တမ်းများ", "audit_logs" to "စစ်ဆေးမှုမှတ်တမ်းများ", "resellers" to "ပြန်လည်ရောင်းချသူများ",
        "language" to "ဘာသာစကား", "english" to "အင်္ဂလိပ်", "burmese" to "မြန်မာ",
        "filter_reseller" to "ပြန်လည်ရောင်းချသူဖြင့် စစ်ထုတ်ရန်", "all_resellers" to "အားလုံးသော ပြန်လည်ရောင်းချသူများ", "search_device" to "Device ID ရှာရန်",
        "all" to "အားလုံး", "grant" to "ခွင့်ပြု", "extend" to "သက်တမ်းတိုး", "revoke" to "ပယ်ဖျက်",
        "duration" to "ကြာချိန်", "new_expiry" to "သက်တမ်းကုန်ဆုံးချိန်အသစ်", "created" to "ဖန်တီးချိန်", "no_logs" to "စစ်ဆေးမှုမှတ်တမ်း မတွေ့ပါ",
        "name" to "ပြန်လည်ရောင်းချသူအမည်", "create" to "ပြန်လည်ရောင်းချသူ ဖန်တီးရန်", "active" to "အသုံးပြုနေသည်", "inactive" to "ပိတ်ထားသည်",
        "rotate" to "Token အသစ်ပြုလုပ်ရန်", "token_title" to "တစ်ကြိမ်သာပြသမည့် token", "token_warning" to "ဤ token ကို ယခုပင် ကူးယူပါ။ နောက်တစ်ကြိမ် ပြသမည်မဟုတ်ပါ။",
        "copy" to "ကူးယူရန်", "close" to "ပိတ်ရန်", "copied" to "Token ကူးယူပြီးပါပြီ", "no_resellers" to "ပြန်လည်ရောင်းချသူ မတွေ့ပါ"
    )
    fun text(locale: String, key: String): String = (if (locale == "my") my else en)[key] ?: en.getValue(key)
}
