package com.a4vpn.app.data

import android.content.SharedPreferences
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Shared validation and persistence for the device's last verified VIP entitlement. */
object VipEntitlement {
    private const val ACTIVE_KEY = "vip_verified_active"
    private const val EXPIRY_MS_KEY = "vip_expiry_ms"
    private const val EXPIRY_ISO_KEY = "vip_expiry_iso"

    private val expiryPatterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )

    fun parseExpiryMillis(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        for (pattern in expiryPatterns) {
            val format = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val position = ParsePosition(0)
            val date = format.parse(value.trim(), position)
            if (date != null && position.index == value.trim().length) return date.time
        }
        return null
    }

    fun isActive(active: Boolean, expiry: String?, nowMs: Long = System.currentTimeMillis()): Boolean =
        active && (parseExpiryMillis(expiry) ?: 0L) > nowMs

    fun save(preferences: SharedPreferences, active: Boolean, expiry: String?) {
        val expiryMs = parseExpiryMillis(expiry) ?: 0L
        val valid = active && expiryMs > System.currentTimeMillis()
        preferences.edit()
            .putBoolean(ACTIVE_KEY, valid)
            .putLong(EXPIRY_MS_KEY, expiryMs)
            .putString(EXPIRY_ISO_KEY, expiry)
            .apply()
    }

    fun cachedExpiry(preferences: SharedPreferences, nowMs: Long = System.currentTimeMillis()): String? {
        val expiryIso = preferences.getString(EXPIRY_ISO_KEY, null)
        val verified = preferences.getBoolean(ACTIVE_KEY, false)
        // The ISO timestamp is the canonical value; do not let a stale/mismatched
        // millisecond key incorrectly override it. The millis key is retained for
        // compatibility with older app versions and refreshed on every save.
        return expiryIso?.takeIf { verified && parseExpiryMillis(it)?.let { parsed -> parsed > nowMs } == true }
    }

    fun isCachedActive(preferences: SharedPreferences, nowMs: Long = System.currentTimeMillis()): Boolean =
        cachedExpiry(preferences, nowMs) != null
}
