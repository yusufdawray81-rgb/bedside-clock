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
    private fun stats(shot: Double, zooms: Double, caption: CaptionLook?, pictures: List<PictureEvent> = emptyList()) = RefStats(
        duration = 30.0,
        cuts = generateSequence(shot) { it + shot }.takeWhile { it < 30.0 }.toList(),
        zoomsPerMinute = zooms, zoomScale = 1.15, caption = caption, captionY = 0.7,
        pictures = pictures, saturation = 0.4, brightness = 0.5, warmth = 0.05,
    )

    private val white = CaptionLook(text = "#FFFFFF", active = "#FFFFFF", uppercase = true, size = 0.08, maxWords = 2, font = "montserrat")

    @Test fun combineTakesMediansAndCommonLook() {
        val p = StyleLearner.combine(listOf(stats(1.5, 12.0, white), stats(2.5, 6.0, white), stats(1.8, 10.0, null)))
        assertEquals(3, p.references)
        assertEquals(1.8, p.shotLength, 0.05)
        assertEquals(10.0, p.zoomsPerMinute, 1e-9)
        assertEquals(white, p.caption)
        assertEquals("fast", p.pace)
        assertEquals(0.25, p.maxSilence, 1e-9)
        assertEquals("energetic", p.mood)
        assertTrue(p.feel, p.feel.startsWith("Energetic: cuts about every"))
        assertTrue(p.feel, p.feel.contains("Montserrat"))
        assertTrue(p.feel, p.feel.contains("no pictures"))
    }

    @Test fun noCaptionsInMostVideosMeansNoLearnedLook() {
        val p = StyleLearner.combine(listOf(stats(3.0, 0.0, null), stats(3.0, 0.0, white), stats(3.0, 0.0, null)))
        assertNull(p.caption)
        assertNull(p.title)
        assertTrue(p.preset().zoomEvery > 1000)
    }

    @Test fun titleAndEndingNeedHalfTheVideos() {
        val look = CaptionLook(text = "#FFFFFF", active = "#FFFFFF", font = "bebas")
        val withTitle = stats(3.0, 5.0, white).copy(
            title = TextBlock("", look, 0.2, 0.0, 2.5),
            ending = TextBlock("Follow for more", look, 0.5, 27.0, 30.0),
        )
        val p = StyleLearner.combine(listOf(withTitle, withTitle, stats(3.0, 5.0, white)))
        assertNotNull(p.title)
        assertEquals("bebas", p.title!!.look.font)
        assertEquals(2.5, p.title!!.seconds, 1e-9)
        assertEquals("Follow for more", p.ending!!.text)
        assertEquals(3.0, p.ending!!.seconds, 1e-9)
        assertTrue(p.feel.contains("ends with \"Follow for more\""))
    }

    @Test fun picturesAreLearned() {
        val full = PictureEvent(t = 6.0, d = 2.0, full = true, box = listOf(0.0, 0.0, 1.0, 1.0), labels = listOf("Food"))
        val p = StyleLearner.combine(listOf(stats(3.0, 5.0, white, listOf(full, full.copy(t = 15.0))), stats(3.0, 5.0, white, listOf(full))))
        assertTrue(p.pictures.full)
        assertEquals(2.0, p.pictures.seconds, 1e-9)
        assertFalse(p.pictures.inIntro)
        assertEquals(listOf("Food"), p.pictures.labels)
        assertEquals(3.0, p.pictures.perMinute, 1e-9)
        assertTrue(p.feel.contains("full-screen pictures"))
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
