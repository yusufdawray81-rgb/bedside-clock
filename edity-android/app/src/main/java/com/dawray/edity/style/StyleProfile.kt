package com.dawray.edity.style

import com.dawray.edity.data.StylePreset
import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.Grade
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Text that isn't the captions: the title at the start, or the line at the end. */
@Serializable
data class TextBlock(
    val text: String,
    val look: CaptionLook,
    /** Centre of the text, fraction of the frame height. */
    val y: Double,
    /** Seconds from the start of the video when it shows up and goes. */
    val from: Double,
    val to: Double,
    /** Written in all small letters. */
    val lowercase: Boolean = false,
)

/** A picture shown in a reference video: a cut-away that fills the frame, or a card over the speaker. */
@Serializable
data class PictureEvent(
    val t: Double,
    val d: Double,
    val full: Boolean,
    /** [x, y, w, h] as frame fractions. */
    val box: List<Double>,
    /** What the picture shows, from on-device image labelling ("Food", "City"…). */
    val labels: List<String> = emptyList(),
)

/** What was measured in one reference video. Null means "not seen in this video". */
@Serializable
data class RefStats(
    val duration: Double,
    /** Seconds where the picture cuts to a new shot. */
    val cuts: List<Double> = emptyList(),
    val zoomsPerMinute: Double = 0.0,
    /** Typical punch-in strength, e.g. 1.15. */
    val zoomScale: Double? = null,
    val caption: CaptionLook? = null,
    /** Centre of the caption line as a fraction of the frame height. */
    val captionY: Double? = null,
    val title: TextBlock? = null,
    val ending: TextBlock? = null,
    val pictures: List<PictureEvent> = emptyList(),
    /** Share of frames with a face (talking-head videos are near 1). */
    val faceShare: Double = 1.0,
    /** Average colour: saturation 0..1, brightness 0..1, warmth -1..1 (red minus blue). */
    val saturation: Double = 0.35,
    val brightness: Double = 0.5,
    val warmth: Double = 0.05,
    /** Seconds where a punch-in happens. */
    val zooms: List<Double> = emptyList(),
    /** How each cut goes from shot to shot (only cuts that were looked at closely). */
    val transitions: List<TransitionEvent> = emptyList(),
    /** Text that pops up mid-video. */
    val popups: List<PopupEvent> = emptyList(),
    /** Sound effects heard on cuts, zooms, pictures and pop-ups. */
    val sfx: List<SfxEvent> = emptyList(),
    /** Whether the sound was studied (false: no sound track, or it couldn't be read). */
    val heard: Boolean = false,
    /** Film looks seen all through it (preset library ids: "vignette", "letterbox"). */
    val looks: List<String> = emptyList(),
    /** How close each shot is (1.0 is the widest the video gets), or null if there's no face to tell by. */
    val framing: List<Double>? = null,
    /** The longest silence it leaves between words, or null if it never goes quiet. */
    val pause: Double? = null,
    /** Photos shown side by side when a group is complete. */
    val cluster: Int = 1,
)

/** How cuts go from shot to shot: share of cuts for each transition kind (the rest are plain cuts). */
@Serializable
data class TransitionStyle(
    val share: Map<String, Double> = emptyMap(),
    val seconds: Double = 0.3,
)

/** Key words that pop up on screen mid-video. */
@Serializable
data class PopupStyle(
    val perMinute: Double = 0.0,
    val look: CaptionLook? = null,
    val y: Double = 0.35,
    val seconds: Double = 1.2,
)

/**
 * Sound effects: for each moment ("cut", "zoom", "picture", "popup",
 * "transition"), how often it gets one and what it sounds like.
 */
@Serializable
data class SfxStyle(
    /** False until learned from references with sound; Edity's own habits are used then. */
    val learned: Boolean = false,
    val rate: Map<String, Double> = emptyMap(),
    val sound: Map<String, String> = emptyMap(),
)

/** How pictures are used: how often, where they sit, how long they stay, what they show. */
@Serializable
data class PictureStyle(
    val perMinute: Double = 3.0,
    /** Cut-aways that fill the frame, rather than cards over the speaker. */
    val full: Boolean = false,
    /** Where cards sit ([x, y, w, h]); null lets Edity find a spot clear of the face. */
    val box: List<Double>? = null,
    val seconds: Double = 1.6,
    /** Pictures also show in the first seconds (otherwise they start after the opening). */
    val inIntro: Boolean = false,
    /** The kinds of pictures used most. */
    val labels: List<String> = emptyList(),
    /** Photos shown together, side by side: 1 for single cards, 2 or 3 for groups that build up. */
    val cluster: Int = 1,
)

/** A title at the start or a line at the end, as the owner's videos use it. */
@Serializable
data class TextStyle(
    val look: CaptionLook,
    val y: Double,
    /** Title: seconds it stays up. Ending: seconds before the end it appears. */
    val seconds: Double,
    /** The words, for an ending like "Follow for more". Empty for titles (written per video). */
    val text: String = "",
    /** Titles in all small letters. */
    val lowercase: Boolean = false,
    /** The title stays exactly as long as the opening sentence, instead of [seconds]. */
    val withHook: Boolean = false,
)

/**
 * The owner's editing style: learned from their reference videos, then nudged
 * by every fix they make to an AI edit. Stored as style.json on the phone.
 * Music is not learned (the owner's choice).
 */
@Serializable
data class StyleProfile(
    /** How many reference videos it was learned from (0 = defaults). */
    val references: Int = 0,
    val caption: CaptionLook? = null,
    val captionY: Double = 0.66,
    /** Average seconds between cuts, overall and in each part of the video. */
    val shotLength: Double = 3.0,
    val introShot: Double = 3.0,
    val middleShot: Double = 3.0,
    val outroShot: Double = 3.0,
    val zoomsPerMinute: Double = 10.0,
    val zoomScale: Double = 1.2,
    /** Title at the start, or null if the owner's videos don't open with one. */
    val title: TextStyle? = TextStyle(CaptionLook(), 0.2, 3.0),
    /** A line at the end ("Follow for more"), or null. */
    val ending: TextStyle? = null,
    val pictures: PictureStyle = PictureStyle(),
    /** One word or two for the overall feel: "energetic", "calm", "moody"… */
    val mood: String = "",
    val grade: Grade = Grade(),
    // Music is picked from the owner's music folder, not learned.
    val music: Boolean = true,
    val musicMood: String = "upbeat",
    val musicDb: Double = -12.0,
    /** One friendly line describing the style. */
    val feel: String = "",
    val transitions: TransitionStyle = TransitionStyle(),
    val popups: PopupStyle = PopupStyle(),
    val sfx: SfxStyle = SfxStyle(),
    /** Film looks from the preset library drawn over the whole video. */
    val looks: List<String> = emptyList(),
    /** The caption preset in the library closest to the learned captions (shown, and used if a look can't be read). */
    val captionPreset: String? = null,
    /** How many of the owner's fixes have been learned from. */
    val fixes: Int = 0,
    /** The latest things the owner changed, newest last (shown to the on-device model). */
    val notes: List<String> = emptyList(),
    /** Shot by shot framing (wide, closer, wide); null uses punch-ins on stressed words. */
    val framing: com.dawray.edity.look.FramingStyle? = null,
    /** Longest silence left between words, in seconds; null works it out from the pace. */
    val pause: Double? = null,
    /** Edity's built-in copy of the owner's look ([MyStyle]), not measured from reference videos. */
    val builtIn: Boolean = false,
) {
    val learned: Boolean get() = builtIn || references > 0 || fixes > 0

    /** "fast", "steady" or "calm", from how often the cuts come. */
    val pace: String
        get() = when {
            shotLength < 2.0 -> "fast"
            shotLength > 4.5 -> "calm"
            else -> "steady"
        }

    /** Longest pause kept inside a sentence: fast styles cut tighter. */
    val maxSilence: Double
        get() = pause ?: when (pace) {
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
        photosPerMinute = pictures.perMinute.coerceIn(0.0, 8.0),
        musicMood = musicMood,
        musicDb = musicDb.coerceIn(-30.0, -3.0),
    )

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val ID = "mine"
        /** Bump when the measurements change, so reference videos are studied again. */
        const val STATS_VERSION = 5
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): StyleProfile = json.decodeFromString(serializer(), text)
        fun statsFromJson(text: String): RefStats = json.decodeFromString(RefStats.serializer(), text)
        fun statsToJson(stats: RefStats): String = json.encodeToString(RefStats.serializer(), stats)
    }
}
