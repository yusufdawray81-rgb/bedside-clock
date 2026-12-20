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

        // Sound effects: whoosh into each zoom, pop on each photo and on key words.
        val sfx = mutableListOf<SfxCue>()
        zooms.forEach { sfx += SfxCue(Sfx.WHOOSH, round((it.t - 0.12).coerceAtLeast(0.0))) }
        overlays.forEach { sfx += SfxCue(Sfx.POP, it.t) }
        // Each transition plays its own sound from the preset library, unless a whoosh is already there.
        com.dawray.edity.presets.AutoPresets.transitionSounds(plan.transitions).forEach { cue ->
            if (sfx.none { abs(it.t - cue.t) < 0.25 }) sfx += cue
        }
        val hookEnd = plan.hook?.end ?: 0.0
        timeline.words().filter { it.emphasis && it.start >= hookEnd }.forEach { w ->
            val busy = sfx.any { abs(it.t - w.start) < 1.5 }
            if (!busy) sfx += SfxCue(Sfx.POP, round(w.start))
        }

        return plan.copy(
            zooms = zooms,
            overlays = overlays,
            music = music,
            sfx = sfx.sortedBy { it.t },
        )
    }

    /** Speech on the output timeline, for ducking. */
    fun speech(plan: EditPlan): List<Pair<Double, Double>> = Timeline(plan).words().map { it.start to it.end }

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
