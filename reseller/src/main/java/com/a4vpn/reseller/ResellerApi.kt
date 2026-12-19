package com.a4vpn.reseller

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val MAX_DURATION_HOURS = 2_147_483_647L

data class VipSnapshot(
    val active: Boolean,
    val status: String,
    val expiresAt: String?
)

class ResellerAuthException : IOException()

class ResellerApiException(val httpStatus: Int, val code: String) : IOException()

class ResellerApi {
    suspend fun status(token: String, deviceId: String): VipSnapshot =
        post(token, "status", JSONObject().put("deviceId", deviceId))

    suspend fun grant(token: String, deviceId: String, durationHours: Long): VipSnapshot {
        if (durationHours <= 0L) throw ResellerApiException(400, "invalid_duration")
        if (durationHours > MAX_DURATION_HOURS) throw ResellerApiException(400, "duration_limit_exceeded")
        return post(token, "grant", JSONObject().put("deviceId", deviceId).put("durationHours", durationHours))
    }

    suspend fun revoke(token: String, deviceId: String): VipSnapshot =
        post(token, "revoke", JSONObject().put("deviceId", deviceId))

    private suspend fun post(token: String, action: String, body: JSONObject): VipSnapshot = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (!TOKEN_PATTERN.matches(cleanToken)) throw ResellerAuthException()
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
            val httpStatus = connection.responseCode
            val stream = if (httpStatus in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
            if (httpStatus !in 200..299) {
                if (httpStatus == 401) throw ResellerAuthException()
                throw ResellerApiException(httpStatus, json.optString("error", "request_failed"))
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
