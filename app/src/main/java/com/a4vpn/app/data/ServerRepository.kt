package com.a4vpn.app.data

import android.content.Context
import android.util.Base64
import com.a4vpn.app.Constants
import com.a4vpn.app.model.Server
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ServerRepository(context: Context) {
    private val prefs = context.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    enum class Source { REMOTE, CACHE, FALLBACK }
    data class Catalog(val servers: List<Server>, val source: Source, val fetchedAt: Long, val warning: String? = null)

    suspend fun load(refresh: Boolean): Catalog = withContext(Dispatchers.IO) {
        val cached = prefs.getString(Constants.SERVER_CACHE, null)
        val cachedAt = prefs.getLong(Constants.SERVER_CACHE_FETCHED_AT, 0L)
        if (refresh) {
            val remote = runCatching { fetchRemote() }
            if (remote.isSuccess) {
                val raw = remote.getOrThrow()
                val servers = parseServers(raw)
                val now = System.currentTimeMillis()
                prefs.edit().putString(Constants.SERVER_CACHE, raw).putLong(Constants.SERVER_CACHE_FETCHED_AT, now).apply()
                return@withContext Catalog(servers, Source.REMOTE, now)
            }
            val message = remote.exceptionOrNull()?.message ?: "ကွန်ရက်အမှား"
            val cachedCatalog = cached?.let { runCatching { parseServers(it) }.getOrNull() }
            if (cachedCatalog != null) return@withContext Catalog(cachedCatalog, Source.CACHE, cachedAt, "အသစ်ယူ၍ မရပါ။ သိမ်းထားသောစာရင်းကို အသုံးပြုနေပါသည်။ ($message)")
            return@withContext Catalog(parseServers(FALLBACK), Source.FALLBACK, 0L, "အသစ်ယူ၍ မရပါ။ မူလစာရင်းကို အသုံးပြုနေပါသည်။ ($message)")
        }
        val cachedCatalog = cached?.let { runCatching { parseServers(it) }.getOrNull() }
        if (cachedCatalog != null) return@withContext Catalog(cachedCatalog, Source.CACHE, cachedAt)
        Catalog(parseServers(FALLBACK), Source.FALLBACK, 0L, "အွန်လိုင်းစာရင်းကို ရယူရန် အသစ်ယူရန် ခလုတ်ကို နှိပ်ပါ။")
    }

    private fun fetchRemote(): String {
        val token = prefs.getString(Constants.GITHUB_API_TOKEN_PREF, "").orEmpty().ifBlank { Constants.GITHUB_API_TOKEN }
        val apiError = try {
            return fetchContentsApi(token)
        } catch (error: Exception) {
            error
        }
        val rawError = try {
            return fetchRaw()
        } catch (error: Exception) {
            error
        }
        val tokenHint = if (token.isBlank() && apiError.message?.contains("HTTP 404") == true) {
            " Repository သည် private ဖြစ်ပါက ဆက်တင်များတွင် GitHub token ထည့်ပါ။"
        } else ""
        throw IOException("GitHub Contents API နှင့် raw URL နှစ်ခုလုံး မအောင်မြင်ပါ: API=${apiError.message}; raw=${rawError.message}.$tokenHint")
    }

    private fun fetchContentsApi(token: String): String {
        val path = Constants.GITHUB_FILE_PATH.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        val url = "https://api.github.com/repos/${Constants.GITHUB_OWNER}/${Constants.GITHUB_REPO}/contents/$path?ref=${URLEncoder.encode(Constants.GITHUB_BRANCH, "UTF-8")}&a4_refresh=${System.currentTimeMillis()}"
        val body = request(url, token)
        val encoded = body.optString("content").replace("\n", "").replace("\\n", "")
        require(encoded.isNotBlank()) { "GitHub Contents API response တွင် content မရှိပါ" }
        return Base64.decode(encoded, Base64.DEFAULT).toString(Charsets.UTF_8)
    }

    private fun fetchRaw(): String {
        require(Constants.SERVER_JSON_URL.startsWith("https://")) { "ဆာဗာ URL သည် HTTPS ဖြစ်ရပါမည်" }
        val separator = if (Constants.SERVER_JSON_URL.contains('?')) '&' else '?'
        val refreshUrl = "${Constants.SERVER_JSON_URL}${separator}a4_refresh=${System.currentTimeMillis()}"
        return requestRaw(refreshUrl, null).toString(Charsets.UTF_8)
    }

    private fun request(url: String, token: String): JSONObject {
        val bytes = requestRaw(url, token)
        return JSONObject(bytes.toString(Charsets.UTF_8))
    }

    private fun requestRaw(url: String, token: String?): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = Constants.SERVER_CONNECT_TIMEOUT_MS
            connection.readTimeout = Constants.SERVER_READ_TIMEOUT_MS
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            if (!token.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer ${token.trim()}")
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) {
                val errorText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val githubMessage = runCatching { JSONObject(errorText).optString("message") }.getOrNull().orEmpty()
                val detail = githubMessage.takeIf { it.isNotBlank() } ?: errorText.trim().take(160)
                throw IOException("HTTP $code${detail.takeIf { it.isNotBlank() }?.let { ": $it"} ?: ""}")
            }
            val declaredLength = connection.contentLengthLong
            require(declaredLength <= Constants.SERVER_MAX_BYTES || declaredLength < 0) { "ဆာဗာစာရင်း အရွယ်အစားကြီးလွန်းပါသည်" }
            BufferedInputStream(connection.inputStream).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= Constants.SERVER_MAX_BYTES) { "ဆာဗာစာရင်း အရွယ်အစားကြီးလွန်းပါသည်" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } finally { connection.disconnect() }
    }

    private fun parseServers(raw: String): List<Server> {
        val root = raw.trim()
        val array = if (root.startsWith("[")) JSONArray(root) else {
            val objectRoot = JSONObject(root)
            when {
                objectRoot.opt("servers") is JSONArray -> objectRoot.getJSONArray("servers")
                objectRoot.opt("Servers") is JSONArray -> objectRoot.getJSONArray("Servers")
                else -> throw IllegalArgumentException("Config တွင် servers array မတွေ့ပါ")
            }
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val legacyUri = item.optString("ServerCloudFront").takeIf { it.startsWith("vless://") }
                val server = if (legacyUri != null && !item.has("outbound") && !item.has("server") && !item.has("uuid")) {
                    Server.fromLegacyUri(item, legacyUri, index)
                } else runCatching { Server.fromJson(item, index) }.getOrNull()
                if (server != null) add(server)
            }
        }
    }

    companion object {
        const val FALLBACK = """{"servers":[{"id":"demo-vless","name":"A4 စမ်းသပ် VLESS","category":"ဆာဗာအားလုံး","plan":"အခမဲ့","protocol":"VLESS","outbound":{"type":"vless","server":"example.com","server_port":443,"uuid":"00000000-0000-0000-0000-000000000000","tls":{"enabled":true,"server_name":"example.com"}}}]}"""
    }
}
