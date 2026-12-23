package com.dawray.edity.edit

import com.dawray.edity.look.Framing
import com.dawray.edity.look.FramingStyle
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Overlay
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.SfxCue
import com.dawray.edity.plan.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoOpsTest {
    private fun o(t: Double, end: Double, x: Double, look: String = "cluster") =
        Overlay(url = "u$t", file = "f$t", t = t, d = end - t, box = listOf(x, 0.5, 0.2, 0.15), look = look)

    private val plan = EditPlan(
        sources = listOf(Source("c1", "x", 30.0)),
        segments = listOf(Segment("c1", 0.0, 10.0), Segment("c1", 12.0, 22.0)),
        overlays = listOf(o(2.0, 4.0, 0.2), o(2.4, 4.0, 0.4), o(2.8, 4.0, 0.6), o(6.0, 8.0, 0.3), o(6.5, 8.0, 0.5)),
        sfx = listOf(SfxCue("pop", 2.0), SfxCue("pop", 2.4), SfxCue("pop", 2.8), SfxCue("pop", 6.0), SfxCue("pop", 6.5), SfxCue("whoosh", 2.0)),
    )

    @Test fun `photos that leave together are one group`() {
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4)), PhotoOps.groups(plan).map { it.members })
    }

    @Test fun `moving a group takes its pops along`() {
        val p = PhotoOps.move(plan, 1, 3.0)
        assertEquals(listOf(3.0, 3.4, 3.8), p.overlays.take(3).map { it.t })
        assertEquals(listOf(3.0, 3.4, 3.8, 6.0, 6.5), p.sfx.filter { it.file == "pop" }.map { it.t })
        assertEquals(2.0, p.sfx.first { it.file == "whoosh" }.t, 0.0)
        assertEquals(18.0, PhotoOps.move(plan, 0, 99.0).overlays[0].t, 1e-6)
    }

    @Test fun `trimming keeps one shared end`() {
        val p = PhotoOps.time(plan, 0, 2.0, 5.0)
        assertTrue(p.overlays.take(3).all { it.t + it.d == 5.0 })
        val short = PhotoOps.time(plan, 0, 2.0, 2.5)
        assertEquals(1, PhotoOps.groups(short).count { 0 in it.members })
        assertTrue(short.overlays.take(3).all { it.d > 0.15 })
    }

    @Test fun `removing one closes the gap and drops its pop`() {
        val p = PhotoOps.remove(plan, 1)
        assertEquals(4, p.overlays.size)
        assertEquals(p.overlays[0].box[0] + 0.2, p.overlays[1].box[0], 1e-6)
        assertEquals(0.3, p.overlays[0].box[0], 1e-6)
        assertEquals(4, p.sfx.count { it.file == "pop" })
        assertEquals(2, PhotoOps.removeGroup(plan, 2).overlays.size)
    }

    @Test fun `swapping changes only the picture`() {
        val p = PhotoOps.swap(plan, 3, NewPhoto("new.jpg", "page", "Photo: A (cc0)", query = "book"))
        assertEquals("new.jpg", p.overlays[3].file)
        assertEquals(plan.overlays[3].box, p.overlays[3].box)
        assertEquals("book", p.overlays[3].query)
    }

    @Test fun `new photos line up with the ones already there and stop before the next group`() {
        val p = PhotoOps.add(plan, listOf(NewPhoto("a", ""), NewPhoto("b", "")), 5.0)
        val g = PhotoOps.groups(p).first { it.start == 5.0 }
        assertEquals(6.0, g.end, 1e-6)
        assertEquals(0.5, p.overlays[g.first].box[1], 1e-6)
        val empty = PhotoOps.add(plan.copy(overlays = emptyList(), sfx = emptyList()), listOf(NewPhoto("a", "")), 1.0)
        assertEquals(1, empty.overlays.size)
        assertEquals(1, empty.sfx.size)
    }

    @Test fun `resizing a group keeps it centred`() {
        val b = PhotoOps.place(plan, 0, 0.0, 0.1, 1.1).overlays.take(3).map { it.box }
        assertEquals(0.5, (b.first()[0] + b.last()[0] + b.last()[2]) / 2, 0.002)
        assertEquals(0.22, b[0][2], 1e-6)
        assertEquals(b[0][0] + b[0][2], b[1][0], 0.002)
    }

    @Test fun `each shot lands the eyes on the same spot`() {
        // The second take was filmed sitting lower and to the left.
        val eyes = { from: Double, _: Double -> if (from < 5) 0.5 to 0.32 else 0.46 to 0.36 }
        val zooms = Framing.plan(FramingStyle(listOf(1.0, 1.2), 9.0, pushOpening = false), listOf(2.0, 5.0, 8.0), emptyList(), 11.0, 0.0, 0.5 to 0.32, eyes)
        fun shown(t: Double, e: Pair<Double, Double>): Pair<Double, Double> {
            val (s, cx, cy) = Zooms.at(zooms, t)
            return cx + (e.first - cx) * s to cy + (e.second - cy) * s
        }
        for (t in listOf(1.0, 3.0, 6.0, 9.0)) {
            val at = shown(t, eyes(t, t))
            assertEquals("height at $t", 0.32, at.second, 0.012)
            assertEquals("across at $t", 0.5, at.first, 0.012)
        }
    }

    @Test fun `framing one clip leaves the others alone`() {
        val p = TimelineOps.frame(plan.copy(zooms = listOf(com.dawray.edity.plan.Zoom(8.0, 6.0, 1.2, ease = Zooms.CUT))), 1, 1.0)
        assertEquals(1.0, TimelineOps.framing(p, 1), 0.0)
        assertEquals(1.2, Zooms.at(p.zooms, 9.0).first, 0.0)
        assertEquals(1.3, TimelineOps.framing(TimelineOps.frame(plan, 1, 1.3), 1), 0.0)
    }
}
