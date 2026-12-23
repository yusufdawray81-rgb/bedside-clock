package com.dawray.edity.edit

import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.*
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedTest {
    private val plan = EditPlan(
        sources = listOf(Source("a", "u", 20.0)),
        segments = listOf(Segment("a", 0.0, 2.0), Segment("a", 4.0, 8.0), Segment("a", 10.0, 12.0)),
        words = listOf(Word("a", 1.0, 0.4, "one"), Word("a", 6.0, 0.4, "two"), Word("a", 11.0, 0.4, "three")),
        layers = listOf(Layer(id = "in", kind = Layer.TEXT, start = 3.0, end = 5.0), Layer(id = "after", kind = Layer.TEXT, start = 6.5, end = 7.0)),
        sfx = listOf(SfxCue("pop", 4.0), SfxCue("pop", 1.0)),
        zooms = listOf(Zoom(t = 2.0, d = 4.0, scale = 1.2, cx = 0.5, cy = 0.4, ease = com.dawray.edity.look.Zooms.CUT)),
        hook = Hook("t", 0.0, 3.0),
    )
    private val fast = TimelineOps.speed(plan, 1, 2.0)

    @Test fun everythingStaysOnItsMoment() {
        assertEquals(6.0, fast.duration, 1e-9)
        assertEquals(listOf(0.0, 2.0, 4.0), TimelineOps.starts(fast))
        assertEquals(listOf(2.5 to 3.5, 4.5 to 5.0), fast.layers.map { it.start to it.end })
        assertEquals(listOf(3.0, 1.0), fast.sfx.map { it.t })
        assertEquals(2.0, fast.zooms[0].t, 1e-9); assertEquals(2.0, fast.zooms[0].d, 1e-9)
        assertEquals(2.5, fast.hook!!.end, 1e-9)
        val w = Timeline(fast).words()
        assertEquals(listOf(1.0, 3.0, 5.0), w.map { it.start })
        assertEquals(3.2, w[1].end, 1e-9)
        assertEquals(w.map { it.start }, ScriptOps.words(fast).map { it.start })
        assertEquals(plan, TimelineOps.speed(fast, 1, 1.0))
    }

    @Test fun playheadSplitAndTrimFollowTheSpeed() {
        val at = TimelineOps.positionAt(fast, 3.0)
        assertEquals(6.0, 4.0 + TimelineOps.sourceTime(fast, at), 1e-9)
        assertEquals(listOf(Segment("a", 4.0, 6.0, 2.0), Segment("a", 6.0, 8.0, 2.0)), TimelineOps.split(fast, 3.0).segments.subList(1, 3))
        val t = TimelineOps.trim(fast, 1, 4.0, 6.0)
        assertEquals(5.0, t.duration, 1e-9)
        assertEquals(3.5, t.layers[1].start, 1e-9)
        assertEquals(0.4, TimelineOps.trim(fast, 1, 4.0, 4.1).segments[1].let { it.out - it.`in` }, 1e-9)
    }

    @Test fun cuttingWordsFromAFastClipKeepsItFast() {
        val out = ScriptOps.cut(TimelineOps.speedAll(plan, 2.0), ScriptOps.words(TimelineOps.speedAll(plan, 2.0)), setOf(1))
        assertEquals(listOf(2.0, 2.0), out.segments.map { it.speed })
        assertEquals(2.0, out.duration, 1e-9)
    }

    @Test fun oldProjectsOpenAtNormalSpeed() {
        val old = plan.toJson().replace(Regex(",\\s*\"speed\": 1.0"), "")
        assertEquals(plan, EditPlan.fromJson(old))
    }

    @Test fun removingPausesMovesWhatSitsOnTheVideo() {
        val out = Pauses.remove(plan, mapOf("a" to listOf(0.5 to 1.5, 4.0 to 5.0)))
        assertEquals(6.0, out.duration, 1e-9)
        assertEquals(4.5, out.layers[1].start, 1e-9)
        assertEquals(0.5, out.sfx[1].t, 1e-9)
    }
}
