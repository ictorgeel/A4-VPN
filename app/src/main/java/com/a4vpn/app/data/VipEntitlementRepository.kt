package com.a4vpn.app.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.a4vpn.app.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class VipStatus(val status: String, val active: Boolean, val expiresAt: String?)

class VipCheckException(val errorCode: String, message: String) : IOException(message)

class VipEntitlementRepository(private val context: Context) {
    suspend fun check(selectedServerId: String? = null, selectedServerName: String? = null, connectedServerId: String? = null, connectedServerName: String? = null, isConnected: Boolean = false): VipStatus = withContext(Dispatchers.IO) {
        val base = Constants.VIP_API_BASE_URL.trim().trimEnd('/')
        if (!base.startsWith("https://")) throw VipCheckException("ENDPOINT_CONFIG", "VIP endpoint must use HTTPS")
        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)?.trim().orEmpty()
        if (deviceId.isBlank()) throw VipCheckException("DEVICE_ID_UNAVAILABLE", "Device ID is unavailable")
        val connection = (URL("$base/api/v1/device/status").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty("X-Device-ID", deviceId)
        }
        try {
            val selected = selectedServerId.orEmpty()
            val heartbeat = JSONObject()
                .put("deviceId", deviceId)
                .put("device_id", deviceId)
                .put("brand", Build.MANUFACTURER.orEmpty())
                .put("model", Build.MODEL.orEmpty())
                .put("androidVersion", Build.VERSION.RELEASE.orEmpty())
                .put("appVersion", com.a4vpn.app.BuildConfig.VERSION_NAME)
                .put("selectedServerId", if (isConnected) selected else "")
                .put("selectedServerName", if (isConnected) selectedServerName.orEmpty() else "")
                .put("connectedServerId", if (isConnected) connectedServerId.orEmpty() else "")
                .put("connectedServerName", if (isConnected) connectedServerName.orEmpty() else "")
                .put("connected", isConnected)
            connection.outputStream.use { it.write(heartbeat.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw VipCheckException("HTTP_$code", "VIP status API returned HTTP $code")
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                throw VipCheckException("INVALID_JSON", "VIP status API returned invalid JSON")
            }
            val activeValue = json.opt("active")
            val active = when (activeValue) {
                is Boolean -> activeValue
                is String -> activeValue.equals("true", ignoreCase = true)
                else -> false
            }
            val expiry = sequenceOf("expiresAt", "expires_at", "expiry", "expiration")
                .map { json.optString(it) }
                .firstOrNull { it.isNotBlank() && it != "null" }
            if (activeValue == null || activeValue == JSONObject.NULL) {
                throw VipCheckException("ACTIVE_FIELD_MISSING", "VIP status response is missing active")
            }
            if (active && com.a4vpn.app.data.VipEntitlement.parseExpiryMillis(expiry) == null) {
                throw VipCheckException("EXPIRY_INVALID", "VIP status response has no valid expiry")
            }
            VipStatus(json.optString("status", "unknown"), active, expiry)
        } finally {
            connection.disconnect()
        }
    }
}
