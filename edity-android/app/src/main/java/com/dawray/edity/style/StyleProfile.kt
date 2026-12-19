package com.dawray.edity.style

import com.dawray.edity.data.StylePreset
import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.Grade
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What was measured in one reference video. Null means "not seen in this video". */
@Serializable
data class RefStats(
    val duration: Double,
    /** Average seconds between cuts. */
    val shotLength: Double?,
    val zoomsPerMinute: Double,
    /** Typical punch-in strength, e.g. 1.15. */
    val zoomScale: Double?,
    val caption: CaptionLook?,
    /** Centre of the caption line as a fraction of the frame height. */
    val captionY: Double?,
    /** Music level against the voice (dB), or null if there's no music bed. */
    val musicDb: Double?,
    val bpm: Double?,
    /** Average colour: saturation 0..1, brightness 0..1, warmth -1..1 (red minus blue). */
    val saturation: Double,
    val brightness: Double,
    val warmth: Double,
)

/**
 * The owner's editing style: learned from their reference videos, then nudged
 * by every fix they make to an AI edit. Stored as style.json on the phone.
 */
@Serializable
data class StyleProfile(
    /** How many reference videos it was learned from (0 = defaults). */
    val references: Int = 0,
    val caption: CaptionLook? = null,
    val captionY: Double = 0.66,
    val shotLength: Double = 3.0,
    val zoomsPerMinute: Double = 10.0,
    val zoomScale: Double = 1.2,
    val music: Boolean = true,
    /** Music level against the voice, before ducking. */
    val musicDb: Double = -12.0,
    /** "upbeat", "calm" or "energetic". */
    val musicMood: String = "upbeat",
    val grade: Grade = Grade(),
    val photosPerMinute: Double = 3.0,
    /** One friendly line describing the style. */
    val feel: String = "",
    /** How many of the owner's fixes have been learned from. */
    val fixes: Int = 0,
    /** The latest things the owner changed, newest last (shown to the on-device model). */
    val notes: List<String> = emptyList(),
) {
    val learned: Boolean get() = references > 0 || fixes > 0

    /** "fast", "steady" or "calm", from how often the cuts come. */
    val pace: String
        get() = when {
            shotLength < 2.0 -> "fast"
            shotLength > 4.5 -> "calm"
            else -> "steady"
        }

    /** Longest pause kept inside a sentence: fast styles cut tighter. */
    val maxSilence: Double
        get() = when (pace) {
            "fast" -> 0.25
            "calm" -> 0.6
            else -> 0.4
        }

    /** The numbers the AI edit pipeline uses. */
    fun preset(): StylePreset = StylePreset(
        id = ID,
        name = "My style",
        blurb = feel,
        zoomScale = zoomScale.coerceIn(1.05, 1.3),
        zoomEvery = if (zoomsPerMinute < 0.5) 1e9 else (60.0 / zoomsPerMinute).coerceIn(2.0, 30.0),
        photosPerMinute = photosPerMinute.coerceIn(0.0, 6.0),
        musicMood = musicMood,
        musicDb = musicDb.coerceIn(-30.0, -3.0),
    )

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val ID = "mine"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): StyleProfile = json.decodeFromString(serializer(), text)
        fun statsFromJson(text: String): RefStats = json.decodeFromString(RefStats.serializer(), text)
        fun statsToJson(stats: RefStats): String = json.encodeToString(RefStats.serializer(), stats)
    }
}
