package com.dawray.edity.style

import com.dawray.edity.look.TimedWord
import com.dawray.edity.plan.CaptionLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class MomentsTest {
    private val s = FrameMath.SIZE

    /** A frame with vertical and horizontal stripes, shifted by [dx], at brightness [level]. */
    private fun scene(seed: Int, dx: Int = 0, level: Float = 0.5f) = FloatArray(s * s) { i ->
        val x = i % s + dx; val y = i / s
        (level + 0.25f * sin((x + seed * 7) * 0.7).toFloat() * sin((y + seed * 3) * 0.5).toFloat()).coerceIn(0f, 1f)
    }

    private fun flat(v: Float) = FloatArray(s * s) { v }

    @Test fun hardCut() {
        val frames = List(5) { scene(1) } + List(5) { scene(9) }
        assertEquals("cut", Moments.transition(frames, 0.04).first)
    }

    @Test fun flashAndDip() {
        val flash = List(4) { scene(1) } + listOf(flat(0.97f), flat(0.95f)) + List(4) { scene(9) }
        assertEquals("flash", Moments.transition(flash, 0.04).first)
        val dip = List(4) { scene(1) } + listOf(flat(0.02f), flat(0.01f)) + List(4) { scene(9) }
        assertEquals("dip_black", Moments.transition(dip, 0.04).first)
    }

    @Test fun dissolveBlends() {
        val a = scene(1); val b = scene(9)
        val frames = (0..9).map { k -> val m = (k / 9f); FloatArray(s * s) { a[it] * (1 - m) + b[it] * m } }
        assertEquals("dissolve", Moments.transition(frames, 0.04).first)
    }

    @Test fun whipIsSmearedSideways() {
        // A middle frame blurred sideways only.
        val a = scene(1)
        val blurred = FloatArray(s * s) { i -> val y = i / s; (0 until s).map { a[y * s + it] }.average().toFloat() }
        val frames = List(4) { scene(1) } + listOf(blurred) + List(4) { scene(9) }
        assertTrue(Moments.transition(frames, 0.04).first.startsWith("whip"))
    }

    @Test fun findsTheShiftDirection() {
        // Content that moves left reads as negative.
        val rnd = java.util.Random(4)
        val wide = FloatArray(s * (s + 20)) { rnd.nextFloat() }
        fun at(off: Int) = FloatArray(s * s) { i -> wide[(i / s) * (s + 20) + i % s + off] }
        assertEquals(-3, Moments.shift(at(10), at(13)))
        assertEquals(3, Moments.shift(at(10), at(7)))
    }

    private fun line(frame: Int, time: Double, content: String, y: Double) =
        TextLine(frame, y, 0.05, content.split(" ").size, uppercase = true, text = -1, accent = null, outline = true, box = null, time = time, content = content)

    @Test fun popupsAreMidVideoTextThatComesAndGoes() {
        val lines = mutableListOf<TextLine>()
        for (f in 0 until 90) {
            val t = f / 3.0
            lines += line(f, t, "@myname", 0.05) // watermark, all video
            lines += line(f, t, "caption $f", 0.7)
            if (f in 30..33) lines += line(f, t, "\$10K", 0.35)
        }
        val ups = Moments.popups(lines, captionY = 0.7, duration = 30.0, titleEnd = 3.0, endingStart = 27.0)
        assertEquals(1, ups.size)
        assertEquals("\$10K", ups[0].text)
        assertEquals(10.0, ups[0].t, 1e-6)
        assertEquals(0.35, ups[0].y, 1e-6)
    }

    @Test fun hearsAWhooshButNotSpeech() {
        val rate = 8000
        val samples = FloatArray(rate * 3) { i ->
            val t = i.toDouble() / rate
            // Speech-like low hum all the way, plus a hissy burst at 1.5 s lasting 0.3 s.
            val hum = 0.3 * sin(2 * Math.PI * 150 * t)
            val hiss = if (t in 1.4..1.7) (if (i % 2 == 0) 0.4 else -0.4) else 0.0
            (hum + hiss).toFloat()
        }
        val env = Moments.envelope(samples, rate)
        val normal = Moments.normalHigh(env)
        assertEquals("whoosh", Moments.sfxAt(env, 1.6, normal))
        assertNull(Moments.sfxAt(env, 0.6, normal))
    }

    @Test fun transitionsSpreadLikeTheReferences() {
        val cuts = (1..9).map { it * 2.0 }
        val out = StyleApply.transitions(cuts, TransitionStyle(mapOf("whip_left" to 1.0 / 3), 0.25))
        assertEquals(3, out.size)
        assertTrue(out.all { it.kind == "whip_left" && it.d == 0.25 })
        assertTrue(StyleApply.transitions(cuts, TransitionStyle()).isEmpty())
    }

    @Test fun popupsPickLoudWordsAwayFromCaptions() {
        val words = (0 until 60).map { i -> TimedWord(if (i % 10 == 5) "million" else "so", i * 0.5, i * 0.5 + 0.4, emphasis = i % 10 == 5, index = i) }
        val style = PopupStyle(perMinute = 4.0, look = CaptionLook(uppercase = true), y = 0.66, seconds = 1.0)
        val layers = StyleApply.popups(words, style, duration = 30.0, from = 3.0, to = 28.0, captionY = 0.66)
        assertEquals(2, layers.size)
        assertTrue(layers.all { it.text == "MILLION" })
        assertTrue(layers.all { kotlin.math.abs(it.y - 0.66) >= 0.1 })
    }

    @Test fun learnsSfxRatesAndSounds() {
        val stats = listOf(
            RefStats(duration = 30.0, cuts = listOf(2.0, 4.0, 6.0, 8.0), zooms = listOf(10.0, 12.0), heard = true,
                sfx = listOf(SfxEvent(2.0, "cut", "whoosh"), SfxEvent(6.0, "cut", "whoosh"), SfxEvent(10.0, "zoom", "pop"))),
        )
        val sfx = StyleLearner.sfx(stats)
        assertTrue(sfx.learned)
        assertEquals(0.5, sfx.rate["cut"]!!, 1e-9)
        assertEquals(0.5, sfx.rate["zoom"]!!, 1e-9)
        assertEquals("whoosh", sfx.sound["cut"])
        // Nothing heard: Edity's own habits stay.
        assertTrue(!StyleLearner.sfx(listOf(stats[0].copy(heard = false))).learned)
    }

    @Test fun seesLetterboxBars() {
        val barred = List(10) { FloatArray(s * s) { i -> val y = i / s; if (y < 5 || y >= s - 5) 0f else 0.5f } }
        assertEquals(listOf("letterbox"), Moments.filmLooks(barred))
        assertTrue(Moments.filmLooks(List(10) { scene(it) }).isEmpty())
    }

    @Test fun transitionKindsAreLibraryIds() {
        val stats = listOf(RefStats(duration = 30.0, transitions = listOf(TransitionEvent(2.0, "dissolve", 0.3), TransitionEvent(4.0, "cut"), TransitionEvent(6.0, "whip_left", 0.2))))
        val t = StyleLearner.transitions(stats)
        assertTrue(t.share.keys.all { com.dawray.edity.presets.PresetLibrary.transitions.any { p -> p.id == it } })
        assertEquals(1.0 / 3, t.share["dissolve"]!!, 1e-3)
    }

    @Test fun fontCandidatesComeFromTheLibrary() {
        assertTrue("bangers" in FontMatch.candidates && "montserrat" in FontMatch.candidates)
        FontMatch.candidates.forEach { assertTrue(FontMatch.names.containsKey(it)) }
    }
}
