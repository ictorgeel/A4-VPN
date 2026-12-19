package com.a4vpn.reseller

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class ResellerTokenStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "a4_reseller_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun readToken(): String = prefs.getString(KEY_RESELLER_TOKEN, "").orEmpty()
    fun saveToken(token: String) { prefs.edit().putString(KEY_RESELLER_TOKEN, token.trim()).apply() }
    fun clearToken() { prefs.edit().remove(KEY_RESELLER_TOKEN).apply() }

    private companion object {
        const val KEY_RESELLER_TOKEN = "reseller_token"
    }
}
