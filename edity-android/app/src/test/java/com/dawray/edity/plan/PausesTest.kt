package com.dawray.edity.plan

import org.junit.Assert.assertEquals
import org.junit.Test

class PausesTest {
    @Test fun findsLongQuietGapsOnly() {
        // 50 frames per second: 1 s loud, 1 s quiet, 1 s loud, 0.3 s quiet, 1 s loud.
        val levels = DoubleArray(50) { -10.0 } + DoubleArray(50) { -60.0 } + DoubleArray(50) { -10.0 } +
            DoubleArray(15) { -60.0 } + DoubleArray(50) { -10.0 }
        val gaps = Pauses.find(levels, 50.0, threshold = -40.0)
        assertEquals(1, gaps.size)
        assertEquals(1.12, gaps[0].first, 1e-9)
        assertEquals(1.88, gaps[0].second, 1e-9)
    }

    @Test fun thresholdFollowsTheLoudParts() {
        val levels = DoubleArray(90) { -12.0 } + DoubleArray(10) { -70.0 }
        assertEquals(-42.0, Pauses.threshold(levels), 1e-9)
    }

    @Test fun removeSplitsClipsAroundGaps() {
        val plan = EditPlan(sources = listOf(Source("a", "u", 10.0)), segments = listOf(Segment("a", 0.0, 10.0)))
        val out = Pauses.remove(plan, mapOf("a" to listOf(2.0 to 3.0, 9.95 to 10.0)))
        assertEquals(listOf(Segment("a", 0.0, 2.0), Segment("a", 3.0, 9.95)), out.segments)
    }
}
