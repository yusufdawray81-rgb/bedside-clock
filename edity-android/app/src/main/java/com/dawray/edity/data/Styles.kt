package com.dawray.edity.data

/**
 * The four presets the PRD ships with. Phase 3 uses their look numbers
 * (zoom strength and frequency, aspect); Phase 5 adds sliders and references.
 */
data class StylePreset(
    val id: String,
    val name: String,
    val blurb: String,
    val aspect: String = "9:16",
    /** Zoom strength, 1.10 to 1.30 (PRD). */
    val zoomScale: Double = 1.2,
    /** At most one zoom every this many seconds. */
    val zoomEvery: Double = 4.0,
    val captionPreset: String = "bold-white-gold",
    /** Photo clusters per minute (PRD: 2 to 4). */
    val photosPerMinute: Double = 3.0,
    /** "upbeat", "calm" or "energetic". */
    val musicMood: String = "upbeat",
    /** Music level relative to the -14 LUFS speech (dB), before ducking. */
    val musicDb: Double = -12.0,
    val sfxDb: Double = -10.0,
)

val StylePresets = listOf(
    StylePreset("dan-martell", "Dan Martell talking head", "Bold captions, steady punch-ins", zoomScale = 1.2, zoomEvery = 4.0, photosPerMinute = 3.0, musicMood = "upbeat"),
    StylePreset("clean-minimal", "Clean minimal", "Short captions, gentle cuts", zoomScale = 1.12, zoomEvery = 7.0, photosPerMinute = 2.0, musicMood = "calm", musicDb = -14.0, sfxDb = -16.0),
    StylePreset("hype-fast-cut", "Hype fast-cut", "Snappy cuts, big zooms, lots of pops", zoomScale = 1.3, zoomEvery = 2.5, photosPerMinute = 4.0, musicMood = "energetic", musicDb = -10.0, sfxDb = -7.0),
    StylePreset("youtube-long", "YouTube long-form", "16:9, calmer pace, chapters", aspect = "16:9", zoomScale = 1.1, zoomEvery = 8.0, photosPerMinute = 2.0, musicMood = "calm", musicDb = -15.0, sfxDb = -16.0),
)

fun presetById(id: String?): StylePreset = StylePresets.firstOrNull { it.id == id } ?: StylePresets.first()
