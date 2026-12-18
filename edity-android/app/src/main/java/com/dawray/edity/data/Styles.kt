package com.dawray.edity.data

/** The four presets the PRD ships with. Phase 5 fills in their real settings. */
data class StylePreset(val id: String, val name: String, val blurb: String)

val StylePresets = listOf(
    StylePreset("dan-martell", "Dan Martell talking head", "Bold captions, steady punch-ins"),
    StylePreset("clean-minimal", "Clean minimal", "Short captions, gentle cuts"),
    StylePreset("hype-fast-cut", "Hype fast-cut", "Snappy cuts, big zooms, lots of pops"),
    StylePreset("youtube-long", "YouTube long-form", "16:9, calmer pace, chapters"),
)

fun presetById(id: String?): StylePreset = StylePresets.firstOrNull { it.id == id } ?: StylePresets.first()
