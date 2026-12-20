package com.dawray.edity.edit

import com.dawray.edity.plan.CleanCut
import com.dawray.edity.plan.Hook
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import com.dawray.edity.plan.Zoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionsTest {
    private val words = listOf("So", "um", "here's", "the", "trick.").mapIndexed { i, t -> Word("c1", 1.0 + i * 0.5, 0.3, t) }
    private val plan = CleanCut.plan("x", listOf(Source("c1", "u", 6.0)), words)
        .let { it.copy(hook = Hook("Here's the trick", source = "edi"), zooms = listOf(Zoom(1.2, 1.0, 1.2))) }

    @Test fun listsWhatTheAiDidWithReasons() {
        val list = Decisions.list(plan)
        assertTrue(list.any { it is Decisions.Title })
        assertTrue(list.any { it is Decisions.ZoomAt })
        val um = list.filterIsInstance<Decisions.CutWords>().single()
        assertEquals(listOf(1), um.indices)
        assertTrue(um.why.contains("filler"))
    }

    @Test fun puttingAWordBackPlaysItAgain() {
        val um = Decisions.list(plan).filterIsInstance<Decisions.CutWords>().single()
        val back = Decisions.undo(plan, um)
        assertNull(back.words[1].cut)
        assertTrue(ScriptOps.words(back).any { it.text == "um" })
        assertTrue(back.duration > plan.duration)
        // The zoom after the word moved with the footage.
        assertTrue(back.zooms.first().t > plan.zooms.first().t)
    }

    @Test fun undoOnlyTouchesThatOneThing() {
        val noZoom = Decisions.undo(plan, Decisions.list(plan).first { it is Decisions.ZoomAt })
        assertTrue(noZoom.zooms.isEmpty())
        assertEquals(plan.hook, noZoom.hook)
        assertEquals(plan.segments, noZoom.segments)
    }
}
