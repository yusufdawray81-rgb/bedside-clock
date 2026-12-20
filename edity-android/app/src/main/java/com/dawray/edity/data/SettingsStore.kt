package com.dawray.edity.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/**
 * Settings, kept on the phone. Edity needs no API keys; the encrypted store
 * only remains to wipe the Unsplash key older versions asked for.
 */
class SettingsStore(context: Context) {
    private val secure: SharedPreferences = EncryptedSharedPreferences.create(
        "edity_keys",
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    init {
        // Stock photos no longer need a key: wipe the old Unsplash key if one was saved.
        runCatching { secure.edit().remove("unsplash").apply() }
    }

    val prefs = AppPrefs(SharedPrefsStore(context.getSharedPreferences("edity_settings", Context.MODE_PRIVATE)))

    var defaultStyleId: String
        get() = prefs.lastStyleId
        set(value) { prefs.lastStyleId = value }
}
