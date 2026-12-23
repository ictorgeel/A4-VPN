package com.a4vpn.app.data

import android.content.Context
import com.a4vpn.app.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val VIP_API_BASE_URL = "https://a4-vip-api.thant786178.workers.dev"
private const val PREF_VIP_DEVICE_ID = "vip_status_device_id"
private const val PREF_VIP_EXPIRES_AT = "vip_status_expires_at"
private const val PREF_VIP_CHECKED_AT = "vip_status_checked_at"

data class VipEntitlement(
    val deviceId: String,
    val active: Boolean,
    val status: String,
    val expiresAt: String,
    val expiresAtMillis: Long,
    val remainingSeconds: Long,
    val checkedAtMillis: Long,
    val fromCache: Boolean = false,
)

class VipStatusRepository(context: Context) {
    private val preferences = context.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    fun normalizedDeviceId(deviceId: String): String = deviceId.trim().lowercase(Locale.ROOT)

    /** Returns only an unexpired cache entry for this normalized device ID; stale/mismatched entries are erased. */
    fun activeCachedStatus(deviceId: String): VipEntitlement? {
        val normalized = normalizedDeviceId(deviceId)
        val cachedId = preferences.getString(PREF_VIP_DEVICE_ID, "").orEmpty()
        val expiryText = preferences.getString(PREF_VIP_EXPIRES_AT, "").orEmpty()
        val expiryMillis = parseExpiryMillis(expiryText)
        if (normalized.isBlank() || cachedId != normalized || expiryMillis <= System.currentTimeMillis()) {
            clearCache()
            return null
        }
        val remaining = ((expiryMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        return VipEntitlement(
            deviceId = normalized,
            active = true,
            status = "active",
            expiresAt = expiryText,
            expiresAtMillis = expiryMillis,
            remainingSeconds = remaining,
            checkedAtMillis = preferences.getLong(PREF_VIP_CHECKED_AT, 0L),
            fromCache = true,
        )
    }

    /** Clear only expired or wrong-device VIP cache before a manual check, preserving valid offline entitlement. */
    fun clearStaleCacheFor(deviceId: String) {
        activeCachedStatus(deviceId)
    }

    fun cacheStatus(status: VipEntitlement) {
        val normalized = normalizedDeviceId(status.deviceId)
        if (status.active && normalized.isNotBlank() && status.expiresAtMillis > System.currentTimeMillis()) {
            preferences.edit()
                .putString(PREF_VIP_DEVICE_ID, normalized)
                .putString(PREF_VIP_EXPIRES_AT, status.expiresAt)
                .putLong(PREF_VIP_CHECKED_AT, status.checkedAtMillis)
                .apply()
        } else {
            clearCache()
        }
    }

    fun clearCache() {
        preferences.edit().remove(PREF_VIP_DEVICE_ID).remove(PREF_VIP_EXPIRES_AT).remove(PREF_VIP_CHECKED_AT).apply()
    }

    suspend fun fetchStatus(deviceId: String): VipEntitlement = withContext(Dispatchers.IO) {
        val normalized = normalizedDeviceId(deviceId)
        if (normalized.isBlank()) throw IOException("Android Device ID is unavailable")
        val encodedId = URLEncoder.encode(normalized, "UTF-8")
        val url = "$VIP_API_BASE_URL/api/vip/status?device_id=$encodedId&check=${System.currentTimeMillis()}"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = Constants.VIP_CONNECT_TIMEOUT_MS
            readTimeout = Constants.VIP_READ_TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("VIP status HTTP $code")
            val json = JSONObject(body)
            val expiresAt = json.optString("expires_at").takeUnless { it == "null" }.orEmpty()
            val expiryMillis = parseExpiryMillis(expiresAt)
            val now = System.currentTimeMillis()
            val serverActive = json.optBoolean("active", json.optString("status").equals("active", ignoreCase = true))
            val statusText = json.optString("status", if (serverActive) "active" else "expired")
            val active = serverActive && expiryMillis > now && statusText.equals("active", ignoreCase = true)
            VipEntitlement(
                deviceId = normalized,
                active = active,
                status = if (active) "active" else statusText.lowercase(Locale.ROOT),
                expiresAt = expiresAt,
                expiresAtMillis = expiryMillis,
                remainingSeconds = if (active) ((expiryMillis - now + 999L) / 1000L) else 0L,
                checkedAtMillis = now,
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun parseExpiryMillis(value: String): Long {
        if (value.isBlank() || value == "null") return 0L
        val formats = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
        )
        for (format in formats) {
            val parsed = runCatching {
                SimpleDateFormat(format, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(value)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return runCatching { Date.parse(value) }.getOrDefault(0L)
    }
}
