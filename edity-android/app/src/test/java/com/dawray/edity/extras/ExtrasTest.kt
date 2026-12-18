package com.dawray.edity.extras

import com.dawray.edity.audio.Bed
import com.dawray.edity.audio.BeatGrid
import com.dawray.edity.audio.Beats
import com.dawray.edity.audio.Loudness
import com.dawray.edity.audio.Sfx
import com.dawray.edity.data.presetById
import com.dawray.edity.look.Box
import com.dawray.edity.look.Layout
import com.dawray.edity.look.TimedWord
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Hook
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.SfxCue
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import com.dawray.edity.plan.Zoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class ExtrasTest {
    /** A drum-like click track: a short decaying burst on every beat, plus a quiet pad. */
    private fun clicks(bpm: Double, seconds: Double, rate: Int, first: Double): FloatArray {
        val period = 60 / bpm
        return FloatArray((seconds * rate).toInt()) { i ->
            val t = i.toDouble() / rate
            val since = ((t - first) % period + period) % period
            val click = if (t >= first) exp(-since * 40) * sin(2 * PI * 150 * since) else 0.0
            (0.6 * click + 0.02 * sin(2 * PI * 220 * t)).toFloat()
        }
    }

    @Test fun detectsTempoAndBeats() {
        for (bpm in listOf(90.0, 120.0, 140.0)) {
            val grid = Beats.detect(clicks(bpm, 30.0, 11_025, first = 0.25), 11_025)
            assertEquals("tempo for $bpm", bpm, grid.bpm, 1.5)
            // Beats line up with the clicks (within 30 ms), modulo one period.
            val period = 60 / bpm
            val err = abs(((grid.firstBeat - 0.25) % period + period) % period).let { minOf(it, period - it) }
            assertTrue("phase off by $err at $bpm", err < 0.03)
        }
    }

    @Test fun offsetPutsCutsOnBeats() {
        val grid = BeatGrid(120.0, 0.1) // a beat every 0.5 s
        val cuts = listOf(1.3, 2.8, 4.3)
        val off = Beats.bestOffset(grid, cuts, 0.0)
        cuts.forEach { c ->
            val r = ((off + c - 0.1) % 0.5 + 0.5) % 0.5
            assertTrue(minOf(r, 0.5 - r) < 0.011)
        }
        assertEquals(2.0, Beats.snap(2.08, listOf(1.5, 2.0, 2.5)), 1e-9)
        assertEquals(2.3, Beats.snap(2.3, listOf(1.5, 2.0, 2.5)), 1e-9)
    }

    @Test fun moodFromNameOrTempo() {
        assertEquals("calm", MusicPick.mood("Lofi Study Beat.mp3", 128.0))
        assertEquals("energetic", MusicPick.mood("track01.mp3", 140.0))
        assertEquals("calm", MusicPick.mood("track02.mp3", 85.0))
        assertEquals("upbeat", MusicPick.mood("track03.mp3", 110.0))
        val tracks = listOf(
            TrackInfo("a", "a", 1, 85.0, 0.0, -14.0, "calm"),
            TrackInfo("b", "b", 1, 140.0, 0.0, -14.0, "energetic"),
            TrackInfo("c", "c", 1, 141.0, 0.0, -14.0, "energetic"),
        )
        assertEquals("calm", MusicPick.choose(tracks, "calm", 5)!!.mood)
        assertEquals("energetic", MusicPick.choose(tracks, "upbeat", 5)!!.mood) // nearest mood when none match
        assertEquals(MusicPick.choose(tracks, "energetic", 9), MusicPick.choose(tracks, "energetic", 9)) // same project, same track
    }

    @Test fun twoToFourPhotoMomentsPerMinute() {
        assertEquals(3, Photos.target(60.0, 3.0))
        assertEquals(2, Photos.target(60.0, 1.0)) // clamped to the PRD's 2..4
        assertEquals(4, Photos.target(60.0, 9.0))
        assertEquals(0, Photos.target(4.0, 3.0))
        val words = (0 until 150).map { TimedWord("laptop$it", it * 0.4, it * 0.4 + 0.3, false, it) }
        val picked = Photos.spread(Photos.candidates(words), 3, 60.0, skipBefore = 3.0)
        assertEquals(3, picked.size)
        assertTrue(picked.all { it.word.start >= 3.0 })
        picked.zipWithNext().forEach { (a, b) -> assertTrue(b.word.start - a.word.start >= 4.0) }
        assertTrue(Photos.candidates(listOf(TimedWord("really", 0.0, 1.0, false, 0), TimedWord("the", 0.0, 1.0, false, 1))).isEmpty())
    }

    @Test fun photosStayInSafeZoneOffFaceAndHookWithCaptionsMovedClear() {
        val faces = listOf(Box(0.3, 0.25, 0.7, 0.5))
        val hook = Layout.hookBox(0.15)
        val (box, captionY) = Photos.place(faces, hook)!!
        assertTrue(box.inside(Layout.SAFE))
        assertFalse(box.overlaps(faces[0]))
        assertFalse(box.overlaps(hook))
        val caption = Layout.captionBox(captionY)
        assertTrue(caption.inside(Layout.SAFE))
        assertFalse(caption.overlaps(box))
        assertFalse(caption.overlaps(faces[0]))
        assertTrue("photo is a decent size", box.height >= 0.12)
    }

    @Test fun musicDucksUnderSpeech() {
        val speech = Bed.speechSpans(listOf(1.0 to 1.3, 1.4 to 1.8, 5.0 to 6.0))
        assertEquals(listOf(1.0 to 1.8, 5.0 to 6.0), speech)
        val quiet = Bed.musicGain(1.5, speech, -18.0, -8.0)
        val open = Bed.musicGain(3.0, speech, -18.0, -8.0)
        assertEquals(-26.0, 20 * kotlin.math.log10(quiet), 1e-6)
        assertEquals(-18.0, 20 * kotlin.math.log10(open), 1e-6)
        val ramp = Bed.musicGain(0.92, speech, -18.0, -8.0)
        assertTrue(ramp < open && ramp > quiet)
    }

    @Test fun bedMixesMusicAndEffectsAtTheRightTimes() {
        val rate = Bed.RATE
        val music = FloatArray(rate * 2) { (0.5 * sin(2 * PI * 440 * it / rate)).toFloat() } // 2 s, will loop
        val bed = Bed.mix(
            duration = 5.0, music = music, musicOffset = 0.5, musicGainDb = -6.0, duckDb = -8.0,
            speech = emptyList(), sfx = listOf(SfxCue(Sfx.POP, 3.0)), sfxGainDb = 0.0,
        )
        assertEquals(5 * rate, bed.size)
        assertTrue(bed.all { abs(it) <= 0.98f })
        // The pop adds energy right at 3.0 s.
        fun rms(from: Double, to: Double) = Loudness.noiseFloorDb(bed.copyOfRange((from * rate).toInt(), (to * rate).toInt()), rate)
        assertTrue(rms(3.0, 3.05) > rms(2.5, 2.55) + 3)
        val wav = ByteArrayOutputStream().also { Bed.writeWav(it, bed) }.toByteArray()
        assertEquals(44 + bed.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
    }

    @Test fun fullExtrasFromOneTap() {
        val words = (0 until 60).map { i -> Word("a", 0.5 + i * 0.4, 0.3, if (i % 10 == 5) "Computer!" else "word$i", emphasis = i % 10 == 5) }
        val plan = EditPlan(
            styleId = "dan-martell",
            sources = listOf(Source("a", "u", 26.0)),
            segments = listOf(Segment("a", 0.4, 10.0), Segment("a", 10.5, 25.0)),
            words = words,
            hook = Hook("This is the hook", top = 0.15),
            zooms = listOf(Zoom(5.03, 1.2, 1.2)),
        )
        val track = TrackInfo("content://song", "Upbeat Vlog.mp3", 1, 120.0, 0.2, -10.0, "upbeat")
        val tw = com.dawray.edity.look.Timeline(plan).words()
        val photo = FetchedPhoto(PhotoPick(tw.first { it.start > 8 }, "computer"), "https://images.unsplash.com/x", "photo1.jpg", "Jane Doe", "https://unsplash.com/@jane")
        val out = ExtrasBuilder.apply(plan, presetById("dan-martell"), track, listOf(photo), listOf(Box(0.3, 0.25, 0.7, 0.5)))

        val music = assertNotNull(out.music).let { out.music!! }
        assertEquals(-14.0 - 12.0 - (-10.0), music.gainDb, 1e-9) // sits 12 dB under the speech
        assertTrue(music.beats.zipWithNext().all { (a, b) -> abs(b - a - 0.5) < 1e-6 })
        // The one cut (at 9.6 s) lands on a beat.
        assertTrue(music.beats.any { abs(it - 9.6) < 0.011 })
        // Photo, zoom and pops snapped to beats when close.
        val o = out.overlays.single()
        assertTrue(music.beats.any { abs(it - o.t) < 1e-6 } || music.beats.none { abs(it - photo.pick.word.start) <= 0.12 })
        assertEquals("Jane Doe", o.credit)
        assertTrue(out.sfx.any { it.file == Sfx.WHOOSH && abs(it.t - (out.zooms.single().t - 0.12)) < 1e-6 })
        assertTrue(out.sfx.any { it.file == Sfx.POP && it.t == o.t })
        assertEquals(out, EditPlan.fromJson(out.toJson()))
    }
}
