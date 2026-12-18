package com.dawray.edity.plan

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The edit plan from the PRD's Architecture section. The renderer (preview and
 * export) only ever reads this. Phase 2 fills in sources, segments and words;
 * later phases add hook, captions, zooms, overlays, music, sfx and audio.
 * All times are in seconds.
 */
@Serializable
data class EditPlan(
    val version: Int = 1,
    val aspect: String = "9:16",
    val styleId: String,
    val sources: List<Source>,
    /** The parts of the sources that are kept, in play order. */
    val segments: List<Segment>,
    /** Every transcribed word, in source time. Removed words have a [Word.cut] reason. */
    val words: List<Word>,
) {
    /** Length of the finished video. */
    val duration: Double get() = segments.sumOf { it.out - it.`in` }

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
        fun fromJson(text: String): EditPlan = json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class Source(val id: String, val uri: String, val duration: Double)

@Serializable
data class Segment(val src: String, val `in`: Double, val out: Double)

@Serializable
data class Word(
    val src: String,
    val t: Double,
    val d: Double,
    val text: String,
    val emphasis: Boolean = false,
    /** Null if kept; otherwise why it was cut: "filler" or "retake". */
    val cut: String? = null,
) {
    val end: Double get() = t + d
}
