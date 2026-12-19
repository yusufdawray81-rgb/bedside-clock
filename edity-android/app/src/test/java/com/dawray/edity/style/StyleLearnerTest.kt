package com.dawray.edity.style

import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.Captions
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Zoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleLearnerTest {
    private fun stats(shot: Double, zooms: Double, caption: CaptionLook?, music: Double?, bpm: Double? = 110.0) = RefStats(
        duration = 30.0, shotLength = shot, zoomsPerMinute = zooms, zoomScale = 1.15, caption = caption, captionY = 0.7,
        musicDb = music, bpm = bpm, saturation = 0.4, brightness = 0.5, warmth = 0.05,
    )

    private val yellow = CaptionLook(text = "#FFFFFF", active = "#FFE14D", uppercase = true, size = 0.08, maxWords = 2)

    @Test fun combineTakesMediansAndCommonLook() {
        val p = StyleLearner.combine(listOf(stats(1.5, 12.0, yellow, -14.0), stats(2.5, 6.0, yellow, -10.0), stats(1.8, 10.0, null, null)))
        assertEquals(3, p.references)
        assertEquals(1.8, p.shotLength, 1e-9)
        assertEquals(10.0, p.zoomsPerMinute, 1e-9)
        assertEquals(yellow, p.caption)
        assertTrue(p.music)
        assertEquals(-12.0, p.musicDb, 1e-9)
        assertEquals("fast", p.pace)
        assertEquals(0.25, p.maxSilence, 1e-9)
        assertTrue(p.feel.startsWith("Fast cuts"))
    }

    @Test fun noCaptionsInMostVideosMeansNoLearnedLook() {
        val p = StyleLearner.combine(listOf(stats(3.0, 0.0, null, null), stats(3.0, 0.0, yellow, null), stats(3.0, 0.0, null, null)))
        assertNull(p.caption)
        assertFalse(p.music)
        assertTrue(p.preset().zoomEvery > 1000)
    }

    private fun plan(zooms: Int, captions: Captions? = Captions()) = EditPlan(
        sources = listOf(Source("c1", "a", 60.0)),
        segments = listOf(Segment("c1", 0.0, 60.0)),
        captions = captions,
        zooms = (0 until zooms).map { Zoom(t = it * 5.0, d = 1.0, scale = 1.2) },
    )

    @Test fun removingZoomsLowersTheRate() {
        val before = StyleProfile(zoomsPerMinute = 10.0, feel = "x")
        val after = StyleLearner.learnFromFix(before, plan(10), plan(4))
        assertEquals(10.0 + (4.0 - 10.0) * StyleLearner.FIX_WEIGHT, after.zoomsPerMinute, 1e-6)
        assertEquals(1, after.fixes)
        assertEquals("removed 6 zooms", after.notes.last())
    }

    @Test fun changingCaptionLookAndPositionIsRemembered() {
        val after = StyleLearner.learnFromFix(StyleProfile(), plan(0), plan(0, Captions(preset = "loud", y = 0.5)))
        assertNotNull(after.caption)
        assertTrue(after.caption!!.uppercase)
        assertEquals(0.5, after.captionY, 1e-9)
        assertTrue(after.notes.contains("moved captions up"))
    }

    @Test fun nothingChangedLearnsNothing() {
        val p = StyleProfile(fixes = 2)
        assertSame(p, StyleLearner.learnFromFix(p, plan(3), plan(3)))
    }

    @Test fun notesAreCapped() {
        var p = StyleProfile()
        repeat(12) { i -> p = StyleLearner.learnFromFix(p, plan(10), plan(i % 3)) }
        assertTrue(p.notes.size <= StyleLearner.MAX_NOTES)
    }

    @Test fun colourNames() {
        assertEquals("white", StyleLearner.colourName("#FFFFFF"))
        assertEquals("gold", StyleLearner.colourName("#F5B82E"))
        assertEquals("yellow", StyleLearner.colourName("#FFE14D"))
        assertEquals("black", StyleLearner.colourName("#101010"))
    }
}
