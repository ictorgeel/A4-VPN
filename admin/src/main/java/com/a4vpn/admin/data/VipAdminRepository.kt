package com.a4vpn.admin.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

 data class VipAdminResult(val status: String, val active: Boolean, val expiresAt: String?)

class VipAdminRepository {
    suspend fun lookup(baseUrl: String, key: String, deviceId: String) = request(baseUrl, key, "lookup", JSONObject().put("deviceId", deviceId))
    suspend fun grant(baseUrl: String, key: String, deviceId: String, months: Int, days: Int, hours: Int) = request(baseUrl, key, "grant", JSONObject().put("deviceId", deviceId).put("months", months).put("days", days).put("hours", hours))
    suspend fun revoke(baseUrl: String, key: String, deviceId: String) = request(baseUrl, key, "revoke", JSONObject().put("deviceId", deviceId))

    private suspend fun request(baseUrl: String, key: String, action: String, body: JSONObject): VipAdminResult = withContext(Dispatchers.IO) {
        val base = baseUrl.trim().trimEnd('/')
        if (!base.startsWith("https://")) throw IOException("VIP API base URL must start with https://")
        if (key.isBlank()) throw IOException("Enter the Admin API key in Settings")
        val connection = (URL("$base/api/v1/admin/$action").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer ${key.trim()}")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val json = runCatching { JSONObject(stream?.bufferedReader()?.use { it.readText() }.orEmpty()) }.getOrElse { JSONObject() }
            if (code !in 200..299) throw IOException(when (code) {
                401 -> "Admin API key was rejected"
                400 -> "Device ID or duration is invalid"
                else -> "VIP API request failed (HTTP $code)"
            })
            VipAdminResult(json.optString("status", "unknown"), json.optBoolean("active", false), json.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" })
        } finally { connection.disconnect() }
    }
}
