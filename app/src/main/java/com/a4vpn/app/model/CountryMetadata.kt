package com.a4vpn.app.model

import java.util.Locale

/** Display-only country metadata. This is never copied into a sing-box outbound. */
internal object CountryMetadata {
    private data class Country(val code: String, val aliases: Set<String>)

    private val countries = listOf(
        Country("SG", setOf("singapore", "sgp", "sg")),
        Country("US", setOf("united states", "united states of america", "usa", "america", "us")),
        Country("TH", setOf("thailand", "tha", "th")),
        Country("JP", setOf("japan", "jpn", "jp")),
        Country("MY", setOf("malaysia", "mys", "my")),
        Country("DE", setOf("germany", "deu", "de")),
    )

    private val byCode = countries.associateBy { it.code }

    fun resolveCode(vararg values: String?): String? {
        for (raw in values) {
            val value = raw?.trim()?.takeIf(String::isNotEmpty) ?: continue
            val normalized = value.uppercase(Locale.ROOT)
            if (normalized in byCode) return normalized
            val lower = value.lowercase(Locale.ROOT)
            for (country in countries) {
                if (country.aliases.any { alias ->
                        Regex("(?<![a-z])${Regex.escape(alias)}(?![a-z])", RegexOption.IGNORE_CASE).containsMatchIn(lower)
                    }
                ) return country.code
            }
        }
        return null
    }

    fun localizedName(code: String, language: String): String? {
        val normalized = code.uppercase(Locale.ROOT)
        val myanmar = language == "my"
        return when (normalized) {
            "SG" -> if (myanmar) "စင်ကာပူ" else "Singapore"
            "US" -> if (myanmar) "အမေရိကန်" else "United States"
            "TH" -> if (myanmar) "ထိုင်း" else "Thailand"
            "JP" -> if (myanmar) "ဂျပန်" else "Japan"
            "MY" -> if (myanmar) "မလေးရှား" else "Malaysia"
            "DE" -> if (myanmar) "ဂျာမနီ" else "Germany"
            else -> null
        }
    }
}
