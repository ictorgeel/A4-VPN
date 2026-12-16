package com.a4vpn.admin.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class VipAdminResult(val status: String, val active: Boolean, val expiresAt: String?)
data class AdminDevice(val deviceId: String, val brand: String, val model: String, val androidVersion: String, val appVersion: String, val selectedServerName: String, val connectedServerName: String, val connected: Boolean, val accessTier: String, val lastActiveAt: String)
data class AdminDeviceSummary(val totalUsers: Int, val activeToday: Int, val vipCount: Int)
data class AdminDevicesResult(val summary: AdminDeviceSummary, val devices: List<AdminDevice>)

class VipAdminRepository {
    suspend fun devices(baseUrl: String, key: String): AdminDevicesResult = withContext(Dispatchers.IO) {
        val connection = openConnection(baseUrl, key, "POST", "users").apply { doOutput = true }
        try {
            connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw apiError(code, "users")
            val json = JSONObject(body)
            val summaryJson = json.optJSONObject("summary") ?: JSONObject()
            val summary = AdminDeviceSummary(summaryJson.optInt("totalUsers"), summaryJson.optInt("activeToday"), summaryJson.optInt("vipCount"))
            val list = json.optJSONArray("devices")
            val devices = buildList {
                if (list != null) for (index in 0 until list.length()) {
                    val item = list.optJSONObject(index) ?: continue
                    add(AdminDevice(item.cleanText("deviceId"), item.cleanText("brand"), item.cleanText("model"), item.cleanText("androidVersion"), item.cleanText("appVersion"), item.cleanText("selectedServerName"), item.cleanText("connectedServerName"), item.optBoolean("connected"), item.cleanText("accessTier").ifBlank { "Free" }, item.cleanText("lastActiveAt")))
                }
            }
            AdminDevicesResult(summary, devices)
        } finally { connection.disconnect() }
    }

    suspend fun lookup(baseUrl: String, key: String, deviceId: String) = request(baseUrl, key, "lookup", JSONObject().put("deviceId", deviceId))
    suspend fun grant(baseUrl: String, key: String, deviceId: String, months: Int, days: Int, hours: Int) = request(baseUrl, key, "grant", JSONObject().put("deviceId", deviceId).put("months", months).put("days", days).put("hours", hours))
    suspend fun revoke(baseUrl: String, key: String, deviceId: String) = request(baseUrl, key, "revoke", JSONObject().put("deviceId", deviceId))

    private suspend fun request(baseUrl: String, key: String, action: String, body: JSONObject): VipAdminResult = withContext(Dispatchers.IO) {
        val connection = openConnection(baseUrl, key, "POST", action).apply { doOutput = true }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val json = runCatching { JSONObject(stream?.bufferedReader()?.use { it.readText() }.orEmpty()) }.getOrElse { JSONObject() }
            if (code !in 200..299) throw apiError(code, action)
            VipAdminResult(json.optString("status", "unknown"), json.optBoolean("active", false), json.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" })
        } finally { connection.disconnect() }
    }

    private fun openConnection(baseUrl: String, key: String, method: String, endpoint: String): HttpURLConnection {
        val base = baseUrl.trim().trimEnd('/')
        if (!base.startsWith("https://")) throw IOException("VIP API base URL must start with https://")
        if (key.isBlank()) throw IOException("Enter the Admin API key in Settings")
        return (URL("$base/api/v1/admin/$endpoint").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer ${key.trim()}")
            setRequestProperty("x-admin-key", key.trim())
        }
    }

    private fun JSONObject.cleanText(name: String): String = opt(name)?.toString()?.trim()?.takeUnless {
        it.isEmpty() || it.equals("null", true) || it.equals("undefined", true) || it.equals("unknown", true)
    }.orEmpty()

    private fun apiError(code: Int, endpoint: String) = IOException(when (code) {
        401 -> "Admin API key rejected by POST /api/v1/admin/$endpoint (HTTP 401). Check VIP API settings."
        400 -> "Device ID or duration is invalid"
        else -> "VIP API request failed (HTTP $code)"
    })
}
