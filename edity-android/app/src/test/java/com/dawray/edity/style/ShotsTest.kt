package com.dawray.edity.style

import com.dawray.edity.look.Box
import com.dawray.edity.plan.CaptionLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/** Reading a reference video frame by frame. */
class ShotsTest {
    private val s = FrameMath.SIZE

    /** A soft picture that drifts a little, like someone talking. */
    private fun scene(shot: Int, frame: Int) = FloatArray(s * s) { i ->
        val x = i % s + sin(frame / 9.0) * 0.4
        val y = i / s
        (0.45 + 0.3 * sin(x / (4.0 + shot) + shot * 1.7) * sin(y / (5.0 + shot * 0.7) + shot)).toFloat()
    }

    private fun card(f: FloatArray, left: Int, v: Float) = f.copyOf().also { for (y in 26 until 34) for (x in left until left + 10) it[y * s + x] = v + ((x + y) % 3) * 0.02f }

    @Test fun cutsAreFoundOnTheirFrame() {
        val frames = (0 until 150).map { scene(when { it < 40 -> 0; it < 77 -> 1; else -> 2 }, it) }
        assertEquals(listOf(1.333, 2.567), Shots.cuts(frames, frames.indices.map { it / 30.0 }))
    }

    @Test fun captionsAndCardsAreNotCuts() {
        val frames = (0 until 90).map { f -> scene(0, f).let { if (f >= 45) card(it, 10, 0.95f) else it } }
        assertTrue(Shots.cuts(frames, frames.indices.map { it / 30.0 }).isEmpty())
    }

    @Test fun cardsPopInAndMakeAGroup() {
        val frames = (0 until 150).map { f ->
            var p = scene(0, f)
            if (f >= 30) p = card(p, 9, 0.97f)
            if (f >= 60) p = card(p, 19, 0.02f)
            if (f >= 90) p = card(p, 29, 0.97f)
            p
        }
        val cards = Shots.cards(frames, frames.indices.map { it / 30.0 }, emptyList(), 0.8)
        assertEquals(3, cards.size)
        assertEquals(1.0, cards[0].t, 0.15)
        assertEquals(3, Shots.cluster(cards))
    }

    @Test fun framingComesFromTheFaceInEachShot() {
        fun face(h: Double) = Box(0.3, 0.2, 0.3 + h * 1.2, 0.2 + h)
        val faces = listOf(0.3 to face(0.30), 0.6 to face(0.30), 1.3 to face(0.36), 1.6 to face(0.36), 2.3 to null, 3.3 to face(0.30))
        assertEquals(listOf(1.0, 1.2, 1.2, 1.0), Shots.framing(listOf(1.0, 2.0, 3.0), faces, 4.0))
        assertNull(Shots.framing(listOf(1.0, 2.0, 3.0), faces.map { it.first to null }, 4.0))
    }

    @Test fun oneReferenceIsCopiedShotByShot() {
        val stats = RefStats(duration = 8.0, cuts = listOf(1.0, 2.0, 3.0), framing = listOf(1.0, 1.2, 1.02, 1.15), cluster = 3, pause = 0.1, pictures = listOf(PictureEvent(1.0, 2.0, false, listOf(0.2, 0.5, 0.2, 0.17))))
        val p = StyleLearner.combine(listOf(stats))
        assertEquals(listOf(1.0, 1.2, 1.0, 1.15), p.framing?.scales)
        assertEquals(3, p.pictures.cluster)
        assertEquals(0.1, p.maxSilence, 1e-9)
        // A video that holds one size keeps the picture still.
        assertNull(StyleLearner.combine(listOf(stats.copy(framing = listOf(1.0, 1.01, 1.0, 1.02)))).framing)
    }

    @Test fun wordsThatFillInAreSeen() {
        val white = 0xFFFFFFFF.toInt()
        val grey = 0xFF9A9A9A.toInt()
        assertNotNull(CaptionReader.waiting(listOf(white, grey, grey)))
        assertNull(CaptionReader.waiting(listOf(white, white)))
        assertNull(CaptionReader.waiting(listOf(grey, white, white)))
        assertNull(CaptionReader.waiting(listOf(white, 0xFFFF3030.toInt())))
        val lines = (0 until 12).map { k ->
            TextLine(k, 0.75, 0.05, 1 + k % 3, false, white, null, false, null, time = k / 3.0, content = listOf("Pray", "your five", "times daily salah.")[k % 3], waiting = if (k % 2 == 0 && k % 3 > 0) grey else null)
        }
        val look: CaptionLook = CaptionReader.look(lines)
        assertEquals("fill", look.highlight)
        assertEquals(look.text, look.active)
        assertEquals(3, look.maxWords)
        assertTrue(look.phrases && look.keepStops)
    }
}
