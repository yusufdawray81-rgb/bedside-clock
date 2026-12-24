package com.dawray.edity.plan

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The edit plan from the PRD's Architecture section. The renderer (preview and
 * export) only ever reads this. Phase 2 fills in sources, segments and words;
 * Phase 3 adds hook, captions, zooms and audio; Phase 4 adds overlays, music and sfx.
 * All times are in seconds. Words are in source time; hook and zooms are in
 * the finished video's time.
 */
@Serializable
data class EditPlan(
    val version: Int = 1,
    /** The project's name, shown on the Projects grid. */
    val name: String = "",
    val aspect: String = "9:16",
    /** Style preset the AI edit used; "manual" for projects made by hand. */
    val styleId: String = "manual",
    val sources: List<Source>,
    /** The parts of the sources that are kept, in play order. */
    val segments: List<Segment>,
    /** Every transcribed word, in source time. Removed words have a [Word.cut] reason. */
    val words: List<Word> = emptyList(),
    /** Hook title at the top for the first 3 s (output time). Null until written. */
    val hook: Hook? = null,
    val captions: Captions? = null,
    /** Punch-ins, in output time. */
    val zooms: List<Zoom> = emptyList(),
    val audio: AudioFx? = null,
    /** Stock photos that pop in on a word (output time). */
    val overlays: List<Overlay> = emptyList(),
    val music: Music? = null,
    val sfx: List<SfxCue> = emptyList(),
    /** File (in the project folder) with music and sound effects pre-mixed; played next to the speech. */
    val bed: String? = null,
    /** Sound the owner added on the audio track (music, voice, effects), on the output timeline. */
    val audioClips: List<AudioClip> = emptyList(),
    /** Volume of the clips' own sound, 0 (muted) to 1. */
    val videoVolume: Double = 1.0,
    /** Text, stickers, photos and doodles placed by hand, drawn in list order (last on top). */
    val layers: List<Layer> = emptyList(),
    /** Colour: adjust sliders and a filter, applied to the whole video. */
    val grade: Grade = Grade(),
    /** Wide footage in a vertical video: where the crop sits so the speaker stays in frame. Null = centred. */
    val reframe: Reframe? = null,
    /** What kind of video the AI took this for: "talking", "voiceover" or "montage" ([Kind]). */
    val kind: String = "talking",
    /** Why it picked that kind, shown in "Why?". Null for projects made by hand. */
    val kindWhy: String? = null,
    /** Transitions between shots, in output time. */
    val transitions: List<Transition> = emptyList(),
    /** Film looks drawn over the whole video (ids in presets/PresetLibrary: grain, light_leak, vignette...). */
    val looks: List<String> = emptyList(),
) {
    /** Length of the finished video. */
    val duration: Double get() = segments.sumOf { it.length }

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
        fun fromJson(text: String): EditPlan = json.decodeFromString(serializer(), text)
    }
}

/**
 * Auto-reframe for wide (landscape) footage in a 9:16 video: [cx] is the
 * centre of the crop as a fraction of the source width (already kept inside
 * the frame), [srcAspect] the source's width / height.
 */
@Serializable
data class Reframe(val cx: Double, val srcAspect: Double)

@Serializable
data class Source(
    val id: String,
    val uri: String,
    val duration: Double,
    /** A sound file in the project with the noise taken out, played instead of the clip's own sound. */
    val voice: String? = null,
)

@Serializable
data class Segment(
    val src: String,
    val `in`: Double,
    val out: Double,
    /** How fast it plays: 2 is twice as fast, 0.5 is slow motion. */
    val speed: Double = 1.0,
) {
    /** How long it lasts in the finished video. */
    val length: Double get() = (out - `in`) / speed
}

@Serializable
data class Word(
    val src: String,
    val t: Double,
    val d: Double,
    val text: String,
    val emphasis: Boolean = false,
    /** Null if kept; otherwise why it was cut: "filler", "stumble", "retake" or "script". */
    val cut: String? = null,
) {
    val end: Double get() = t + d
}

@Serializable
data class Hook(
    val text: String,
    val start: Double = 0.0,
    val end: Double = 3.0,
    /** Top edge as a fraction of the frame height. */
    val top: Double = 0.15,
    /** "edi" (on-device model), "transcript" (offline fallback) or "gemini" (old projects). */
    val source: String = "transcript",
    /** Title look learned from the owner's reference videos; null uses the plain default. */
    val look: CaptionLook? = null,
)

@Serializable
data class Captions(
    /** One of [com.dawray.edity.look.CaptionStyles]. */
    val preset: String = "bold-white-gold",
    /** Centre of the caption line as a fraction of the frame height. */
    val y: Double = 0.66,
    /** A look learned from the owner's reference videos; wins over [preset] when set. */
    val look: CaptionLook? = null,
)

/** Caption look learned from reference videos. Colours are "#RRGGBB". */
@Serializable
data class CaptionLook(
    val text: String = "#FFFFFF",
    /** Colour of the word being said right now (same as [text] means no highlight). */
    val active: String = "#FFFFFF",
    val outline: Boolean = true,
    /** Colour of a box behind the line, or null for none. */
    val box: String? = null,
    val uppercase: Boolean = false,
    /** Letter size as a fraction of the frame width. */
    val size: Double = 0.075,
    /** One of the Text tool's fonts. */
    val font: String = "classic",
    /** Most words shown at once. */
    val maxWords: Int = 3,
    /** Font weight, 100 to 900 (variable fonts follow it; fixed fonts keep their own). */
    val weight: Int = 800,
    /** Outline thickness as a fraction of the letter size (drawn when [outline] is on). */
    val stroke: Double = 0.14,
    val strokeColor: String = "#000000",
    /** Drop shadow strength, 0 (none) to 1 (strong). */
    val shadow: Double = 0.4,
    /** Most lines one caption wraps onto (1 or 2). */
    val lines: Int = 1,
    /** How a caption comes in: "pop", "none", "word" (one word at a time), "fade" or "slide". */
    val animation: String = "pop",
    /** How the word being said stands out: "color", "box", "scale", "none", or "fill" (karaoke: grey words turn white as they're said). */
    val highlight: String = "color",
    /** Box colour behind the word being said, when [highlight] is "box". */
    val activeBox: String? = null,
    /** Extra space between letters, as a fraction of the letter size. */
    val letterSpacing: Double = 0.0,
    /** Colour of the words not said yet, when [highlight] is "fill". */
    val dim: String = "#9A9A9A",
    /** Break captions where a person would (after a stop, before "in the morning"), not every few words. */
    val phrases: Boolean = false,
    /** Keep full stops in captions. */
    val keepStops: Boolean = false,
)

/** A transition into the shot that starts at [t] (output time). Kinds are in the preset library. */
@Serializable
data class Transition(val t: Double, val kind: String, val d: Double = 0.3)

@Serializable
data class Zoom(
    val t: Double,
    val d: Double,
    val scale: Double,
    /** Point that stays still while zooming (the eyes), as frame fractions. */
    val cx: Double = 0.5,
    val cy: Double = 0.4,
    /** "easeOutCubic" (smooth punch-in), "cut" (instant, like a jump cut) or "push" (creeps from [from] to [scale]). */
    val ease: String = "easeOutCubic",
    /** Where a "push" starts. */
    val from: Double = 1.0,
)

@Serializable
data class AudioFx(
    val denoise: Boolean = true,
    val targetLufs: Double = -14.0,
    /** Measured on the kept parts; gain = target - measured. */
    val measuredLufs: Double? = null,
    val gainDb: Double = 0.0,
    /** Below this level (dBFS) the noise gate gently turns things down. */
    val gateDb: Double = -60.0,
)

@Serializable
data class Overlay(
    val type: String = "photo",
    /** Where the stock photo came from (its page online), kept for reference. */
    val url: String,
    /** Downloaded copy in the project folder. */
    val file: String,
    val t: Double,
    val d: Double,
    /** [x, y, w, h] as frame fractions. */
    val box: List<Double>,
    /** Where captions sit while this photo shows (they move out of its way). */
    val captionY: Double? = null,
    /** Stock photo credit (author and licence) and its page. */
    val credit: String = "",
    val creditUrl: String = "",
    /** Fills the whole frame (a cut-away) instead of a framed card. */
    val full: Boolean = false,
    /** Tilt in degrees, for photo cards in a cluster. */
    val tilt: Double = 0.0,
    /** "card" (white border, on its own) or "cluster" (borderless, several side by side). */
    val look: String = "card",
    /** What was searched for, so swapping it starts from the same idea. */
    val query: String = "",
)

@Serializable
data class Music(
    val uri: String,
    val name: String,
    /** Where in the track the video starts (seconds). */
    val offset: Double,
    val bpm: Double,
    val mood: String,
    val gainDb: Double = -18.0,
    val duckDb: Double = -8.0,
    /** Beat times on the video's timeline. */
    val beats: List<Double> = emptyList(),
)

@Serializable
data class SfxCue(val file: String, val t: Double)

/** A piece of sound placed on the audio track. Times in seconds. */
@Serializable
data class AudioClip(
    val id: String,
    val uri: String,
    val name: String,
    /** Where it starts on the finished video's timeline. */
    val start: Double,
    /** The part of the file that plays. */
    val `in`: Double,
    val out: Double,
    /** Full length of the file, so trimming can't go past it. */
    val fileDuration: Double,
    val volume: Double = 1.0,
) {
    val length: Double get() = out - `in`
    val end: Double get() = start + length
}

/**
 * Something drawn on top of the video for a while: text, a sticker (an emoji),
 * a photo or a doodle. Position is the centre as frame fractions; [scale] is the
 * width as a fraction of the frame width (for text: the letter height).
 */
@Serializable
data class Layer(
    val id: String,
    val kind: String,
    val start: Double,
    val end: Double,
    val x: Double = 0.5,
    val y: Double = 0.4,
    val scale: Double = 0.5,
    /** Degrees, clockwise. */
    val rotation: Double = 0.0,
    val text: String = "",
    val font: String = "classic",
    /** ARGB as "#RRGGBB". */
    val color: String = "#FFFFFF",
    val align: String = "center",
    /** "none", "shadow", "box" or "outline". */
    val bg: String = "shadow",
    /** Picture in the project folder (photo, cutout or doodle). */
    val file: String = "",
    /** Picture width / height. */
    val aspect: Double = 1.0,
    /** Photographer credit for stock photos ("Photo by X, CC BY 4.0, via Openverse"). */
    val credit: String = "",
) {
    val length: Double get() = end - start

    companion object {
        const val TEXT = "text"
        const val STICKER = "sticker"
        const val PHOTO = "photo"
        const val DOODLE = "doodle"
    }
}

/** Colour settings, each from -1 to 1 (0 = untouched), plus a named filter at [intensity]. */
@Serializable
data class Grade(
    val brightness: Double = 0.0,
    val contrast: Double = 0.0,
    val saturation: Double = 0.0,
    val warmth: Double = 0.0,
    val filter: String = "none",
    val intensity: Double = 1.0,
) {
    val isNeutral: Boolean get() = this == Grade() || (filter == "none" && brightness == 0.0 && contrast == 0.0 && saturation == 0.0 && warmth == 0.0)
}
