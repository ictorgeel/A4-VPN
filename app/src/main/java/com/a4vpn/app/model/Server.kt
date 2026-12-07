package com.a4vpn.app.model

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** A displayable catalog item plus the normalized sing-box outbound used to connect. */
data class Server(
    val id: String,
    val name: String,
    val category: String,
    val plan: String,
    val protocol: String,
    val outbound: JSONObject,
    val enabled: Boolean = true,
) {
    val connectable: Boolean
        get() {
            if (outbound.optString("type").isBlank() || outbound.optString("server").isBlank()) return false
            if (outbound.optInt("server_port", 0) !in 1..65535) return false
            return when (outbound.optString("type")) {
                "vless", "vmess" -> outbound.optString("uuid").isNotBlank()
                "shadowsocks" -> outbound.optString("method").isNotBlank() && outbound.optString("password").isNotBlank()
                "hysteria2" -> outbound.optString("password").isNotBlank()
                "ssh" -> outbound.optString("user").ifBlank { outbound.optString("username") }.isNotBlank()
                "dnstt" -> outbound.optString("nameserver").isNotBlank() || outbound.optString("tunnel_host").isNotBlank()
                else -> true
            }
        }

    companion object {
        private fun protocolLabel(value: String): String = when (value.lowercase()) {
            "vmess", "v2ray" -> "VMESS"
            "xray" -> "XRAY"
            "hysteria", "hysteria2" -> "HYSTERIA"
            "shadowsocks", "ss" -> "SHADOWSOCKS"
            "ssh" -> "SSH"
            "dnstt" -> "DNSTT"
            else -> "VLESS"
        }

        private fun singBoxType(value: String): String = when (value.lowercase()) {
            "vmess", "v2ray" -> "vmess"
            "xray", "vless" -> "vless"
            "hysteria", "hysteria2" -> "hysteria2"
            "shadowsocks", "ss" -> "shadowsocks"
            "ssh" -> "ssh"
            "dnstt" -> "dnstt"
            else -> value.lowercase().ifBlank { "vless" }
        }

        fun fromJson(source: JSONObject, index: Int = 0): Server {
            val outbound = normalizeOutbound(source)
            val protocolValue = source.optString("protocol").ifBlank { source.optString("type", outbound.optString("type", "vless")) }
            val protocol = protocolLabel(protocolValue)
            val displayName = source.optString("name")
                .ifBlank { source.optString("tag") }
                .ifBlank { source.optString("Name") }
                .ifBlank { outbound.optString("tag") }
                .ifBlank { outbound.optString("server", "ဆာဗာ ${index + 1}") }
            return Server(
                id = source.optString("id").ifBlank { "server-$index-${displayName.hashCode()}" },
                name = displayName,
                category = source.optString("category", "ဆာဗာအားလုံး"),
                plan = source.optString("plan", "အခမဲ့"),
                protocol = protocol,
                outbound = outbound,
                enabled = !source.has("enabled") || source.optBoolean("enabled", true),
            )
        }

        private fun normalizeOutbound(source: JSONObject): JSONObject {
            val wrapped = source.optJSONObject("outbound")
            val original = wrapped ?: source
            val protocol = source.optString("protocol").ifBlank { original.optString("type", "vless") }
            val outbound = JSONObject()
            val keys = listOf(
                "type", "tag", "server", "server_port", "uuid", "flow", "packet_encoding",
                "tls", "transport", "multiplex", "alter_id", "security", "method", "cipher",
                "password", "plugin", "plugin_opts", "user", "username", "private_key",
                "private_key_passphrase", "obfs", "obfs_password", "nameserver", "public_key",
                "tunnel_host", "tunnel_port",
            )
            keys.forEach { key -> if (original.has(key)) outbound.put(key, original.opt(key)) }
            outbound.put("type", singBoxType(protocol))
            if (!outbound.has("tag")) outbound.put("tag", source.optString("tag").ifBlank { source.optString("name") }.ifBlank { "proxy" })
            if (!outbound.has("server")) {
                outbound.put("server", original.optString("server").ifBlank { source.optString("server").ifBlank { source.optString("host").ifBlank { source.optString("ServerIP") } } })
            }
            if (!outbound.has("server_port")) {
                val port = original.optString("server_port").ifBlank { original.optString("port") }.ifBlank { source.optString("server_port").ifBlank { source.optString("port") } }.toIntOrNull()
                if (port != null) outbound.put("server_port", port)
            }
            listOf("uuid", "flow", "alter_id", "security", "method", "cipher", "password", "plugin", "plugin_opts", "plugin_options", "user", "username", "private_key", "private_key_passphrase", "obfs_password", "nameserver", "public_key", "tunnel_host", "tunnel_port").forEach { key ->
                if (!outbound.has(key) && source.has(key)) outbound.put(key, source.opt(key))
            }
            if (!outbound.has("method") && outbound.has("cipher")) outbound.put("method", outbound.opt("cipher"))
            if (!outbound.has("plugin_opts") && outbound.has("plugin_options")) outbound.put("plugin_opts", outbound.opt("plugin_options"))
            outbound.remove("plugin_options")
            normalizeTls(outbound, source)
            normalizeTransport(outbound, source)
            if (outbound.optString("type") == "vless") outbound.remove("security")
            outbound.remove("enabled")
            outbound.remove("protocol")
            return outbound
        }

        private fun normalizeTls(outbound: JSONObject, source: JSONObject) {
            val value = outbound.opt("tls")
            val tls = when (value) {
                is JSONObject -> JSONObject()
                is Boolean -> if (value) JSONObject() else null
                else -> if (source.has("server_name") || source.has("sni") || source.has("fingerprint")) JSONObject() else null
            }
            if (tls == null) {
                if (value is Boolean && !value) outbound.put("tls", false)
                return
            }
            val originalTls = value as? JSONObject
            tls.put("enabled", true)
            val sni = originalTls?.optString("server_name").orEmpty().ifBlank { source.optString("server_name") }.ifBlank { source.optString("sni") }
            if (sni.isNotBlank()) tls.put("server_name", sni)
            val originalUtls = originalTls?.optJSONObject("utls")
            val fingerprint = originalUtls?.optString("fingerprint").orEmpty().ifBlank { originalTls?.optString("fingerprint").orEmpty() }.ifBlank { source.optString("fingerprint") }
            if (fingerprint.isNotBlank()) tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
            outbound.put("tls", tls)
        }

        private fun normalizeTransport(outbound: JSONObject, source: JSONObject) {
            val existing = outbound.optJSONObject("transport")
            val network = source.optString("network").ifBlank { source.optString("network_type") }
            val transport = existing ?: if (network.isNotBlank() || source.has("path") || source.has("headers")) JSONObject() else null
            if (transport == null) return
            val cleanTransport = JSONObject()
            cleanTransport.put("type", transport.optString("type").ifBlank { network.ifBlank { "ws" } })
            val path = transport.optString("path").ifBlank { source.optString("path") }
            if (path.isNotBlank()) cleanTransport.put("path", path)
            val rawHeaders = transport.optJSONObject("headers") ?: source.optJSONObject("headers")
            val host = rawHeaders?.opt("Host")?.let { value -> if (value is JSONArray) value.optString(0) else value.toString() }.orEmpty().ifBlank { source.optString("host") }.ifBlank { source.optString("server_name") }
            if (host.isNotBlank()) cleanTransport.put("headers", JSONObject().put("Host", host))
            outbound.put("transport", cleanTransport)
        }

        /** Converts a legacy vless:// entry when the catalog contains one. */
        fun fromLegacyUri(source: JSONObject, uriText: String, index: Int): Server? = runCatching {
            val uri = Uri.parse(uriText)
            val outbound = JSONObject().put("type", "vless").put("tag", source.optString("Name", "VLESS ${index + 1}")).put("server", uri.host ?: return null).put("server_port", uri.port.takeIf { it > 0 } ?: 443).put("uuid", uri.userInfo ?: return null)
            val query = uri.queryParameterNames.associateWith { uri.getQueryParameter(it).orEmpty() }
            if (query["security"].orEmpty().isNotBlank() && query["security"] != "none") outbound.put("tls", JSONObject().put("enabled", true).put("server_name", query["sni"].orEmpty().ifBlank { query["host"].orEmpty() }))
            if (uri.path.orEmpty().isNotBlank() || query["type"] == "ws") {
                val transport = JSONObject().put("type", query["type"].orEmpty().ifBlank { "ws" }).put("path", uri.path.orEmpty())
                query["host"]?.takeIf { it.isNotBlank() }?.let { transport.put("headers", JSONObject().put("Host", it)) }
                outbound.put("transport", transport)
            }
            Server(source.optString("id").ifBlank { "server-$index" }, source.optString("Name", "VLESS ${index + 1}"), source.optString("Category", "ဆာဗာအားလုံး"), "အခမဲ့", "VLESS", outbound)
        }.getOrNull()
    }
}
