package com.a4vpn.app.ui

import com.a4vpn.app.model.CountryMetadata
import com.a4vpn.app.model.Server
import java.util.Locale

internal fun countryFlagEmoji(countryCode: String?): String? {
    val code = countryCode?.trim()?.uppercase(Locale.ROOT) ?: return null
    if (code.length != 2 || code.any { it !in 'A'..'Z' }) return null
    val first = Character.toChars(0x1F1E6 + (code[0] - 'A'))
    val second = Character.toChars(0x1F1E6 + (code[1] - 'A'))
    return String(first) + String(second)
}

internal fun Server.localizedCountry(language: String): String? =
    countryCode?.let { CountryMetadata.localizedName(it, language) }

internal fun Server.countryFlag(): String? = countryFlagEmoji(countryCode)
