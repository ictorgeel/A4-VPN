package com.a4vpn.reseller

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class VipSnapshot(
    val active: Boolean,
    val status: String,
    val expiresAt: String?
)

class ResellerAuthException(message: String) : IOException(message)

class ResellerApi {
    suspend fun status(token: String, deviceId: String): VipSnapshot =
        post(token, "status", JSONObject().put("deviceId", deviceId))

    suspend fun grant(token: String, deviceId: String, durationHours: Int): VipSnapshot {
        require(durationHours in 1..8760) { "Choose a duration from 1 hour to 365 days." }
        return post(token, "grant", JSONObject().put("deviceId", deviceId).put("durationHours", durationHours))
    }

    suspend fun revoke(token: String, deviceId: String): VipSnapshot =
        post(token, "revoke", JSONObject().put("deviceId", deviceId))

    private suspend fun post(token: String, action: String, body: JSONObject): VipSnapshot = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (!TOKEN_PATTERN.matches(cleanToken)) throw ResellerAuthException("Enter a valid reseller token.")
        val connection = (URL("$API_BASE_URL/api/v1/reseller/vip/$action").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 15_000
            doOutput = true
            useCaches = false
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $cleanToken")
            setRequestProperty("x-reseller-token", cleanToken)
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
            if (code !in 200..299) {
                val error = json.optString("error")
                when (code) {
                    401 -> throw ResellerAuthException("Reseller token rejected. Sign in with a valid token.")
                    403 -> throw IOException(if (error == "reseller_disabled") "This reseller account is disabled." else "This reseller request is forbidden.")
                    400 -> throw IOException("Check the Device ID and duration, then try again.")
                    else -> throw IOException("VIP request failed (HTTP $code).")
                }
            }
            val expiresAt = json.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" }
            VipSnapshot(json.optBoolean("active"), json.optString("status", "unknown"), expiresAt)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val API_BASE_URL = "https://a4vipapi-377pa6j6.manus.space"
        private val TOKEN_PATTERN = Regex("a4r_[A-Za-z0-9_-]{40,}")
    }
}
