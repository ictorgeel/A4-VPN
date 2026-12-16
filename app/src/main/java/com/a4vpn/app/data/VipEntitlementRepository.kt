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

class VipEntitlementRepository(private val context: Context) {
    suspend fun check(selectedServerId: String? = null, selectedServerName: String? = null, connectedServerId: String? = null, connectedServerName: String? = null, isConnected: Boolean = false): VipStatus = withContext(Dispatchers.IO) {
        val base = Constants.VIP_API_BASE_URL.trim().trimEnd('/')
        if (!base.startsWith("https://")) throw IOException("VIP API endpoint is not configured for HTTPS")
        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)?.trim().orEmpty()
        if (deviceId.isBlank()) throw IOException("Device ID is unavailable")
        val connection = (URL("$base/api/v1/device/status").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            val selected = selectedServerId.orEmpty()
            val heartbeat = JSONObject()
                .put("deviceId", deviceId)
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
            if (code !in 200..299) throw IOException("VIP check failed (HTTP $code)")
            val json = JSONObject(text)
            VipStatus(json.optString("status", "unknown"), json.optBoolean("active", false), json.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" })
        } finally {
            connection.disconnect()
        }
    }
}
