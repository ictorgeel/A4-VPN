package com.a4vpn.admin.data

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.a4vpn.admin.model.RepoSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val DEFAULT_VIP_API_BASE_URL = "https://api.thant786178.workers.dev"
private const val LEGACY_VIP_API_BASE_URL = "https://a4vipapi-377pa6j6.manus.space"

class ConflictException : IOException("GitHub file changed remotely (409 conflict)")
data class RemoteConfig(val text: String, val sha: String)

class CredentialStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "a4_admin_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    fun readSettings() = RepoSettings(
        prefs.getString("owner", "ictorgeel") ?: "ictorgeel",
        prefs.getString("repo", "A4-VPN") ?: "A4-VPN",
        prefs.getString("branch", "main") ?: "main",
        prefs.getString("path", "a4_config.json") ?: "a4_config.json"
    )
    fun readToken() = prefs.getString("token", "") ?: ""
    fun readVipApiBaseUrl(): String {
        val saved = prefs.getString("vip_api_base_url", null)?.trim()?.trimEnd('/')
        return if (saved.isNullOrBlank() || saved.equals(LEGACY_VIP_API_BASE_URL, ignoreCase = true)) {
            DEFAULT_VIP_API_BASE_URL
        } else {
            saved
        }
    }
    fun readVipAdminKey() = prefs.getString("vip_admin_key", "")?.trim().orEmpty()
    fun readLocale() = prefs.getString("admin_locale", "en")?.takeIf { it == "my" } ?: "en"
    fun saveLocale(locale: String) { prefs.edit().putString("admin_locale", if (locale == "my") "my" else "en").apply() }
    fun save(settings: RepoSettings, token: String) { prefs.edit().putString("owner", settings.owner).putString("repo", settings.repo).putString("branch", settings.branch).putString("path", settings.path).putString("token", token).apply() }
    fun saveVipApi(baseUrl: String, key: String) { prefs.edit().putString("vip_api_base_url", baseUrl.trim().trimEnd('/')).putString("vip_admin_key", key.trim()).apply() }
}

class GitHubRepository {
    suspend fun testConnection(settings: RepoSettings, token: String): RemoteConfig = withContext(Dispatchers.IO) {
        val remote = fetch(settings, token)
        val repo = request("GET", "https://api.github.com/repos/${settings.owner.trim()}/${settings.repo.trim()}", token, null).body
        val permissions = repo.optJSONObject("permissions")
        if (permissions != null && !permissions.optBoolean("push", false)) {
            throw IOException("Token can read this repository but does not have push/write permission")
        }
        remote
    }

    suspend fun fetch(settings: RepoSettings, token: String): RemoteConfig = withContext(Dispatchers.IO) {
        val url = contentsUrl(settings)
        val response = request("GET", url, token, null)
        val body = response.body
        val encoded = body.optString("content").replace("\\n", "").replace("\n", "")
        if (encoded.isBlank()) throw IOException("GitHub response did not contain file content")
        val decoded = try { Base64.decode(encoded, Base64.DEFAULT).toString(Charsets.UTF_8) } catch (e: Exception) { throw IOException("Could not decode GitHub file content") }
        RemoteConfig(decoded, body.optString("sha").ifBlank { throw IOException("GitHub response did not contain a file SHA") })
    }

    suspend fun push(settings: RepoSettings, token: String, sha: String, text: String): RemoteConfig = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("message", "Update servers via A4 Admin").put("content", Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)).put("sha", sha).put("branch", settings.branch)
        val response = request("PUT", contentsUrl(settings), token, payload.toString())
        val content = response.body.optJSONObject("content") ?: throw IOException("GitHub did not return updated file metadata")
        RemoteConfig(text, content.optString("sha", sha))
    }

    private fun contentsUrl(s: RepoSettings) = "https://api.github.com/repos/${s.owner.trim()}/${s.repo.trim()}/contents/${s.path.trim().split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8") }}?ref=${java.net.URLEncoder.encode(s.branch.trim(), "UTF-8")}"
    private data class Response(val code: Int, val body: JSONObject)
    private fun request(method: String, urlString: String, token: String, payload: String?): Response {
        if (token.isBlank()) throw IOException("GitHub token is required")
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("Authorization", "Bearer ${token.trim()}")
            if (payload != null) { doOutput = true; setRequestProperty("Content-Type", "application/json; charset=utf-8") }
        }
        try {
            if (payload != null) connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val body = try { JSONObject(text) } catch (_: Exception) { JSONObject().put("message", text.ifBlank { "HTTP $code" }) }
            if (code == 409) throw ConflictException()
            if (code !in 200..299) throw IOException("GitHub HTTP $code: ${body.optString("message", "request failed")}")
            return Response(code, body)
        } finally { connection.disconnect() }
    }
}
