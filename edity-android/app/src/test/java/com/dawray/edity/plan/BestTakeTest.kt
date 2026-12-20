package com.dawray.edity.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BestTakeTest {
    private fun say(src: String, text: String, start: Double): List<Word> =
        text.split(" ").mapIndexed { i, t -> Word(src, start + i * 0.4, 0.3, t) }

    @Test fun keepsTheCleanestTakeNotJustTheLast() {
        val good = say("c1", "This is the one thing that changed my life.", 0.0)
        val messy = say("c1", "This is um the one thing uh that changed my", 6.0)
        val plan = CleanCut.plan("x", listOf(Source("c1", "u", 20.0)), good + messy)
        val kept = plan.words.filter { it.cut == null }.joinToString(" ") { it.text }
        assertEquals("This is the one thing that changed my life.", kept)
    }

    @Test fun threeTakesKeepOnlyTheBest() {
        val a = say("c1", "Here are three tips for better sleep.", 0.0)
        val b = say("c1", "Here are three tips for", 5.0)
        val c = say("c1", "Here are three tips for better sleep.", 9.0)
        val plan = CleanCut.plan("x", listOf(Source("c1", "u", 20.0)), a + b + c)
        // Equal best takes: the last one wins.
        assertTrue(plan.words.filter { it.t >= 9.0 }.all { it.cut == null })
        assertTrue(plan.words.filter { it.t < 9.0 }.all { it.cut == "retake" })
    }
}
