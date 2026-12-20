package com.dawray.edity.extras

import com.dawray.edity.audio.BeatGrid
import com.dawray.edity.audio.Beats
import com.dawray.edity.audio.Sfx
import com.dawray.edity.data.StylePreset
import com.dawray.edity.look.Box
import com.dawray.edity.look.Layout
import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Music
import com.dawray.edity.plan.Overlay
import com.dawray.edity.plan.SfxCue
import kotlin.math.abs

/** A photo that was found and downloaded for a pick. */
data class FetchedPhoto(val pick: PhotoPick, val url: String, val file: String, val credit: String, val creditUrl: String)

/**
 * Phase 4 "Extras": music (with beat-matched start), photos and sound effects
 * added to a plan. Pure Kotlin; downloading and decoding happen elsewhere.
 */
object ExtrasBuilder {
    fun apply(
        plan: EditPlan,
        style: StylePreset,
        track: TrackInfo?,
        photos: List<FetchedPhoto>,
        /** Faces in output-frame fractions, for photo placement. */
        faces: List<Box>,
        /** Where photos go (box and caption line) when the owner's style says; null finds a spot. */
        spot: Pair<Box, Double>? = null,
        showFor: Double = Photos.SHOW_FOR,
        /** Full-screen cut-aways instead of cards. */
        full: Boolean = false,
        /** Sound effects as the owner's references use them; null uses Edity's own habits. */
        sfxStyle: com.dawray.edity.style.SfxStyle? = null,
    ): EditPlan {
        val timeline = Timeline(plan)
        val duration = timeline.duration
        val cuts = timeline.segmentStarts.drop(1)

        // Music: start where the most cuts land on beats; beats then live on the video timeline.
        val music = track?.let { t ->
            val grid = BeatGrid(t.bpm, t.firstBeat)
            val offset = Beats.bestOffset(grid, cuts, preferredStart = 0.0)
            val beats = grid.beats(offset, offset + duration).map { round(it - offset) }
            Music(
                uri = t.uri,
                name = t.name,
                offset = round(offset),
                bpm = round(t.bpm),
                mood = t.mood,
                gainDb = round((-14.0 + style.musicDb) - t.lufs).coerceIn(-40.0, 12.0),
                duckDb = -8.0,
                beats = beats,
            )
        }
        val beats = music?.beats.orEmpty()

        // Photos pop on their word, nudged onto the beat when one is close.
        val hookBox = plan.hook?.let { Layout.hookBox(it.top) }
        val place = spot ?: Photos.place(faces, hookBox)
        val overlays = if (place == null) emptyList() else photos.map { p ->
            val (box, captionY) = place
            val t = Beats.snap(p.pick.word.start, beats)
            Overlay(
                url = p.url,
                file = p.file,
                t = round(t),
                d = minOf(showFor, duration - t),
                box = listOf(box.left, box.top, box.width, box.height).map(::round),
                captionY = round(captionY),
                credit = p.credit,
                creditUrl = p.creditUrl,
                full = full,
            )
        }

        // Zooms land on the beat too, when one is close.
        val zooms = plan.zooms.map { it.copy(t = round(Beats.snap(it.t, beats))) }

        val sfx = if (sfxStyle != null && sfxStyle.learned) learnedSfx(plan, zooms, overlays, cuts, sfxStyle) else {
            // Edity's own habits: whoosh into each zoom, pop on each photo and on key words.
            val cues = mutableListOf<SfxCue>()
            zooms.forEach { cues += SfxCue(Sfx.WHOOSH, round((it.t - 0.12).coerceAtLeast(0.0))) }
            overlays.forEach { cues += SfxCue(Sfx.POP, it.t) }
            // Each transition plays its own sound from the preset library, unless a whoosh is already there.
            com.dawray.edity.presets.AutoPresets.transitionSounds(plan.transitions).forEach { cue ->
                if (cues.none { abs(it.t - cue.t) < 0.25 }) cues += cue
            }
            val hookEnd = plan.hook?.end ?: 0.0
            timeline.words().filter { it.emphasis && it.start >= hookEnd }.forEach { w ->
                val busy = cues.any { abs(it.t - w.start) < 1.5 }
                if (!busy) cues += SfxCue(Sfx.POP, round(w.start))
            }
            cues
        }

        return plan.copy(
            zooms = zooms,
            overlays = overlays,
            music = music,
            sfx = sfx.sortedBy { it.t },
        )
    }

    /**
     * Sound effects on the same moments, as often and of the same kind as in
     * the owner's references: a moment type used half the time gets one on
     * every other such moment.
     */
    fun learnedSfx(
        plan: EditPlan,
        zooms: List<com.dawray.edity.plan.Zoom>,
        overlays: List<Overlay>,
        cuts: List<Double>,
        style: com.dawray.edity.style.SfxStyle,
    ): List<SfxCue> {
        val fancy = plan.transitions.map { it.t }
        val moments = mutableListOf<Pair<Double, String>>()
        cuts.filter { c -> fancy.none { abs(it - c) < 0.05 } }.forEach { moments += it to "cut" }
        plan.transitions.forEach { moments += it.t to "transition" }
        // Jump-zoom cuts stand in for cuts; smooth punch-ins are zooms.
        zooms.forEach { moments += it.t to if (it.ease == com.dawray.edity.look.Zooms.CUT) "cut" else "zoom" }
        overlays.forEach { moments += it.t to "picture" }
        plan.layers.filter { it.id.startsWith("popup") }.forEach { moments += it.start to "popup" }
        val owed = mutableMapOf<String, Double>()
        val out = mutableListOf<SfxCue>()
        for ((t, on) in moments.sortedBy { it.first }) {
            val rate = style.rate[on] ?: continue
            val due = (owed[on] ?: 0.0) + rate
            if (due >= 1.0 - 1e-9 && out.none { abs(it.t - t) < 0.3 }) {
                owed[on] = due - 1.0
                // A transition plays its own sound from the preset library; the rest sound like the references.
                val own = if (on == "transition") plan.transitions.firstOrNull { abs(it.t - t) < 0.05 }
                    ?.let { com.dawray.edity.presets.AutoPresets.transitionSounds(listOf(it)).firstOrNull()?.file } else null
                val sound = own ?: when (style.sound[on]) {
                    "whoosh" -> Sfx.WHOOSH
                    "swipe" -> "swipe"
                    else -> Sfx.POP
                }
                // A whoosh leads into its moment; pops land on it.
                val lead = if (sound == Sfx.POP) 0.0 else 0.12
                out += SfxCue(sound, round((t - lead).coerceAtLeast(0.0)))
            } else {
                owed[on] = due
            }
        }
        return out.sortedBy { it.t }
    }

    /** Speech on the output timeline, for ducking. */
    fun speech(plan: EditPlan): List<Pair<Double, Double>> = Timeline(plan).words().map { it.start to it.end }

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
