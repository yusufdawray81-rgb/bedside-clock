package com.dawray.edity.style

import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Hook
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleApplyTest {
    private val plan = EditPlan(
        sources = listOf(Source("c1", "a", 30.0)),
        segments = listOf(Segment("c1", 0.0, 30.0)),
        words = (0 until 60).map { Word("c1", it * 0.5, 0.4, "w$it") },
        hook = Hook("Big news"),
    )
    private val look = CaptionLook(text = "#FFFFFF", active = "#FFFFFF", font = "anton", uppercase = true)

    @Test fun usesTheLearnedLookTitleAndEnding() {
        val profile = StyleProfile(
            references = 3, caption = look, captionY = 0.6,
            introShot = 1.5, middleShot = 2.5, outroShot = 3.0,
            title = TextStyle(look.copy(font = "bebas"), 0.25, 2.0),
            ending = TextStyle(look, 0.5, 3.0, "Follow for more"),
        )
        val out = StyleApply.apply(plan, profile, eyes = 0.5 to 0.35)
        assertEquals(look, out.captions!!.look)
        assertEquals(0.6, out.captions!!.y, 1e-9)
        assertEquals("bebas", out.hook!!.look!!.font)
        assertEquals(2.0, out.hook!!.end, 1e-9)
        val ending = out.layers.single { it.id == "ending" }
        assertEquals("FOLLOW FOR MORE", ending.text)
        assertEquals(27.0, ending.start, 1e-9)
        assertTrue(out.zooms.isNotEmpty())
    }

    @Test fun noTitleInTheOwnersVideosMeansNoTitle() {
        val out = StyleApply.apply(plan, StyleProfile(references = 2, title = null), null)
        assertNull(out.hook)
        assertTrue(out.layers.none { it.id == "ending" })
    }
}
