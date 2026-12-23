package com.dawray.edity.style

import com.dawray.edity.look.Box
import com.dawray.edity.look.TimedWord
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.Zoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StructureTest {
    @Test fun sectionShotsSplitOpeningMiddleAndEnding() {
        // 30 s: opening 0-5 cuts every second, middle one cut every 5 s, ending none.
        val cuts = listOf(1.0, 2.0, 3.0, 4.0, 10.0, 15.0, 20.0)
        val (a, b, c) = Structure.sectionShots(cuts, 30.0)
        assertEquals(1.0, a, 1e-9)
        assertEquals(5.0, b, 1e-9)
        assertEquals(5.0, c, 1e-9)
    }

    private val white = 0xFFFFFF
    private fun line(frame: Int, y: Double, time: Double, content: String = "word $frame", font: String = "classic") =
        TextLine(frame, y, 0.05, 2, uppercase = true, text = white, accent = null, outline = false, box = null, font = font, time = time, content = content)

    @Test fun titleIsTextAtTheTopInTheOpeningOnly() {
        val lines = listOf(line(0, 0.2, 0.0, font = "bebas"), line(1, 0.2, 1.0, font = "bebas"), line(2, 0.2, 2.0, font = "bebas")) +
            (0 until 30).map { line(100 + it, 0.7, it.toDouble()) }
        val t = Structure.title(lines, captionY = 0.7, duration = 30.0)
        assertNotNull(t)
        assertEquals(0.2, t!!.y, 1e-9)
        assertEquals("bebas", t.look.font)
        assertEquals(2.33, t.to, 1e-9)
    }

    @Test fun textThatStaysAllVideoIsAWatermarkNotATitle() {
        val lines = (0 until 30).map { line(it, 0.9, it.toDouble(), content = "@me") }
        assertNull(Structure.title(lines, captionY = 0.7, duration = 30.0))
        assertNull(Structure.ending(lines, captionY = 0.7, duration = 30.0))
    }

    @Test fun endingKeepsItsWords() {
        val lines = (26..29).map { line(it, 0.5, it.toDouble(), content = "Follow  for more") }
        val e = Structure.ending(lines, captionY = 0.75, duration = 30.0)
        assertEquals("Follow for more", e!!.text)
        assertEquals(26.0, e.from, 1e-9)
    }

    private fun flat(v: Float) = FloatArray(FrameMath.SIZE * FrameMath.SIZE) { v }
    private fun withCard(v: Float): FloatArray {
        val s = FrameMath.SIZE
        return FloatArray(s * s) { i -> if (i % s >= 30 && i % s < 44 && i / s >= 4 && i / s < 16) 0.9f else v }
    }

    @Test fun cutAwaysAreFoundInATalkingVideo() {
        val face = Box(0.3, 0.3, 0.7, 0.7)
        val faces = List(10) { face } + List(3) { null } + List(10) { face }
        val thumbs = List(faces.size) { flat(0.4f) }
        val events = Structure.pictures(thumbs, faces, step = 1.0 / 3)
        assertEquals(1, events.size)
        val e = events[0].first
        assertTrue(e.full)
        assertEquals(10 / 3.0, e.t, 1e-3)
        assertEquals(1.0, e.d, 1e-3)
    }

    @Test fun cardsBesideTheFaceAreFound() {
        val face = Box(0.2, 0.4, 0.5, 0.8)
        val faces = List(12) { face }
        val thumbs = List(3) { flat(0.3f) } + List(6) { withCard(0.3f) } + List(3) { flat(0.3f) }
        val events = Structure.pictures(thumbs, faces, step = 0.5).map { it.first }
        assertEquals(1, events.size)
        assertFalse(events[0].full)
        assertEquals(1.5, events[0].t, 1e-9)
        assertEquals(3.0, events[0].d, 1e-9)
        assertTrue(events[0].box[0] > 0.55)
    }

    @Test fun picturesAreNotCuts() {
        val pics = listOf(PictureEvent(4.0, 2.0, true, listOf(0.0, 0.0, 1.0, 1.0)))
        assertEquals(listOf(10.0), Structure.cutsWithoutPictures(listOf(4.0, 6.0, 10.0), pics, 1.0 / 3))
    }

    private fun words(n: Int, every: Double) = (0 until n).map { TimedWord("w$it", it * every, it * every + every * 0.8, false, it) }

    @Test fun zoomCutsMatchThePaceAndAlternate() {
        val z = Structure.zoomCuts(words(60, 0.5), emptyList(), 30.0, Triple(2.0, 2.0, 2.0), emptyList(), scale = 1.2)
        assertTrue(z.isNotEmpty())
        assertTrue(z.all { it.ease == Zooms.CUT && it.scale <= 1.2 })
        // In, out, in…: each zoom lasts one shot and the next starts a shot after it ends.
        z.zipWithNext().forEach { (a, b) -> assertTrue(b.t >= a.t + a.d + 1.5) }
        assertEquals(2.0, z[0].t, 1e-9)
    }

    @Test fun slowStylesGetNoZoomCutsAndPunchInsAreKept() {
        assertTrue(Structure.zoomCuts(words(60, 0.5), emptyList(), 30.0, Triple(5.0, 5.0, 5.0), emptyList(), 1.1).isEmpty())
        val existing = listOf(Zoom(t = 1.5, d = 2.0, scale = 1.2))
        val z = Structure.zoomCuts(words(60, 0.5), emptyList(), 30.0, Triple(2.0, 2.0, 2.0), existing, 1.1)
        assertTrue(z.none { it.t < 3.5 && it.t + it.d > 1.5 })
    }
}
