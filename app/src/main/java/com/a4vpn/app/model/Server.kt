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
        get() = outbound.optString("type").isNotBlank() && outbound.optString("server").isNotBlank()

    companion object {
        fun fromJson(source: JSONObject, index: Int = 0): Server {
            val outbound = normalizeOutbound(source)
            val protocol = source.optString("protocol", outbound.optString("type", "VLESS")).ifBlank { "VLESS" }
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
                protocol = protocol.uppercase(),
                outbound = outbound,
                enabled = !source.has("enabled") || source.optBoolean("enabled", true),
            )
        }

        private fun normalizeOutbound(source: JSONObject): JSONObject {
            val wrapped = source.optJSONObject("outbound")
            val original = if (wrapped != null) wrapped else source
            // Copy only outbound keys understood by sing-box. Catalog metadata such as
            // enabled/name/category must never be serialized into outbounds[0].
            val outbound = JSONObject()
            listOf("type", "tag", "server", "server_port", "uuid", "flow", "packet_encoding", "tls", "transport", "multiplex")
                .forEach { key -> if (original.has(key)) outbound.put(key, original.opt(key)) }
            if (!outbound.has("type")) {
                val protocol = source.optString("protocol", "vless").lowercase()
                outbound.put("type", if (protocol == "vless") "vless" else protocol)
            }
            if (!outbound.has("tag")) outbound.put("tag", source.optString("tag").ifBlank { source.optString("name") }.ifBlank { "proxy" })
            if (!outbound.has("server")) {
                outbound.put("server", source.optString("server").ifBlank { source.optString("ServerIP") })
            }
            if (!outbound.has("server_port")) {
                val port = source.optString("server_port").ifBlank { source.optString("port") }.toIntOrNull()
                if (port != null) outbound.put("server_port", port)
            }
            if (!outbound.has("uuid") && source.has("uuid")) outbound.put("uuid", source.optString("uuid"))
            if (!outbound.has("flow") && source.has("flow")) outbound.put("flow", source.optString("flow"))
            normalizeTls(outbound, source)
            normalizeTransport(outbound, source)
            outbound.remove("enabled")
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
            // tls.fingerprint is not a sing-box 1.14.7 TLS field. The fingerprint
            // belongs under tls.utls.fingerprint instead.
            tls.put("enabled", true)
            val sni = originalTls?.optString("server_name").orEmpty()
                .ifBlank { source.optString("server_name") }
                .ifBlank { source.optString("sni") }
            if (sni.isNotBlank()) tls.put("server_name", sni)
            val originalUtls = originalTls?.optJSONObject("utls")
            val fingerprint = originalUtls?.optString("fingerprint").orEmpty()
                .ifBlank { originalTls?.optString("fingerprint").orEmpty() }
                .ifBlank { source.optString("fingerprint") }
            if (fingerprint.isNotBlank()) {
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fingerprint))
            }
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
            val host = rawHeaders?.opt("Host")?.let { value ->
                when (value) {
                    is JSONArray -> value.optString(0)
                    else -> value.toString()
                }
            }.orEmpty().ifBlank { source.optString("host") }.ifBlank { source.optString("server_name") }
            if (host.isNotBlank()) cleanTransport.put("headers", JSONObject().put("Host", host))
            outbound.put("transport", cleanTransport)
        }

        /** Converts a legacy vless:// entry when the catalog contains one. */
        fun fromLegacyUri(source: JSONObject, uriText: String, index: Int): Server? = runCatching {
            val uri = Uri.parse(uriText)
            val outbound = JSONObject()
                .put("type", "vless")
                .put("tag", source.optString("Name", "VLESS ${index + 1}"))
                .put("server", uri.host ?: return null)
                .put("server_port", uri.port.takeIf { it > 0 } ?: 443)
                .put("uuid", uri.userInfo ?: return null)
            val query = uri.queryParameterNames.associateWith { uri.getQueryParameter(it).orEmpty() }
            val security = query["security"].orEmpty()
            val tls = security.isNotBlank() && security != "none"
            if (tls) outbound.put("tls", JSONObject().put("enabled", true).put("server_name", query["sni"].orEmpty().ifBlank { query["host"].orEmpty() }))
            if (uri.path.orEmpty().isNotBlank() || query["type"] == "ws") {
                val transport = JSONObject().put("type", query["type"].orEmpty().ifBlank { "ws" }).put("path", uri.path.orEmpty())
                query["host"]?.takeIf { it.isNotBlank() }?.let { transport.put("headers", JSONObject().put("Host", JSONArray().put(it))) }
                outbound.put("transport", transport)
            }
            Server(source.optString("id").ifBlank { "server-$index" }, source.optString("Name", "VLESS ${index + 1}"), source.optString("Category", "ဆာဗာအားလုံး"), "အခမဲ့", "VLESS", outbound)
        }.getOrNull()
    }
}
