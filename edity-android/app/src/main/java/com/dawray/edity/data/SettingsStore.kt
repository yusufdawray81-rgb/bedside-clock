package com.dawray.edity.data

import android.content.Context

/** Settings, kept on the phone. Edity needs no accounts and no API keys. */
class SettingsStore(context: Context) {
    init {
        // Older versions asked for an Unsplash key and kept it in its own locked file: remove the file.
        if (java.io.File(context.dataDir, "shared_prefs/$OLD_KEYS.xml").exists()) runCatching { context.deleteSharedPreferences(OLD_KEYS) }
    }

    val prefs = AppPrefs(SharedPrefsStore(context.getSharedPreferences("edity_settings", Context.MODE_PRIVATE)))

    private companion object {
        const val OLD_KEYS = "edity_keys"
    }
}
