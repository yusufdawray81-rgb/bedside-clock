package com.dawray.edity.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MontageCutTest {
    private val clips = listOf(Source("c1", "a", 20.0), Source("c2", "b", 6.0), Source("c3", "c", 1.0))

    @Test fun piecesAreWholeBeats() {
        // 120 bpm: 0.5 s a beat, so a 2 s pace is 4 beats.
        val s = MontageCut.Settings(beat = 0.5)
        assertEquals(2.0, MontageCut.pieceLength(s), 1e-9)
        // 60 bpm: 1 s a beat, still 2 beats.
        assertEquals(2.0, MontageCut.pieceLength(MontageCut.Settings(beat = 1.0)), 1e-9)
        // Very slow song (4 s a beat) stays one beat even if long.
        assertEquals(4.0, MontageCut.pieceLength(MontageCut.Settings(beat = 4.0)), 1e-9)
    }

    @Test fun everyCutLandsOnTheBeat() {
        val beat = 60.0 / 128
        val segs = MontageCut.segments(clips, MontageCut.Settings(beat = beat))
        var t = 0.0
        segs.forEach { seg ->
            val k = t / beat
            assertEquals("cut at $t is on a beat", Math.round(k).toDouble(), k, 0.02)
            t += seg.out - seg.`in`
        }
    }

    @Test fun takesPiecesFromEveryClipInOrder() {
        val segs = MontageCut.segments(clips)
        assertEquals(listOf("c1", "c2", "c3"), segs.map { it.src }.distinct())
        // A 20 s clip gives 3 pieces spread across it, not all from the start.
        val c1 = segs.filter { it.src == "c1" }
        assertEquals(3, c1.size)
        assertTrue(c1.last().`in` > 10.0)
        segs.forEach { s ->
            val src = clips.first { it.id == s.src }
            assertTrue(s.`in` >= 0.0 && s.out <= src.duration + 1e-9 && s.out > s.`in`)
        }
    }

    @Test fun staysUnderTheMaxLength() {
        val long = (1..10).map { Source("c$it", "u", 60.0) }
        val segs = MontageCut.segments(long, MontageCut.Settings(maxLength = 30.0))
        assertTrue(segs.sumOf { it.out - it.`in` } <= 30.0 + 1e-9)
        assertEquals(10, segs.map { it.src }.distinct().size)
    }

    @Test fun silentBrollIsTrimmedToItsMiddle() {
        val segs = listOf(Segment("c1", 0.0, 10.0), Segment("c2", 0.0, 8.0))
        val out = MontageCut.trimBroll(segs, listOf(Source("c1", "a", 10.0), Source("c2", "b", 8.0)), setOf("c2"))
        assertEquals(Segment("c1", 0.0, 10.0), out[0])
        assertEquals(Segment("c2", 2.5, 5.5), out[1])
    }
}
