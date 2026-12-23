package com.a4vpn.admin.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val DEFAULT_VIP_API_BASE = "https://a4-vip-api.thant786178.workers.dev"

data class WorkerDevice(
    val deviceId: String,
    val planName: String,
    val expiresAt: String,
    val active: Boolean,
)

data class WorkerVipStatus(
    val deviceId: String,
    val status: String,
    val active: Boolean,
    val expiresAt: String,
    val remainingDays: Int,
    val remainingSeconds: Long,
)

data class WorkerReseller(
    val id: Long,
    val name: String,
    val isActive: Boolean,
    val createdAt: String,
)

data class WorkerResellerCreated(val reseller: WorkerReseller, val token: String)

data class WorkerAuditLog(
    val id: String,
    val deviceId: String,
    val resellerId: String,
    val resellerName: String,
    val action: String,
    val duration: String,
    val expiresAt: String,
    val createdAt: String,
)

data class WorkerVipChange(
    val action: String,
    val deviceId: String,
    val expiresAt: String,
    val durationDays: Int,
)

class WorkerAdminApi {
    suspend fun listDevices(baseUrl: String, adminSecret: String): List<WorkerDevice> = withContext(Dispatchers.IO) {
        val json = JSONArray(request(baseUrl, "/api/admin/devices?limit=500", adminSecret))
        (0 until json.length()).map { index ->
            val row = json.getJSONObject(index)
            val expires = row.optString("expires_at")
            WorkerDevice(
                deviceId = row.optString("device_id"),
                planName = row.optString("plan_name", "VIP"),
                expiresAt = expires,
                active = isFuture(expires),
            )
        }
    }

    suspend fun lookupDevice(baseUrl: String, adminSecret: String, deviceId: String): WorkerVipStatus = withContext(Dispatchers.IO) {
        val json = JSONObject(request(baseUrl, "/api/vip/status?device_id=${Uri.encode(deviceId)}", adminSecret))
        WorkerVipStatus(
            deviceId = json.optString("device_id", deviceId),
            status = json.optString("status", if (json.optBoolean("active")) "active" else "expired"),
            active = json.optBoolean("active"),
            expiresAt = json.optString("expires_at").takeUnless { it == "null" }.orEmpty(),
            remainingDays = json.optInt("remaining_days"),
            remainingSeconds = json.optLong("remaining_seconds"),
        )
    }

    suspend fun listResellers(baseUrl: String, adminSecret: String): List<WorkerReseller> = withContext(Dispatchers.IO) {
        val json = JSONObject(request(baseUrl, "/api/admin/resellers", adminSecret))
        val resellers = json.optJSONArray("resellers") ?: JSONArray()
        (0 until resellers.length()).map { index -> resellerFromJson(resellers.getJSONObject(index)) }
    }

    suspend fun createReseller(baseUrl: String, adminSecret: String, name: String): WorkerResellerCreated = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("name", name)
        val json = JSONObject(request(baseUrl, "/api/admin/resellers", adminSecret, "POST", payload))
        val reseller = json.optJSONObject("reseller") ?: throw IOException("Worker API did not return the created reseller")
        WorkerResellerCreated(resellerFromJson(reseller), json.optString("token"))
    }

    suspend fun listAuditLogs(baseUrl: String, adminSecret: String): List<WorkerAuditLog> = withContext(Dispatchers.IO) {
        val json = JSONObject(request(baseUrl, "/api/admin/reseller-logs?limit=500", adminSecret))
        val logs = json.optJSONArray("logs") ?: JSONArray()
        (0 until logs.length()).map { index ->
            val row = logs.getJSONObject(index)
            val duration = when {
                row.has("durationValue") && !row.isNull("durationValue") -> "${row.optDouble("durationValue").let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }} ${row.optString("durationUnit")}".trim()
                row.optInt("durationHours") > 0 -> "${row.optInt("durationHours")} hours"
                else -> "—"
            }
            WorkerAuditLog(
                id = row.optString("id"),
                deviceId = row.optString("deviceId"),
                resellerId = row.optString("resellerId"),
                resellerName = row.optString("resellerName", ""),
                action = row.optString("action", "grant"),
                duration = duration,
                expiresAt = row.optString("newExpiresAt"),
                createdAt = row.optString("createdAt"),
            )
        }
    }

    suspend fun changeVip(
        baseUrl: String,
        adminSecret: String,
        action: String,
        deviceId: String,
        durationValue: String,
        durationUnit: String,
        expiresAt: String,
    ): WorkerVipChange = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("device_id", deviceId)
        if (action != "revoke") {
            if (expiresAt.isNotBlank()) {
                payload.put("expires_at", expiresAt.trim())
            } else {
                val amount = durationValue.trim().toIntOrNull()
                    ?: throw IOException("Enter a whole-number duration")
                if (amount < 1) throw IOException("Duration must be at least 1")
                payload.put("duration_${durationUnit.lowercase(Locale.US)}", amount)
            }
        }
        val json = JSONObject(request(baseUrl, "/api/admin/vip/$action", adminSecret, "POST", payload))
        if (!json.optBoolean("ok")) throw IOException("Worker API did not confirm the VIP $action")
        WorkerVipChange(
            action = json.optString("action", action),
            deviceId = json.optString("device_id", deviceId),
            expiresAt = json.optString("expires_at"),
            durationDays = json.optInt("duration_days"),
        )
    }

    suspend fun testConnection(baseUrl: String, adminSecret: String) = withContext(Dispatchers.IO) {
        listDevices(baseUrl, adminSecret)
        Unit
    }

    private fun resellerFromJson(row: JSONObject) = WorkerReseller(
        id = row.optLong("id"),
        name = row.optString("name"),
        isActive = row.optBoolean("isActive"),
        createdAt = row.optString("createdAt"),
    )

    private fun request(
        baseUrl: String,
        path: String,
        adminSecret: String,
        method: String = "GET",
        payload: JSONObject? = null,
    ): String {
        if (adminSecret.isBlank()) throw IOException("Enter the Admin Secret in Settings")
        val base = baseUrl.trim().trimEnd('/')
        if (!base.startsWith("https://", ignoreCase = true)) throw IOException("VIP API base URL must use HTTPS")
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Admin-Secret", adminSecret.trim())
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (payload != null) connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(body).optString("error") }.getOrNull().orEmpty()
                throw IOException(if (message.isNotBlank()) "Worker API HTTP $code: $message" else "Worker API HTTP $code")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun isFuture(value: String): Boolean {
        if (value.isBlank() || value == "null") return false
        val formats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        return formats.any { format ->
            runCatching {
                SimpleDateFormat(format, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(value)?.after(Date()) == true
            }.getOrDefault(false)
        }
    }
}
