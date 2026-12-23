package com.a4vpn.app.data

import android.content.Context
import android.provider.Settings
import com.a4vpn.app.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class VipStatus(val status: String, val active: Boolean, val expiresAt: String?)

class VipEntitlementRepository(private val context: Context) {
    @Suppress("UNUSED_PARAMETER")
    suspend fun check(
        selectedServerId: String? = null,
        selectedServerName: String? = null,
        connectedServerId: String? = null,
        connectedServerName: String? = null,
        isConnected: Boolean = false,
    ): VipStatus = withContext(Dispatchers.IO) {
        val base = Constants.VIP_API_BASE_URL.trim().trimEnd('/')
        if (!base.startsWith("https://", ignoreCase = true)) throw IOException("VIP API endpoint is not configured for HTTPS")
        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)?.trim().orEmpty()
        if (deviceId.isBlank()) throw IOException("Device ID is unavailable")
        val encodedId = URLEncoder.encode(deviceId, "UTF-8")
        val connection = (URL("$base/api/vip/status?device_id=$encodedId").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("VIP check failed (HTTP $code)")
            val json = JSONObject(text)
            val active = json.optBoolean("active", false)
            val status = json.optString("status").takeIf { it.isNotBlank() && it != "null" }
                ?: if (active) "active" else "inactive"
            val expiresAt = json.optString("expires_at").takeIf { it.isNotBlank() && it != "null" }
                ?: json.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" }
            VipStatus(status, active, expiresAt)
        } finally {
            connection.disconnect()
        }
    }
}
