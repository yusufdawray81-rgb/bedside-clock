package com.dawray.edity.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/**
 * API keys are typed into Settings and kept encrypted on the phone
 * (EncryptedSharedPreferences). They never go in the code or the repo.
 */
class SettingsStore(context: Context) {
    private val secure: SharedPreferences = EncryptedSharedPreferences.create(
        "edity_keys",
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    private val plain: SharedPreferences =
        context.getSharedPreferences("edity_settings", Context.MODE_PRIVATE)

    fun key(name: ApiKey): String = secure.getString(name.prefName, "") ?: ""

    fun saveKeys(values: Map<ApiKey, String>) {
        secure.edit().apply {
            values.forEach { (k, v) -> putString(k.prefName, v.trim()) }
        }.apply()
    }

    var defaultStyleId: String
        get() = plain.getString("default_style", StylePresets.first().id) ?: StylePresets.first().id
        set(value) = plain.edit().putString("default_style", value).apply()
}

enum class ApiKey(val prefName: String, val label: String, val hint: String, val optional: Boolean) {
    Gemini("gemini", "Gemini API key", "Free key from Google AI Studio", false),
    Unsplash("unsplash", "Unsplash access key", "Free key from unsplash.com/developers", false),
    Groq("groq", "Groq API key", "Optional, for faster transcripts", true),
}
