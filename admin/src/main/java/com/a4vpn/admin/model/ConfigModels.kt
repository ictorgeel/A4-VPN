package com.a4vpn.admin.model

import org.json.JSONArray
import org.json.JSONObject

data class RepoSettings(
    val owner: String = "ictorgeel",
    val repo: String = "A4-VPN",
    val branch: String = "main",
    val path: String = "a4_config.json",
)

data class ServerDraft(
    val protocol: String = "VLESS",
    val tag: String = "",
    val server: String = "",
    val port: String = "443",
    val uuid: String = "",
    val flow: String = "",
    val enabled: Boolean = true,
    val tls: Boolean = true,
    val serverName: String = "",
    val security: String = "",
    val fingerprint: String = "",
    val network: String = "tcp",
    val path: String = "",
    val host: String = "",
    val alterId: String = "0",
    val method: String = "",
    val password: String = "",
    val username: String = "",
    val privateKey: String = "",
    val plugin: String = "",
    val pluginOptions: String = "",
    val obfs: String = "",
    val obfsPassword: String = "",
    val nameserver: String = "",
    val publicKey: String = "",
    val tunnelHost: String = "",
    val tunnelPort: String = "53",
) {
    companion object {
        val protocols = listOf("VLESS", "VMess", "Xray", "Hysteria", "Shadowsocks", "SSH", "DNSTT")

        private fun labelForType(type: String): String = when (type.lowercase()) {
            "vmess" -> "VMess"
            "hysteria", "hysteria2" -> "Hysteria"
            "shadowsocks", "ss" -> "Shadowsocks"
            "ssh" -> "SSH"
            "dnstt" -> "DNSTT"
            "xray" -> "Xray"
            else -> "VLESS"
        }

        fun fromJson(item: JSONObject): ServerDraft {
            val o = item.optJSONObject("outbound") ?: item
            val tlsValue = o.opt("tls")
            val tlsObject = tlsValue as? JSONObject
            val utls = tlsObject?.optJSONObject("utls")
            val transport = o.optJSONObject("transport")
            val headers = transport?.optJSONObject("headers")
            val type = item.optString("protocol").ifBlank { o.optString("type", "vless") }
            val resolvedProtocol = if (type.equals("vless", true) && item.optString("protocol").equals("Xray", true)) "Xray" else labelForType(type)
            val obfsObject = o.optJSONObject("obfs")
            return ServerDraft(
                protocol = resolvedProtocol,
                tag = item.optString("tag", item.optString("name", item.optString("Name", o.optString("tag")))),
                server = o.optString("server", item.optString("server")),
                port = o.optString("server_port", o.optString("port", item.optString("port", "443"))),
                uuid = o.optString("uuid"),
                flow = o.optString("flow"),
                enabled = if (item.has("enabled")) item.optBoolean("enabled", true) else true,
                // Preserve the catalog when TLS is absent. New drafts still use
                // ServerDraft.tls=true, but loading an existing plain WebSocket
                // entry must not turn it into TLS merely by opening the editor.
                tls = when (tlsValue) {
                    is Boolean -> tlsValue
                    is JSONObject -> true
                    else -> if (item.has("tls")) item.optBoolean("tls", false) else false
                },
                serverName = tlsObject?.optString("server_name") ?: o.optString("server_name", item.optString("server_name")),
                security = o.optString("security", o.optString("xray_security")),
                fingerprint = utls?.optString("fingerprint") ?: tlsObject?.optString("fingerprint") ?: o.optString("fingerprint"),
                network = transport?.optString("type", o.optString("network", item.optString("network", "tcp"))) ?: o.optString("network", "tcp"),
                path = transport?.optString("path", o.optString("path")) ?: o.optString("path"),
                host = headers?.optJSONArray("Host")?.optString(0) ?: headers?.optString("Host") ?: o.optString("host"),
                alterId = o.optString("alter_id", o.optString("alterId", "0")),
                method = o.optString("method", o.optString("cipher")),
                password = o.optString("password"),
                username = o.optString("user", o.optString("username")),
                privateKey = o.optString("private_key"),
                plugin = o.optString("plugin"),
                pluginOptions = o.optString("plugin_opts", o.optString("plugin_options")),
                obfs = obfsObject?.optString("type") ?: o.optString("obfs"),
                obfsPassword = obfsObject?.optString("password") ?: o.optString("obfs_password"),
                nameserver = o.optString("nameserver"),
                publicKey = o.optString("public_key"),
                tunnelHost = o.optString("tunnel_host"),
                tunnelPort = o.optString("tunnel_port", "53"),
            )
        }
    }
}

class ConfigDocument private constructor(private val root: JSONObject, val serverKey: String) {
    private val array: JSONArray get() = root.getJSONArray(serverKey)
    val size: Int get() = array.length()

    fun draftAt(index: Int): ServerDraft = ServerDraft.fromJson(array.getJSONObject(index))

    fun upsert(index: Int?, draft: ServerDraft) {
        val target = if (index != null && index in 0 until array.length()) array.getJSONObject(index) else JSONObject()
        val type = when (draft.protocol) {
            "VMess" -> "vmess"
            "Hysteria" -> "hysteria2"
            "Shadowsocks" -> "shadowsocks"
            "SSH" -> "ssh"
            "DNSTT" -> "dnstt"
            else -> "vless"
        }
        target.put("protocol", draft.protocol)
        target.put("type", type)
        target.put("tag", draft.tag.trim())
        target.put("server", draft.server.trim())
        target.put("server_port", draft.port.trim().toIntOrNull() ?: 443)
        target.put("enabled", draft.enabled)
        putOrRemove(target, "uuid", draft.uuid)
        putOrRemove(target, "flow", draft.flow)
        putOrRemove(target, "security", draft.security, draft.protocol == "VMess")
        putOrRemove(target, "xray_security", draft.security, draft.protocol == "Xray")
        putOrRemove(target, "alter_id", draft.alterId, draft.protocol == "VMess")
        putOrRemove(target, "method", draft.method, draft.protocol == "Shadowsocks")
        putOrRemove(target, "cipher", draft.method, draft.protocol == "Shadowsocks")
        putOrRemove(target, "password", draft.password, draft.protocol in setOf("Hysteria", "Shadowsocks"))
        putOrRemove(target, "user", draft.username, draft.protocol == "SSH")
        putOrRemove(target, "username", draft.username, draft.protocol == "SSH")
        putOrRemove(target, "private_key", draft.privateKey, draft.protocol == "SSH")
        putOrRemove(target, "plugin", draft.plugin, draft.protocol == "Shadowsocks")
        putOrRemove(target, "plugin_opts", draft.pluginOptions, draft.protocol == "Shadowsocks")
        putOrRemove(target, "nameserver", draft.nameserver, draft.protocol == "DNSTT")
        putOrRemove(target, "public_key", draft.publicKey, draft.protocol == "DNSTT")
        putOrRemove(target, "tunnel_host", draft.tunnelHost, draft.protocol == "DNSTT")
        putOrRemove(target, "tunnel_port", draft.tunnelPort, draft.protocol == "DNSTT")

        if (draft.protocol == "Hysteria") {
            val obfs = JSONObject().put("type", draft.obfs.trim().ifBlank { "salamander" })
            putOrRemove(obfs, "password", draft.obfsPassword)
            target.put("obfs", obfs)
        } else target.remove("obfs")

        if (draft.tls && draft.protocol in setOf("VLESS", "Xray", "VMess", "Hysteria")) {
            val tls = (target.opt("tls") as? JSONObject) ?: JSONObject()
            putOrRemove(tls, "server_name", draft.serverName)
            tls.remove("fingerprint")
            if (draft.fingerprint.isBlank()) tls.remove("utls") else tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", draft.fingerprint.trim()))
            tls.put("enabled", true)
            target.put("tls", tls)
        } else target.remove("tls")

        if (draft.protocol in setOf("VLESS", "Xray", "VMess")) {
            val transport = (target.opt("transport") as? JSONObject) ?: JSONObject()
            transport.put("type", draft.network.trim().ifBlank { "tcp" })
            putOrRemove(transport, "path", draft.path)
            if (draft.host.isBlank()) transport.remove("headers") else transport.put("headers", JSONObject().put("Host", draft.host.trim()))
            target.put("transport", transport)
        } else target.remove("transport")

        if (index == null || index !in 0 until array.length()) array.put(target)
    }

    private fun putOrRemove(target: JSONObject, key: String, value: String, enabled: Boolean = true) {
        if (enabled && value.isNotBlank()) target.put(key, value.trim()) else target.remove(key)
    }

    fun remove(index: Int) { if (index in 0 until array.length()) array.remove(index) }

    fun move(from: Int, to: Int) {
        if (from !in 0 until array.length() || to !in 0 until array.length() || from == to) return
        val item = array.getJSONObject(from)
        array.remove(from)
        val rebuilt = JSONArray()
        for (i in 0 until array.length() + 1) {
            if (i == to) rebuilt.put(item)
            if (i < array.length()) rebuilt.put(array.getJSONObject(i))
        }
        root.put(serverKey, rebuilt)
    }

    fun json(): String = root.toString(2)

    companion object {
        fun parse(text: String): ConfigDocument {
            val root = JSONObject(text)
            val key = when {
                root.opt("servers") is JSONArray -> "servers"
                root.opt("Servers") is JSONArray -> "Servers"
                else -> throw IllegalArgumentException("Config must contain a servers array")
            }
            return ConfigDocument(root, key)
        }
    }
}
