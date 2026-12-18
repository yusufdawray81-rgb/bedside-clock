package com.dawray.edity.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppPrefsTest {
    private class MemoryStore : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
    }

    @Test fun fourPresetsLoadWithUniqueIds() {
        assertEquals(
            listOf("Dan Martell talking head", "Clean minimal", "Hype fast-cut", "YouTube long-form"),
            StylePresets.map { it.name },
        )
        assertEquals(4, StylePresets.map { it.id }.toSet().size)
    }

    @Test fun firstRunPreselectsDanMartell() {
        assertEquals("dan-martell", AppPrefs(MemoryStore()).lastStyleId)
    }

    @Test fun lastUsedStyleIsRemembered() {
        val store = MemoryStore()
        AppPrefs(store).lastStyleId = "hype-fast-cut"
        // A fresh AppPrefs on the same storage is what the app sees after a restart.
        assertEquals("hype-fast-cut", AppPrefs(store).lastStyleId)
    }

    @Test fun unknownSavedStyleFallsBackToFirstPreset() {
        val store = MemoryStore().apply { map["default_style"] = "deleted-style" }
        assertEquals("dan-martell", AppPrefs(store).lastStyleId)
    }

    @Test fun musicFolderAndExportDefaults() {
        val prefs = AppPrefs(MemoryStore())
        assertNull(prefs.musicFolderUri)
        assertEquals(ExportFps.Fps60, prefs.exportFps)
        prefs.musicFolderUri = "content://music"
        prefs.exportFps = ExportFps.Fps30
        assertEquals("content://music", prefs.musicFolderUri)
        assertEquals(ExportFps.Fps30, prefs.exportFps)
    }
}
