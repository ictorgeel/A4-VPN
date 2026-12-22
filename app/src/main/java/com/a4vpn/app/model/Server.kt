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
    val validationError: String? = null,
    val countryCode: String = "",
    val flag: String = "",
    val flagUrl: String = "",
) {
    val isVip: Boolean get() = plan.equals("VIP", ignoreCase = true) || category.equals("VIP", ignoreCase = true)
    private val uuidPattern = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    val connectable: Boolean
        get() {
            if (validationError != null) return false
            if (outbound.optString("type").isBlank() || outbound.optString("server").isBlank()) return false
            if (outbound.optInt("server_port", 0) !in 1..65535) return false
            return when (outbound.optString("type")) {
                "vless", "vmess" -> uuidPattern.matches(outbound.optString("uuid"))
                "shadowsocks" -> outbound.optString("method").isNotBlank() && outbound.optString("password").isNotBlank()
                "hysteria2" -> outbound.optString("password").isNotBlank()
                "ssh" -> outbound.optString("user").isNotBlank() && (outbound.optString("password").isNotBlank() || outbound.optString("private_key").isNotBlank() || outbound.optString("private_key_path").isNotBlank())
                "dnstt" -> false
                else -> false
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
            val transportType = (source.optJSONObject("outbound") ?: source).optJSONObject("transport")?.optString("type").orEmpty().lowercase()
            val validationError = if (transportType == "xhttp") {
                "unsupported_xhttp"
            } else null
            val protocolValue = source.optString("protocol").ifBlank { source.optString("type", outbound.optString("type", "vless")) }
            val protocol = protocolLabel(protocolValue)
            val displayName = source.optString("name")
                .ifBlank { source.optString("tag") }
                .ifBlank { source.optString("Name") }
                .ifBlank { outbound.optString("tag") }
                .ifBlank { outbound.optString("server", "Server ${index + 1}") }
            return Server(
                id = source.optString("id").ifBlank { "server-${displayName.hashCode()}-${outbound.optString("server")}:${outbound.optInt("server_port", 0)}" },
                name = displayName,
                category = source.optString("category", "Servers"),
                plan = when {
                    source.optString("accessTier").equals("VIP", true) || source.optString("plan").equals("VIP", true) -> "VIP"
                    else -> "Free"
                },
                protocol = protocol,
                outbound = outbound,
                enabled = !source.has("enabled") || source.optBoolean("enabled", true),
                validationError = validationError,
                countryCode = ServerFlags.countryCode(source.optString("country_code").ifBlank { source.optString("countryCode") }, displayName, source.optString("tag")),
                flag = source.optString("flag").takeUnless { it.equals("null", true) }.orEmpty(),
                flagUrl = source.optString("flag_url").takeUnless { it.equals("null", true) }.orEmpty(),
            )
        }

        private fun normalizeOutbound(source: JSONObject): JSONObject {
            val original = source.optJSONObject("outbound") ?: source
            val protocol = source.optString("protocol").ifBlank { original.optString("type", "vless") }
            val type = singBoxType(protocol)
            val outbound = JSONObject().put("type", type)
            putString(outbound, "tag", firstString(original, source, "tag", "name").ifBlank { "proxy" })
            putString(outbound, "server", firstString(original, source, "server", "host", "ServerIP"))
            val port = firstString(original, source, "server_port", "port").toIntOrNull()
            if (port != null) outbound.put("server_port", port)

            when (type) {
                "vless", "vmess" -> {
                    putString(outbound, "uuid", firstString(original, source, "uuid"))
                    if (type == "vless") putString(outbound, "flow", firstString(original, source, "flow"))
                    else {
                        putString(outbound, "security", firstString(original, source, "security", "cipher"))
                        putIntIfPresent(outbound, "alter_id", firstString(original, source, "alter_id", "alterId"))
                    }
                    putString(outbound, "network", firstString(original, source, "network").takeIf { it == "tcp" || it == "udp" }.orEmpty())
                    putString(outbound, "packet_encoding", firstString(original, source, "packet_encoding"))
                    copyObjectIfPresent(outbound, "multiplex", original, source)
                    normalizeTls(outbound, original, source)
                    normalizeV2RayTransport(outbound, original, source)
                }
                "hysteria2" -> {
                    putString(outbound, "password", firstString(original, source, "password"))
                    putString(outbound, "network", firstString(original, source, "network").takeIf { it == "tcp" || it == "udp" }.orEmpty())
                    copyStringArrayIfPresent(outbound, "server_ports", original, source)
                    if (outbound.has("server_ports")) outbound.remove("server_port")
                    putString(outbound, "hop_interval", firstString(original, source, "hop_interval"))
                    putString(outbound, "hop_interval_max", firstString(original, source, "hop_interval_max"))
                    putIntIfPresent(outbound, "up_mbps", firstString(original, source, "up_mbps"))
                    putIntIfPresent(outbound, "down_mbps", firstString(original, source, "down_mbps"))
                    copyObjectIfPresent(outbound, "obfs", original, source)
                    normalizeTls(outbound, original, source)
                }
                "shadowsocks" -> {
                    val method = firstString(original, source, "method", "cipher")
                    putString(outbound, "method", method)
                    putString(outbound, "password", firstString(original, source, "password"))
                    putString(outbound, "plugin", firstString(original, source, "plugin"))
                    putString(outbound, "plugin_opts", firstString(original, source, "plugin_opts", "plugin_options"))
                    putString(outbound, "network", firstString(original, source, "network").takeIf { it == "tcp" || it == "udp" }.orEmpty())
                    copyObjectIfPresent(outbound, "udp_over_tcp", original, source)
                    copyObjectIfPresent(outbound, "multiplex", original, source)
                }
                "ssh" -> {
                    putString(outbound, "user", firstString(original, source, "user", "username"))
                    putString(outbound, "password", firstString(original, source, "password"))
                    putString(outbound, "private_key", firstString(original, source, "private_key"))
                    putString(outbound, "private_key_path", firstString(original, source, "private_key_path"))
                    putString(outbound, "private_key_passphrase", firstString(original, source, "private_key_passphrase"))
                    copyObjectIfPresent(outbound, "host_key", original, source)
                    copyObjectIfPresent(outbound, "host_key_algorithms", original, source)
                }
                "dnstt" -> {
                    // DNSTT is retained for display and explicit error reporting. It is
                    // not a native sing-box 1.14.7 outbound and needs a separate client.
                    putString(outbound, "nameserver", firstString(original, source, "nameserver", "domain"))
                    putString(outbound, "public_key", firstString(original, source, "public_key", "pubkey"))
                    putString(outbound, "tunnel_host", firstString(original, source, "tunnel_host"))
                    putIntIfPresent(outbound, "tunnel_port", firstString(original, source, "tunnel_port"))
                }
            }
            outbound.remove("enabled")
            outbound.remove("protocol")
            return outbound
        }

        private fun firstString(original: JSONObject, source: JSONObject, vararg keys: String): String {
            for (key in keys) {
                val fromOriginal = original.optString(key).trim()
                if (fromOriginal.isNotBlank()) return fromOriginal
                val fromSource = source.optString(key).trim()
                if (fromSource.isNotBlank()) return fromSource
            }
            return ""
        }

        private fun putString(target: JSONObject, key: String, value: String) {
            if (value.isNotBlank()) target.put(key, value)
        }

        private fun putIntIfPresent(target: JSONObject, key: String, value: String) {
            value.toIntOrNull()?.let { target.put(key, it) }
        }

        private fun putBooleanIfPresent(target: JSONObject, key: String, vararg sources: JSONObject) {
            sources.firstOrNull { it.has(key) }?.let { target.put(key, it.optBoolean(key, false)) }
        }

        private fun copyObjectIfPresent(target: JSONObject, key: String, original: JSONObject, source: JSONObject) {
            val value = original.opt(key).takeUnless { it == JSONObject.NULL } ?: source.opt(key).takeUnless { it == JSONObject.NULL }
            if (value is JSONObject || value is JSONArray || value is Boolean) target.put(key, value)
        }

        private fun copyStringArrayIfPresent(target: JSONObject, key: String, original: JSONObject, source: JSONObject) {
            val value = original.opt(key).takeUnless { it == JSONObject.NULL } ?: source.opt(key).takeUnless { it == JSONObject.NULL }
            when (value) {
                is JSONArray -> target.put(key, value)
                is String -> {
                    val array = JSONArray()
                    value.split(',').map(String::trim).filter(String::isNotBlank).forEach(array::put)
                    if (array.length() > 0) target.put(key, array)
                }
            }
        }

        private fun normalizeTls(outbound: JSONObject, original: JSONObject, source: JSONObject) {
            val value = original.opt("tls").takeUnless { it == JSONObject.NULL } ?: source.opt("tls").takeUnless { it == JSONObject.NULL }
            val enabled = when (value) {
                is Boolean -> value
                is JSONObject -> value.optBoolean("enabled", true)
                else -> firstString(original, source, "server_name", "sni", "fingerprint", "reality_public_key", "pinSHA256", "certificate_public_key_sha256").isNotBlank()
            }
            if (!enabled) return
            val input = value as? JSONObject
            val tls = JSONObject().put("enabled", true)
            putString(tls, "server_name", firstString(input ?: JSONObject(), original, "server_name", "sni").ifBlank { firstString(source, source, "server_name", "sni") })
            putBooleanIfPresent(tls, "insecure", input ?: JSONObject(), original, source)
            putBooleanIfPresent(tls, "disable_sni", input ?: JSONObject(), original, source)
            copyStringArrayIfPresent(tls, "alpn", input ?: JSONObject(), source)
            copyStringArrayIfPresent(tls, "certificate_public_key_sha256", input ?: JSONObject(), source)
            if (!tls.has("certificate_public_key_sha256")) {
                val pin = firstString(input ?: JSONObject(), original, "pinSHA256", "pin_sha256").ifBlank { firstString(source, source, "pinSHA256", "pin_sha256") }
                if (pin.isNotBlank()) tls.put("certificate_public_key_sha256", JSONArray().put(pin))
            }
            putString(tls, "certificate", firstString(input ?: JSONObject(), original, "certificate", "peer_certificate"))
            putBooleanIfPresent(tls, "fragment", input ?: JSONObject(), original, source)
            putString(tls, "spoof", firstString(input ?: JSONObject(), original, "spoof", "sni_spoofing"))
            putString(tls, "spoof_method", firstString(input ?: JSONObject(), original, "spoof_method"))
            copyObjectIfPresent(tls, "utls", input ?: JSONObject(), source)
            copyObjectIfPresent(tls, "reality", input ?: JSONObject(), source)
            copyObjectIfPresent(tls, "ech", input ?: JSONObject(), source)
            if (!tls.has("reality")) {
                val publicKey = firstString(original, source, "reality_public_key", "public_key")
                val shortId = firstString(original, source, "reality_short_id", "short_id")
                if (publicKey.isNotBlank() || shortId.isNotBlank()) tls.put("reality", JSONObject().put("enabled", true).apply {
                    putString(this, "public_key", publicKey)
                    putString(this, "short_id", shortId)
                })
            }
            outbound.put("tls", tls)
        }

        private fun normalizeV2RayTransport(outbound: JSONObject, original: JSONObject, source: JSONObject) {
            val input = original.optJSONObject("transport") ?: source.optJSONObject("transport") ?: JSONObject()
            var transportType = input.optString("type").lowercase().ifBlank { firstString(original, source, "transport_type", "network", "network_type") }.lowercase()
            if (transportType == "tcp") transportType = ""
            if (transportType.isBlank()) return
            if (transportType !in setOf("ws", "grpc", "http", "httpupgrade", "quic")) return
            val transport = JSONObject().put("type", transportType)
            when (transportType) {
                "ws", "httpupgrade" -> {
                    putString(transport, "path", firstString(input, original, "path").ifBlank { firstString(source, source, "path") })
                    val host = firstString(input, original, "host").ifBlank { firstString(source, source, "host") }
                    val headers = input.optJSONObject("headers") ?: original.optJSONObject("headers") ?: source.optJSONObject("headers")
                    val rawHost = headers?.opt("Host")?.let { if (it is JSONArray) it.optString(0) else it.toString() }.orEmpty()
                    if (rawHost.isNotBlank() || host.isNotBlank()) transport.put("headers", JSONObject().put("Host", rawHost.ifBlank { host }))
                }
                "grpc" -> putString(transport, "service_name", firstString(input, original, "service_name").ifBlank { firstString(source, source, "service_name") })
                "http" -> {
                    putString(transport, "path", firstString(input, original, "path").ifBlank { firstString(source, source, "path") })
                    val host = firstString(input, original, "host").ifBlank { firstString(source, source, "host") }
                    if (host.isNotBlank()) transport.put("host", JSONArray().put(host))
                }
            }
            outbound.put("transport", transport)
        }

        /** Converts a legacy vless:// entry when the catalog contains one. */
        fun fromLegacyUri(source: JSONObject, uriText: String, index: Int): Server? = runCatching {
            val uri = Uri.parse(uriText)
            val outbound = JSONObject().put("type", "vless").put("tag", source.optString("Name", "VLESS ${index + 1}")).put("server", uri.host ?: return null).put("server_port", uri.port.takeIf { it > 0 } ?: 443).put("uuid", uri.userInfo ?: return null)
            val query = uri.queryParameterNames.associateWith { uri.getQueryParameter(it).orEmpty() }
            if (query["security"].orEmpty().isNotBlank() && query["security"] != "none") outbound.put("tls", JSONObject().put("enabled", true).put("server_name", query["sni"].orEmpty().ifBlank { query["host"].orEmpty() }))
            if (uri.path.orEmpty().isNotBlank() || query["type"] in setOf("ws", "grpc", "httpupgrade")) {
                val transport = JSONObject().put("type", query["type"].orEmpty().ifBlank { "ws" }).put("path", uri.path.orEmpty())
                query["host"]?.takeIf { it.isNotBlank() }?.let { transport.put("headers", JSONObject().put("Host", it)) }
                outbound.put("transport", transport)
            }
            val tier = when {
                source.optString("accessTier").equals("VIP", true) || source.optString("plan").equals("VIP", true) -> "VIP"
                else -> "Free"
            }
            Server(
                source.optString("id").ifBlank { "server-$index" },
                source.optString("Name", source.optString("name", "VLESS ${index + 1}")),
                source.optString("category", source.optString("Category", "Servers")),
                tier,
                "VLESS",
                outbound,
                enabled = !source.has("enabled") || source.optBoolean("enabled", true),
            )
        }.getOrNull()
    }
}

/** One place to map ISO country codes to native emoji flags and name/tag fallbacks. */
object ServerFlags {
    private val known = mapOf("US" to "United States", "SG" to "Singapore", "JP" to "Japan", "NL" to "Netherlands", "DE" to "Germany", "GB" to "United Kingdom", "FR" to "France", "CA" to "Canada", "AU" to "Australia", "HK" to "Hong Kong", "KR" to "South Korea", "IN" to "India", "TH" to "Thailand", "MM" to "Myanmar", "ID" to "Indonesia", "TR" to "Turkey", "CH" to "Switzerland", "SE" to "Sweden")
    fun countryCode(explicit: String, name: String, tag: String): String {
        val code = explicit.trim().uppercase()
        if (code.matches(Regex("[A-Z]{2}"))) return code
        val text = "$name $tag".uppercase()
        return known.entries.firstOrNull { (iso, country) -> Regex("(^|[^A-Z])(?:${iso}|${Regex.escape(country.uppercase())})([^A-Z]|$)").containsMatchIn(text) }?.key.orEmpty()
    }
    fun emoji(code: String): String {
        val value = code.uppercase()
        if (value.length != 2 || value.any { it !in 'A'..'Z' }) return "🌐"
        return String(Character.toChars(0x1F1E6 + (value[0].code - 'A'.code))) + String(Character.toChars(0x1F1E6 + (value[1].code - 'A'.code)))
    }
    fun label(code: String): String = known[code.uppercase()] ?: code.uppercase()
}
