package com.dawray.edity.data

import android.content.SharedPreferences

/** The few plain (non-secret) settings, kept behind a tiny interface so they can be unit tested. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

class SharedPrefsStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}

/** Export frame rates offered in Settings. The PRD default is 60 fps. */
enum class ExportFps(val fps: Int, val label: String) {
    Fps60(60, "60 fps (smoothest)"),
    Fps30(30, "30 fps (smaller files)"),
}

/** Which speech model makes the captions. */
enum class SpeechQuality(val label: String, val detail: String) {
    Best("Best words", "Large model, about 550 MB. Fewer mistakes; takes about as long as the clip."),
    Fast("Fast", "Small model, about 57 MB. Quicker, more mistakes."),
}

/** Plain settings: last-used style, music folder and export options. */
class AppPrefs(private val store: KeyValueStore) {
    /** The style picked last time; Pick clips preselects it. Unknown ids fall back to the first preset. */
    var lastStyleId: String
        get() = presetById(store.getString(KEY_STYLE)).id
        set(value) = store.putString(KEY_STYLE, presetById(value).id)

    /** Folder the owner fills with royalty-free music (a content:// tree URI), or null if not picked yet. */
    var musicFolderUri: String?
        get() = store.getString(KEY_MUSIC)?.takeIf { it.isNotBlank() }
        set(value) = store.putString(KEY_MUSIC, value.orEmpty())

    var exportFps: ExportFps
        get() = ExportFps.entries.firstOrNull { it.name == store.getString(KEY_FPS) } ?: ExportFps.Fps60
        set(value) = store.putString(KEY_FPS, value.name)

    /** True once the first-launch screen (add reference videos) has been seen. */
    var onboarded: Boolean
        get() = store.getString(KEY_ONBOARDED) == "1"
        set(value) = store.putString(KEY_ONBOARDED, if (value) "1" else "0")

    /** Whose look AI edits get: "house" (My style), "mix" (all reference videos) or "ref:<file>" (copy one video). */
    var styleSource: String
        get() = store.getString(KEY_SOURCE)?.takeIf { it == STYLE_MIX || it.startsWith(STYLE_REF) } ?: STYLE_HOUSE
        set(value) = store.putString(KEY_SOURCE, value)

    /** Names and words to spell the owner's way in captions, one per line or comma ("Dawud", or "dawood=Dawud"). */
    var spellings: List<String>
        get() = store.getString(KEY_WORDS).orEmpty().split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        set(value) = store.putString(KEY_WORDS, value.joinToString("\n"))

    var speechQuality: SpeechQuality
        get() = SpeechQuality.entries.firstOrNull { it.name == store.getString(KEY_SPEECH) } ?: SpeechQuality.Best
        set(value) = store.putString(KEY_SPEECH, value.name)

    var projectSort: ProjectSort
        get() = ProjectSort.entries.firstOrNull { it.name == store.getString(KEY_SORT) } ?: ProjectSort.Edited
        set(value) = store.putString(KEY_SORT, value.name)

    companion object {
        const val STYLE_HOUSE = "house"
        const val STYLE_MIX = "mix"
        const val STYLE_REF = "ref:"
        private const val KEY_SOURCE = "style_source"
        private const val KEY_WORDS = "spellings"
        private const val KEY_ONBOARDED = "onboarded"
        private const val KEY_SORT = "project_sort"
        private const val KEY_STYLE = "default_style"
        private const val KEY_MUSIC = "music_folder"
        private const val KEY_FPS = "export_fps"
        private const val KEY_SPEECH = "speech_quality"
    }
}

/** How the Projects grid is ordered. */
enum class ProjectSort(val label: String) {
    Edited("Last edited"),
    Newest("Newest first"),
    Name("Name"),
}
