package com.a4vpn.app.data

import android.content.Context
import com.a4vpn.app.Constants
import com.a4vpn.app.model.Server
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class ServerRepository(context: Context) {
    private val prefs = context.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    enum class Source { REMOTE, CACHE, FALLBACK }

    data class Catalog(
        val servers: List<Server>,
        val source: Source,
        val fetchedAt: Long,
        val warning: String? = null,
    )

    suspend fun load(refresh: Boolean): Catalog = withContext(Dispatchers.IO) {
        val cached = prefs.getString(Constants.SERVER_CACHE, null)
        val cachedAt = prefs.getLong(Constants.SERVER_CACHE_FETCHED_AT, 0L)

        if (refresh) {
            val remote = runCatching { fetchRemote() }
            if (remote.isSuccess) {
                val raw = remote.getOrThrow()
                val servers = parseServers(raw)
                require(servers.isNotEmpty()) { "ဆာဗာစာရင်းအလွတ်ဖြစ်နေပါသည်" }
                val now = System.currentTimeMillis()
                prefs.edit()
                    .putString(Constants.SERVER_CACHE, raw)
                    .putLong(Constants.SERVER_CACHE_FETCHED_AT, now)
                    .apply()
                return@withContext Catalog(servers, Source.REMOTE, now)
            }

            val message = remote.exceptionOrNull()?.message ?: "ကွန်ရက်အမှား"
            if (cached != null) {
                return@withContext Catalog(
                    parseServers(cached),
                    Source.CACHE,
                    cachedAt,
                    "အသစ်ယူ၍ မရပါ။ သိမ်းထားသောစာရင်းကို အသုံးပြုနေပါသည်။ ($message)",
                )
            }
            return@withContext Catalog(parseServers(FALLBACK), Source.FALLBACK, 0L, "အသစ်ယူ၍ မရပါ။ မူလစာရင်းကို အသုံးပြုနေပါသည်။")
        }

        if (cached != null) {
            return@withContext Catalog(parseServers(cached), Source.CACHE, cachedAt)
        }
        Catalog(parseServers(FALLBACK), Source.FALLBACK, 0L)
    }

    private fun fetchRemote(): String {
        require(Constants.SERVER_JSON_URL.startsWith("https://")) { "ဆာဗာ URL သည် HTTPS ဖြစ်ရပါမည်" }
        val connection = URL(Constants.SERVER_JSON_URL).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = Constants.SERVER_CONNECT_TIMEOUT_MS
            connection.readTimeout = Constants.SERVER_READ_TIMEOUT_MS
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.connect()
            require(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }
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
                output.toByteArray().toString(Charsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseServers(raw: String): List<Server> {
        val trimmed = raw.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONObject(trimmed).getJSONArray("servers")
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val server = Server.fromJson(item)
                require(server.outbound.optString("type").isNotBlank()) { "ဆာဗာ ${server.name} တွင် outbound type မရှိပါ" }
                add(server)
            }
        }
    }

    companion object {
        const val FALLBACK = """[{"id":"demo-vless","name":"A4 စမ်းသပ် VLESS","category":"ဆာဗာအားလုံး","plan":"အခမဲ့","protocol":"VLESS","outbound":{"type":"vless","server":"example.com","server_port":443,"uuid":"00000000-0000-0000-0000-000000000000","tls":{"enabled":true,"server_name":"example.com"}}},{"id":"demo-trojan","name":"A4 စမ်းသပ် Trojan","category":"ဆာဗာအားလုံး","plan":"အခမဲ့","protocol":"Trojan","outbound":{"type":"trojan","server":"example.com","server_port":443,"password":"change-me","tls":{"enabled":true,"server_name":"example.com"}}}]"""
    }
}
