package com.a4vpn.admin.data

import android.util.Log
import com.a4vpn.admin.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

data class VipAdminResult(val status: String, val active: Boolean, val expiresAt: String?)
data class AdminDevice(val deviceId: String, val planName: String, val expiresAt: String, val activatedBy: String, val createdAt: String)
data class AdminDeviceSummary(val vipDevices: Int)
data class AdminDevicesResult(val summary: AdminDeviceSummary, val devices: List<AdminDevice>)
data class AdminReseller(val id: Int, val name: String, val isActive: Boolean, val createdAt: String)
data class AdminResellerResult(val reseller: AdminReseller, val token: String? = null)
data class AdminAuditLog(val id: Int, val resellerId: Int, val resellerName: String, val deviceId: String, val action: String, val durationHours: Int?, val newExpiresAt: String?, val createdAt: String)

class VipAdminRepository {
    suspend fun devices(baseUrl: String, key: String): AdminDevicesResult = withContext(Dispatchers.IO) {
        val response = get(baseUrl, "/api/admin/devices?limit=500", key)
        val array = JSONArray(response)
        val devices = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(AdminDevice(
                    deviceId = item.cleanText("device_id"),
                    planName = item.cleanText("plan_name").ifBlank { "VIP" },
                    expiresAt = item.cleanText("expires_at"),
                    activatedBy = item.cleanText("activated_by"),
                    createdAt = item.cleanText("created_at"),
                ))
            }
        }
        AdminDevicesResult(AdminDeviceSummary(devices.size), devices)
    }

    suspend fun lookup(baseUrl: String, key: String, deviceId: String): VipAdminResult = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(deviceId.trim(), "UTF-8")
        val json = JSONObject(get(baseUrl, "/api/vip/status?device_id=$encodedId", null))
        val active = json.optBoolean("active", false)
        val status = json.cleanText("status").ifBlank { if (active) "active" else "inactive" }
        VipAdminResult(status, active, json.cleanText("expires_at").ifBlank { null })
    }

    suspend fun grant(baseUrl: String, key: String, deviceId: String, months: Int, days: Int, hours: Int): VipAdminResult =
        throw IOException("This Worker has no Admin grant route. VIP activation is exposed through /api/vip/activate and requires a reseller key.")

    suspend fun revoke(baseUrl: String, key: String, deviceId: String): VipAdminResult =
        throw IOException("This Worker does not expose a VIP revoke route.")

    suspend fun resellers(baseUrl: String, key: String): List<AdminReseller> = unsupported()
    suspend fun createReseller(baseUrl: String, key: String, name: String): AdminResellerResult = unsupported()
    suspend fun setResellerActive(baseUrl: String, key: String, resellerId: Int, isActive: Boolean): AdminReseller = unsupported()
    suspend fun rotateReseller(baseUrl: String, key: String, resellerId: Int): AdminResellerResult = unsupported()

    suspend fun auditLogs(baseUrl: String, key: String, resellerId: Int?, deviceId: String, action: String): List<AdminAuditLog> = withContext(Dispatchers.IO) {
        val params = mutableListOf("limit=500")
        if (resellerId != null) params += "reseller_id=$resellerId"
        if (deviceId.isNotBlank()) params += "device_id=${URLEncoder.encode(deviceId.trim(), "UTF-8")}"
        val array = JSONArray(get(baseUrl, "/api/admin/activation-logs?${params.joinToString("&")}", key))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val reseller = item.optString("reseller_id").toIntOrNull() ?: 0
                add(AdminAuditLog(
                    id = item.optInt("id"),
                    resellerId = reseller,
                    resellerName = if (reseller == 0) "" else "Reseller $reseller",
                    deviceId = item.cleanText("device_id"),
                    action = "activation",
                    durationHours = null,
                    newExpiresAt = item.cleanText("expires_at").ifBlank { null },
                    createdAt = item.cleanText("created_at"),
                ))
            }
        }
    }

    private fun unsupported(): Nothing = throw IOException("This Worker does not implement reseller administration routes.")

    private fun get(baseUrl: String, route: String, adminSecret: String?): String {
        val requestUrl = workerUrl(baseUrl, route)
        val secret = adminSecret?.trim()
        if (adminSecret != null && secret.isNullOrEmpty()) throw IOException("Enter the Admin API key in Settings")
        val connection = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            if (secret != null) setRequestProperty("X-Admin-Secret", secret)
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw apiError(code, requestUrl)
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun workerUrl(baseUrl: String, route: String): String {
        val parsed = try { URI(baseUrl.trim()) } catch (_: Exception) {
            throw IOException("VIP API base URL is invalid")
        }
        val path = parsed.rawPath.orEmpty().trimEnd('/')
        if (!parsed.scheme.equals("https", true) || parsed.host.isNullOrBlank() || parsed.userInfo != null || parsed.query != null || parsed.fragment != null || path.isNotEmpty()) {
            throw IOException("VIP API base URL must be an HTTPS origin without a path, credentials, or query parameters")
        }
        return "https://${parsed.rawAuthority}${route}"
    }

    private fun apiError(code: Int, requestUrl: String): IOException {
        val message = when (code) {
            401 -> "Admin API secret rejected (HTTP 401). Check VIP API settings."
            503 -> "VIP Worker Admin authentication is not configured (HTTP 503)."
            else -> "VIP API request failed (HTTP $code)"
        }
        if (BuildConfig.DEBUG) {
            // The URL is logged only in debug builds. Authentication headers are never logged.
            Log.w("A4VipAdminApi", "HTTP $code $requestUrl")
        }
        val debugLocation = if (BuildConfig.DEBUG) "\nRequest URL: $requestUrl" else ""
        return IOException("$message$debugLocation")
    }

    private fun JSONObject.cleanText(name: String): String = opt(name)?.toString()?.trim()?.takeUnless {
        it.isEmpty() || it.equals("null", true) || it.equals("undefined", true) || it.equals("unknown", true)
    }.orEmpty()
}
