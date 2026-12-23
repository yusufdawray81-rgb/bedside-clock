package com.dawray.edity.presets

import com.dawray.edity.look.ColorGrade
import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.Grade
import kotlin.math.abs

/**
 * Every free preset Edity ships with, in one place: sound effects, caption
 * styles, transitions, film looks, filters and fonts. All of it is inside the
 * app (works offline) and free to use with no credit: the sounds and looks are
 * made by Edity's own code, the fonts are OFL or Apache 2.0 (see docs/PRESETS.md).
 *
 * The editor's pickers list these, and the AI editor chooses from them by id.
 */
object PresetLibrary {

    // ---------------- Sound effects ----------------

    data class SfxPreset(val id: String, val name: String, val group: String, val use: String)

    val sfx = listOf(
        SfxPreset("whoosh", "Whoosh", "Moves", "zoom-ins and cuts"),
        SfxPreset("whoosh_soft", "Soft whoosh", "Moves", "calm cuts and slides"),
        SfxPreset("swipe", "Swipe", "Moves", "quick slides and whip pans"),
        SfxPreset("riser", "Riser", "Moves", "build-up before a big moment"),
        SfxPreset("drop", "Bass drop", "Moves", "the big moment after a riser"),
        SfxPreset("pop", "Pop", "Pops", "photos and text popping in"),
        SfxPreset("bubble", "Bubble", "Pops", "stickers and emojis"),
        SfxPreset("click", "Click", "Pops", "buttons, lists, small reveals"),
        SfxPreset("tap", "Tap", "Pops", "soft text appear"),
        SfxPreset("typing", "Typing", "Pops", "text being typed"),
        SfxPreset("boom", "Boom", "Hits", "big statements, the hook"),
        SfxPreset("hit", "Hit", "Hits", "hard cuts on the beat"),
        SfxPreset("punch", "Punch", "Hits", "punchlines and jump cuts"),
        SfxPreset("glitch", "Glitch", "Hits", "glitch transitions"),
        SfxPreset("scratch", "Record scratch", "Hits", "wait, what? moments"),
        SfxPreset("ding", "Ding", "Rewards", "a tip or the right answer"),
        SfxPreset("sparkle", "Sparkle", "Rewards", "something new or shiny"),
        SfxPreset("cash", "Cha-ching", "Rewards", "money and results"),
        SfxPreset("notify", "Notification", "Rewards", "messages and alerts"),
        SfxPreset("error", "Wrong", "Rewards", "mistakes and myths"),
        SfxPreset("shutter", "Camera shutter", "Moments", "photos and freeze frames"),
        SfxPreset("tick", "Tick tock", "Moments", "time and deadlines"),
        SfxPreset("heartbeat", "Heartbeat", "Moments", "tension"),
    )

    val sfxGroups = listOf("Moves", "Pops", "Hits", "Rewards", "Moments")

    fun sfxById(id: String): SfxPreset? = sfx.firstOrNull { it.id == id }

    // ---------------- Transitions ----------------

    /** [energy] 0 = calm, 1 = hype. [sound] is the effect played on it (null for none). */
    data class TransitionPreset(val id: String, val name: String, val d: Double, val energy: Double, val sound: String?)

    val transitions = listOf(
        TransitionPreset("cut", "Cut", 0.0, 0.5, null),
        TransitionPreset("flash", "Flash", 0.3, 0.7, "hit"),
        TransitionPreset("dissolve", "Dissolve", 0.4, 0.2, null),
        TransitionPreset("dip_black", "Dip to black", 0.5, 0.1, null),
        TransitionPreset("zoom_in", "Zoom in", 0.35, 0.8, "whoosh"),
        TransitionPreset("zoom_out", "Zoom out", 0.35, 0.6, "whoosh_soft"),
        TransitionPreset("whip_left", "Whip left", 0.3, 0.9, "swipe"),
        TransitionPreset("whip_right", "Whip right", 0.3, 0.9, "swipe"),
        TransitionPreset("shake", "Shake", 0.3, 1.0, "punch"),
        TransitionPreset("spin", "Spin", 0.4, 0.9, "whoosh"),
        TransitionPreset("glitch", "Glitch", 0.3, 0.95, "glitch"),
        TransitionPreset("blur_zoom", "Blur zoom", 0.4, 0.7, "whoosh"),
    )

    fun transition(id: String): TransitionPreset = transitions.firstOrNull { it.id == id } ?: transitions.first()

    /** The library's transition closest to a kind seen in a reference video (any wording). */
    fun nearestTransition(kind: String): TransitionPreset {
        val k = kind.lowercase().replace(Regex("[^a-z]"), "")
        transitions.firstOrNull { it.id.replace("_", "") == k }?.let { return it }
        return when {
            "flash" in k || "white" in k -> transition("flash")
            "dissolve" in k || "cross" in k || "mix" in k -> transition("dissolve")
            "black" in k || "fade" in k || "dip" in k -> transition("dip_black")
            "glitch" in k || "rgb" in k -> transition("glitch")
            "shake" in k || "punch" in k -> transition("shake")
            "spin" in k || "rotat" in k -> transition("spin")
            "whip" in k || "slide" in k || "swipe" in k || "pan" in k -> transition(if ("right" in k) "whip_right" else "whip_left")
            "blur" in k -> transition("blur_zoom")
            "out" in k -> transition("zoom_out")
            "zoom" in k || "push" in k -> transition("zoom_in")
            else -> transition("cut")
        }
    }

    // ---------------- Film looks (overlays) ----------------

    data class LookPreset(val id: String, val name: String, val blurb: String)

    val looks = listOf(
        LookPreset("grain", "Film grain", "Fine moving grain, like film"),
        LookPreset("light_leak", "Light leak", "Warm light drifting over the edges"),
        LookPreset("vignette", "Vignette", "Darker corners, eyes to the middle"),
        LookPreset("vhs", "VHS", "Scan lines and a rolling tape band"),
        LookPreset("dust", "Dust", "Specks and scratches of old film"),
        LookPreset("letterbox", "Cinema bars", "Black bars top and bottom"),
    )

    fun lookById(id: String): LookPreset? = looks.firstOrNull { it.id == id }

    // ---------------- Fonts ----------------

    /** [vibe] helps the AI and the learner pick: bold, clean, fun, elegant, hand, retro. */
    data class FontPreset(val id: String, val name: String, val vibe: String, val licence: String)

    val fonts = listOf(
        FontPreset("classic", "Classic", "bold", "OFL (Nunito)"),
        FontPreset("montserrat", "Montserrat", "bold", "OFL"),
        FontPreset("poppins", "Poppins", "bold", "OFL"),
        FontPreset("inter", "Inter", "clean", "OFL"),
        FontPreset("bebas", "Bebas", "bold", "OFL"),
        FontPreset("anton", "Anton", "bold", "OFL"),
        FontPreset("oswald", "Oswald", "clean", "OFL"),
        FontPreset("archivo", "Archivo", "bold", "OFL"),
        FontPreset("bangers", "Bangers", "fun", "OFL"),
        FontPreset("luckiest", "Luckiest Guy", "fun", "Apache 2.0"),
        FontPreset("lilita", "Lilita", "fun", "OFL"),
        FontPreset("titan", "Titan", "fun", "OFL"),
        FontPreset("bungee", "Bungee", "retro", "OFL"),
        FontPreset("righteous", "Righteous", "retro", "OFL"),
        FontPreset("tinos", "Tinos", "elegant", "OFL"),
        FontPreset("playfair", "Playfair", "elegant", "OFL"),
        FontPreset("marker", "Marker", "hand", "Apache 2.0"),
        FontPreset("caveat", "Caveat", "hand", "OFL"),
        FontPreset("pacifico", "Pacifico", "hand", "OFL"),
        FontPreset("clean", "Clean", "clean", "system"),
        FontPreset("serif", "Serif", "elegant", "system"),
        FontPreset("mono", "Typewriter", "retro", "system"),
        FontPreset("hand", "Handwritten", "hand", "system"),
    )

    fun font(id: String): FontPreset? = fonts.firstOrNull { it.id == id }

    // ---------------- Caption styles ----------------

    /** A caption preset is a full caption look, so picking one is the same as a learned look. */
    data class CaptionPreset(val id: String, val name: String, val blurb: String, val look: CaptionLook)

    private const val WHITE = "#FFFFFF"

    /**
     * Popular Shorts caption styles. White text by default and never a yellow
     * highlight (the owner's rule); a few use another highlight colour you can pick.
     */
    val captions = listOf(
        CaptionPreset("mine", "My style", "Grey words fill in white as you say them", com.dawray.edity.style.MyStyle.captions),
        CaptionPreset("punch", "Punch", "Big bold capitals, thick outline", CaptionLook(WHITE, WHITE, outline = true, uppercase = true, size = 0.078, font = "montserrat", maxWords = 3, weight = 900, stroke = 0.18)),
        CaptionPreset("punch_green", "Punch green", "Punch with the spoken word in green", CaptionLook(WHITE, "#3DDC97", outline = true, uppercase = true, size = 0.078, font = "montserrat", maxWords = 3, weight = 900, stroke = 0.18, highlight = "color")),
        CaptionPreset("one_word", "One word", "One huge word at a time", CaptionLook(WHITE, WHITE, outline = true, uppercase = true, size = 0.11, font = "anton", maxWords = 1, stroke = 0.12, animation = "pop", highlight = "none")),
        CaptionPreset("comic", "Comic", "Fun cartoon letters", CaptionLook(WHITE, "#FF5A5F", outline = true, uppercase = true, size = 0.085, font = "bangers", maxWords = 3, stroke = 0.2, letterSpacing = 0.03)),
        CaptionPreset("gamer", "Gamer", "Chunky letters, red spoken word", CaptionLook(WHITE, "#FF4D4D", outline = true, uppercase = true, size = 0.08, font = "luckiest", maxWords = 2, stroke = 0.2, highlight = "scale")),
        CaptionPreset("word_box", "Word box", "The spoken word sits in a box", CaptionLook(WHITE, WHITE, outline = false, uppercase = true, size = 0.07, font = "poppins", maxWords = 3, shadow = 0.6, highlight = "box", activeBox = "#7C4DFF")),
        CaptionPreset("podcast", "Podcast", "Calm sentence-style, easy to read", CaptionLook(WHITE, WHITE, outline = false, size = 0.055, font = "inter", maxWords = 6, lines = 2, shadow = 0.7, animation = "fade", highlight = "none")),
        CaptionPreset("karaoke", "Karaoke", "Words light up as they're said", CaptionLook("#9AA0A6", WHITE, outline = true, size = 0.065, font = "poppins", maxWords = 5, lines = 2, stroke = 0.12, animation = "none", highlight = "color")),
        CaptionPreset("bubble", "Bubble", "Dark text on a white bubble", CaptionLook("#111111", "#111111", outline = false, box = "#FFFFFF", size = 0.058, font = "lilita", maxWords = 4, shadow = 0.0, highlight = "none")),
        CaptionPreset("cinema", "Cinema", "Thin tall capitals, no outline", CaptionLook(WHITE, WHITE, outline = false, uppercase = true, size = 0.055, font = "oswald", maxWords = 5, shadow = 0.5, animation = "fade", highlight = "none", letterSpacing = 0.08)),
        CaptionPreset("elegant", "Elegant", "Serif, soft shadow", CaptionLook(WHITE, WHITE, outline = false, size = 0.06, font = "playfair", maxWords = 4, shadow = 0.6, animation = "fade", highlight = "none")),
        CaptionPreset("marker", "Marker", "Hand-drawn marker", CaptionLook(WHITE, WHITE, outline = true, size = 0.07, font = "marker", maxWords = 3, stroke = 0.12, highlight = "none")),
        CaptionPreset("typewriter", "Typewriter", "Typed one word at a time", CaptionLook(WHITE, WHITE, outline = false, size = 0.055, font = "mono", maxWords = 5, lines = 2, shadow = 0.6, animation = "word", highlight = "none")),
        CaptionPreset("neon", "Neon", "Glowing pink spoken word", CaptionLook(WHITE, "#FF7AD9", outline = false, uppercase = true, size = 0.07, font = "righteous", maxWords = 3, shadow = 1.0, highlight = "color")),
        CaptionPreset("retro", "Retro", "Bungee capitals, blue spoken word", CaptionLook(WHITE, "#4DA3FF", outline = true, uppercase = true, size = 0.068, font = "bungee", maxWords = 2, stroke = 0.14)),
        CaptionPreset("minimal", "Minimal", "Small and quiet", CaptionLook(WHITE, WHITE, outline = false, size = 0.048, font = "inter", maxWords = 6, shadow = 0.5, animation = "none", highlight = "none")),
    )

    fun caption(id: String): CaptionPreset? = captions.firstOrNull { it.id == id }

    /** The preset most like [look]: same font family feel, case, outline, size and highlight. */
    fun nearestCaption(look: CaptionLook): CaptionPreset = captions.minBy { p -> captionDistance(p.look, look) }

    fun captionDistance(a: CaptionLook, b: CaptionLook): Double {
        var d = 0.0
        if (a.font != b.font) d += if (font(a.font)?.vibe == font(b.font)?.vibe) 0.5 else 1.5
        if (a.uppercase != b.uppercase) d += 1.0
        if (a.outline != b.outline) d += 1.0
        if ((a.box == null) != (b.box == null)) d += 1.0
        d += abs(a.size - b.size) * 30
        d += abs(a.maxWords - b.maxWords) * 0.3
        if (a.highlight != b.highlight) d += 0.6
        if ((a.active == a.text) != (b.active == b.text)) d += 0.8
        if (a.animation != b.animation) d += 0.3
        return d
    }

    // ---------------- Filters ----------------

    val filters get() = ColorGrade.filters

    /** The filter whose effect on a few test colours is closest to [grade]'s. */
    fun nearestFilter(grade: Grade): com.dawray.edity.look.Filter {
        val probes = listOf(doubleArrayOf(0.85, 0.6, 0.45), doubleArrayOf(0.2, 0.3, 0.45), doubleArrayOf(0.5, 0.5, 0.5), doubleArrayOf(0.9, 0.9, 0.9), doubleArrayOf(0.1, 0.1, 0.1))
        fun sig(g: Grade) = probes.flatMap { p -> ColorGrade.apply(g, p[0], p[1], p[2]).toList() }
        val target = sig(grade)
        return ColorGrade.filters.minBy { f -> sig(Grade(filter = f.id)).zip(target).sumOf { (x, y) -> (x - y) * (x - y) } }
    }

    // ---------------- For the AI ----------------

    /** A short list of every preset id, for Edi's on-device model (keep it small: the window is ~1280 tokens). */
    fun catalog(): String = buildString {
        append("Transitions: ").append(transitions.joinToString(", ") { it.id }).append('\n')
        append("Looks: ").append(looks.joinToString(", ") { it.id }).append('\n')
        append("Filters: ").append(ColorGrade.filters.joinToString(", ") { it.id }).append('\n')
        append("Captions: ").append(captions.joinToString(", ") { it.id }).append('\n')
        append("Sound effects: ").append(sfx.joinToString(", ") { it.id }).append('\n')
        append("Fonts: ").append(fonts.joinToString(", ") { it.id })
    }
}
