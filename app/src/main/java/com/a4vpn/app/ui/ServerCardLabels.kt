package com.a4vpn.app.ui

import com.a4vpn.app.model.Server
import java.util.Locale

private val hiddenServerLabelTokens = setOf(
    "ALL", "SERVER", "SERVERS", "FREE", "VIP", "PREMIUM",
    "VLESS", "VMESS", "V2RAY", "XRAY", "SHADOWSOCKS",
    "HYSTERIA", "HYSTERIA2", "SSH", "DNSTT", "TROJAN", "TUIC",
    "SOCKS", "SOCKS5", "WIREGUARD", "WG", "NAIVE", "BROOK", "JUICE", "ANYTLS",
    "HTTP", "HTTPS", "HTTPUPGRADE", "XHTTP", "QUIC", "WS", "GRPC",
)
private val hiddenProtocolNames = Regex(
    "VLESS|VMESS|V2RAY|XRAY|SHADOWSOCKS|HYSTERIA2?|SSH|DNSTT|TROJAN|TUIC|SOCKS5?|WIREGUARD|NAIVE|BROOK|JUICE|ANYTLS",
    RegexOption.IGNORE_CASE,
)

/** Presentation-only label cleanup; the original Server and its outbound remain untouched. */
internal fun Server.cardDisplayName(language: String): String {
    val tokens = name
        .replace(listOf("ဆာဗာ", "အားလုံး").joinToString(""), " ")
        .replace(hiddenProtocolNames, " ")
        .replace(Regex("\\.(?=[A-Za-z])"), " ")
        .split(Regex("[\\s_/|·,:;()\\[\\]{}-]+"))
        .filter(String::isNotBlank)
        .filterNot { it.uppercase(Locale.ROOT) in hiddenServerLabelTokens }
    return tokens.joinToString(" ").ifBlank {
        AppStrings.text(if (isVip) "vip_servers" else "free_servers", language)
    }
}
