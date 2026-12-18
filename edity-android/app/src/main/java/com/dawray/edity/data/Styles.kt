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
)

val StylePresets = listOf(
    StylePreset("dan-martell", "Dan Martell talking head", "Bold captions, steady punch-ins", zoomScale = 1.2, zoomEvery = 4.0),
    StylePreset("clean-minimal", "Clean minimal", "Short captions, gentle cuts", zoomScale = 1.12, zoomEvery = 7.0),
    StylePreset("hype-fast-cut", "Hype fast-cut", "Snappy cuts, big zooms, lots of pops", zoomScale = 1.3, zoomEvery = 2.5),
    StylePreset("youtube-long", "YouTube long-form", "16:9, calmer pace, chapters", aspect = "16:9", zoomScale = 1.1, zoomEvery = 8.0),
)

fun presetById(id: String?): StylePreset = StylePresets.firstOrNull { it.id == id } ?: StylePresets.first()
