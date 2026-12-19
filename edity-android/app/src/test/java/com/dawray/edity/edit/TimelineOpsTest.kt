package com.dawray.edity.edit

import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineOpsTest {
    private val base = TimelineOps.addSources(
        EditPlan(sources = emptyList(), segments = emptyList()),
        listOf(Source("x", "u1", 10.0), Source("x", "u2", 5.0)),
    )

    @Test fun addSourcesGivesUniqueIdsAndWholeClips() {
        assertEquals(listOf("c1", "c2"), base.sources.map { it.id })
        assertEquals(listOf(Segment("c1", 0.0, 10.0), Segment("c2", 0.0, 5.0)), base.segments)
        assertEquals(15.0, base.duration, 1e-9)
        val more = TimelineOps.addSources(base, listOf(Source("x", "u3", 2.0)))
        assertEquals("c3", more.sources.last().id)
    }

    @Test fun positionMapsOutputTimeToClips() {
        assertEquals(Position(0, 4.0), TimelineOps.positionAt(base, 4.0))
        assertEquals(Position(1, 2.0), TimelineOps.positionAt(base, 12.0))
        assertEquals(Position(1, 5.0), TimelineOps.positionAt(base, 99.0))
        assertEquals(12.0, TimelineOps.timeOf(base, Position(1, 2.0)), 1e-9)
    }

    @Test fun splitCutsTheClipUnderThePlayhead() {
        val p = TimelineOps.split(base, 12.0)
        assertEquals(listOf(Segment("c1", 0.0, 10.0), Segment("c2", 0.0, 2.0), Segment("c2", 2.0, 5.0)), p.segments)
        assertEquals(base.duration, p.duration, 1e-9)
    }

    @Test fun splitNearAnEdgeDoesNothing() {
        assertSame(base, TimelineOps.split(base, 10.05))
        assertSame(base, TimelineOps.split(base, 0.0))
    }

    @Test fun deleteKeepsAtLeastOneClip() {
        val one = TimelineOps.delete(base, 0)
        assertEquals(listOf(Segment("c2", 0.0, 5.0)), one.segments)
        assertSame(one, TimelineOps.delete(one, 0))
    }

    @Test fun duplicateAndMove() {
        val d = TimelineOps.duplicate(base, 1)
        assertEquals(3, d.segments.size)
        assertEquals(d.segments[1], d.segments[2])
        val m = TimelineOps.move(base, 1, 0)
        assertEquals(listOf("c2", "c1"), m.segments.map { it.src })
        assertSame(base, TimelineOps.move(base, 0, -5))
    }

    @Test fun trimStaysInsideTheSourceAndAboveMinimum() {
        val t = TimelineOps.trim(base, 0, -3.0, 4.0)
        assertEquals(Segment("c1", 0.0, 4.0), t.segments[0])
        val tooShort = TimelineOps.trim(base, 0, 0.0, 0.05)
        assertEquals(TimelineOps.MIN_LENGTH, tooShort.segments[0].out - tooShort.segments[0].`in`, 1e-9)
        val leftPast = TimelineOps.trim(base, 1, 4.99, 5.0)
        assertEquals(5.0 - TimelineOps.MIN_LENGTH, leftPast.segments[1].`in`, 1e-9)
        val longer = TimelineOps.trim(base, 1, 0.0, 9.0)
        assertEquals(5.0, longer.segments[1].out, 1e-9)
    }

    private fun clip(id: String, start: Double, len: Double) =
        AudioClip(id, "song", id, start = start, `in` = 1.0, out = 1.0 + len, fileDuration = 30.0)

    @Test fun audioTrimFromTheLeftKeepsTheRestInPlace() {
        val p = TimelineOps.addAudio(base, clip("a", 2.0, 4.0))
        val t = TimelineOps.trimAudio(p, "a", 2.0, 5.0)
        val c = t.audioClips.single()
        assertEquals(3.0, c.start, 1e-9)
        assertEquals(3.0, c.length, 1e-9)
        assertEquals(6.0, c.end, 1e-9)
    }

    @Test fun audioMoveSplitVolumeDelete() {
        var p = TimelineOps.addAudio(base, clip("a", 2.0, 4.0))
        p = TimelineOps.moveAudio(p, "a", -1.0)
        assertEquals(0.0, p.audioClips.single().start, 1e-9)
        p = TimelineOps.splitAudio(p, "a", 1.5, "b")
        assertEquals(listOf(1.5, 2.5), p.audioClips.map { it.length })
        assertEquals(1.5, p.audioClips[1].start, 1e-9)
        assertEquals(2.5, p.audioClips[1].`in`, 1e-9)
        p = TimelineOps.audioVolume(p, "b", 5.0)
        assertEquals(2.0, p.audioClips[1].volume, 1e-9)
        p = TimelineOps.deleteAudio(p, "a")
        assertEquals(listOf("b"), p.audioClips.map { it.id })
    }

    @Test fun overlappingSoundsGetSeparateLanes() {
        val lanes = TimelineOps.audioLanes(listOf(clip("a", 0.0, 4.0), clip("b", 2.0, 2.0), clip("c", 4.0, 1.0)))
        assertEquals(listOf(listOf("a", "c"), listOf("b")), lanes.map { l -> l.map { it.id } })
    }

    @Test fun historyUndoesAndRedoes() {
        val h = History(1)
        h.push(2); h.push(3)
        assertTrue(h.canUndo)
        assertEquals(2, h.undo())
        assertEquals(1, h.undo())
        assertFalse(h.canUndo)
        assertEquals(2, h.redo())
        h.push(9)
        assertFalse(h.canRedo)
        h.push(9) // same as current: no new step
        assertEquals(2, h.undo())
    }

    @Test fun planWithAudioRoundTripsThroughJson() {
        val p = TimelineOps.addAudio(base.copy(name = "Test", videoVolume = 0.5), clip("a", 1.0, 2.0))
        assertEquals(p, EditPlan.fromJson(p.toJson()))
    }

    private fun withLayer(): EditPlan = TimelineOps.addLayer(base, com.dawray.edity.plan.Layer("t", "text", start = 12.0, end = 14.0, text = "Hi"))

    @Test fun deletingAClipPullsLaterLayersBack() {
        val p = TimelineOps.delete(withLayer(), 0)
        assertEquals(2.0, p.layers.single().start, 1e-9)
        assertEquals(4.0, p.layers.single().end, 1e-9)
    }

    @Test fun trimmingAClipMovesLaterLayers() {
        val p = TimelineOps.trim(withLayer(), 0, 3.0, 10.0)
        assertEquals(9.0, p.layers.single().start, 1e-9)
    }

    @Test fun layersBeforeTheChangeStay() {
        val p = TimelineOps.trim(withLayer(), 1, 0.0, 4.0)
        assertEquals(12.0, p.layers.single().start, 1e-9)
    }

    @Test fun layerMoveAndTiming() {
        var p = TimelineOps.moveLayer(withLayer(), "t", -3.0)
        assertEquals(0.0, p.layers.single().start, 1e-9)
        assertEquals(2.0, p.layers.single().end, 1e-9)
        p = TimelineOps.timeLayer(p, "t", 0.0, 0.05)
        assertEquals(TimelineOps.MIN_LENGTH, p.layers.single().length, 1e-9)
        p = TimelineOps.duplicateLayer(p, "t", "t2")
        assertEquals(2, p.layers.size)
        p = TimelineOps.deleteLayer(p, "t")
        assertEquals(listOf("t2"), p.layers.map { it.id })
    }
}
