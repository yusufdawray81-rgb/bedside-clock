package com.dawray.edity.edit

import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Layer
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptOpsTest {
    // "Hello um world this is great" spoken in one 10 s clip, one word per second.
    private val words = listOf("Hello", "um", "world.", "This", "is", "great.").mapIndexed { i, t -> Word("c1", 1.0 + i, 0.6, t) }
    private val plan = EditPlan(
        sources = listOf(Source("c1", "u", 10.0)),
        segments = listOf(Segment("c1", 0.0, 10.0)),
        words = words,
        layers = listOf(Layer(id = "l", kind = Layer.TEXT, start = 8.0, end = 9.0)),
    )

    @Test fun wordsAreInPlayOrderOnTheOutputTimeline() {
        val p = plan.copy(segments = listOf(Segment("c1", 3.5, 10.0), Segment("c1", 0.0, 3.5)))
        val list = ScriptOps.words(p)
        assertEquals(listOf("This", "is", "great.", "Hello", "um", "world."), list.map { it.text })
        assertEquals(0.5, list.first().start, 1e-9)
        assertEquals(6.5 + 1.0, list[3].start, 1e-9)
    }

    @Test fun cutWordsTakesHalfThePauseEachSide() {
        val list = ScriptOps.words(plan)
        val cut = ScriptOps.cut(plan, list, setOf(1)) // "um"
        // um is 2.0..2.6; neighbours end at 1.6 and start at 3.0, so 1.8..2.8 goes.
        assertEquals(listOf(Segment("c1", 0.0, 1.8), Segment("c1", 2.8, 10.0)), cut.segments)
        assertEquals(9.0, cut.duration, 1e-9)
        assertEquals(listOf("Hello", "world.", "This", "is", "great."), ScriptOps.words(cut).map { it.text })
        // The text layer after the cut moved with its footage.
        assertEquals(7.0, cut.layers.first().start, 1e-9)
    }

    @Test fun cuttingSeveralRunsAtOnce() {
        val list = ScriptOps.words(plan)
        val cut = ScriptOps.cut(plan, list, setOf(1, 4, 5))
        assertEquals(listOf("Hello", "world.", "This"), ScriptOps.words(cut).map { it.text })
        // "is great." runs to the end of the clip.
        assertEquals(listOf(Segment("c1", 0.0, 1.8), Segment("c1", 2.8, 4.8)), cut.segments)
    }

    @Test fun cuttingEverythingDoesNothing() {
        val list = ScriptOps.words(plan)
        assertSame(plan, ScriptOps.cut(plan, list, list.indices.toSet()))
    }

    @Test fun runsGroupNeighbours() {
        val list = ScriptOps.words(plan)
        assertEquals(listOf(0 to 1, 3 to 5), ScriptOps.runs(list, setOf(0, 1, 3, 4, 5)))
    }

    @Test fun findsFillers() {
        val list = ScriptOps.words(plan)
        assertEquals(setOf(1), ScriptOps.fillers(list, plan))
        assertTrue(ScriptOps.words(ScriptOps.cut(plan, list, ScriptOps.fillers(list, plan))).none { it.text == "um" })
    }
}
