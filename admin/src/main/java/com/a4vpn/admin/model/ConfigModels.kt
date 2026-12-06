package com.a4vpn.admin.model

import org.json.JSONArray
import org.json.JSONObject

data class RepoSettings(
    val owner: String = "ictorgeel",
    val repo: String = "A4-VPN",
    val branch: String = "main",
    val path: String = "a4_config.json"
)

data class ServerDraft(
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
    val host: String = ""
) {
    companion object {
        fun fromJson(o: JSONObject): ServerDraft {
            val tlsValue = o.opt("tls")
            val tlsObject = tlsValue as? JSONObject
            val utls = tlsObject?.optJSONObject("utls")
            val transport = o.optJSONObject("transport")
            val headers = transport?.optJSONObject("headers")
            return ServerDraft(
                tag = o.optString("tag", o.optString("name", o.optString("Name"))),
                server = o.optString("server"),
                port = o.optString("server_port", o.optString("port", "443")),
                uuid = o.optString("uuid"),
                flow = o.optString("flow"),
                enabled = if (o.has("enabled")) o.optBoolean("enabled", true) else true,
                tls = when (tlsValue) { is Boolean -> tlsValue; is JSONObject -> true; else -> o.optBoolean("tls", true) },
                serverName = tlsObject?.optString("server_name") ?: o.optString("server_name"),
                security = o.optString("security"),
                fingerprint = utls?.optString("fingerprint") ?: tlsObject?.optString("fingerprint") ?: o.optString("fingerprint"),
                network = transport?.optString("type", o.optString("network", "tcp")) ?: o.optString("network", "tcp"),
                path = transport?.optString("path", "") ?: "",
                host = headers?.optJSONArray("Host")?.optString(0) ?: headers?.optString("Host") ?: ""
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
        target.put("tag", draft.tag.trim())
        target.put("server", draft.server.trim())
        target.put("server_port", draft.port.trim().toIntOrNull() ?: 443)
        target.put("uuid", draft.uuid.trim())
        if (draft.flow.isBlank()) target.remove("flow") else target.put("flow", draft.flow.trim())
        target.put("enabled", draft.enabled)
        if (draft.security.isBlank()) target.remove("security") else target.put("security", draft.security.trim())
        if (draft.tls) {
            val tls = (target.opt("tls") as? JSONObject) ?: JSONObject()
            if (draft.serverName.isBlank()) tls.remove("server_name") else tls.put("server_name", draft.serverName.trim())
            if (draft.fingerprint.isBlank()) tls.remove("fingerprint") else tls.put("fingerprint", draft.fingerprint.trim())
            if (draft.fingerprint.isBlank()) tls.remove("utls") else tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", draft.fingerprint.trim()))
            target.put("tls", tls)
        } else target.put("tls", false)
        val transport = (target.opt("transport") as? JSONObject) ?: JSONObject()
        transport.put("type", draft.network.trim().ifBlank { "tcp" })
        if (draft.path.isBlank()) transport.remove("path") else transport.put("path", draft.path.trim())
        if (draft.host.isBlank()) transport.remove("headers") else transport.put("headers", JSONObject().put("Host", JSONArray().put(draft.host.trim())))
        target.put("transport", transport)
        if (index == null || index !in 0 until array.length()) array.put(target)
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
