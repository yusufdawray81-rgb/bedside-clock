package com.dawray.edity.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FrameMathTest {
    private val n = FrameMath.SIZE * FrameMath.SIZE

    /** A smooth picture with some detail, so zooms are measurable. */
    private fun scene(seed: Int): FloatArray {
        val r = Random(seed)
        val a = r.nextDouble(0.1, 0.4); val b = r.nextDouble(0.1, 0.4); val p = r.nextDouble(0.0, 6.0)
        return FloatArray(n) { i ->
            val x = i % FrameMath.SIZE; val y = i / FrameMath.SIZE
            (0.5 + 0.25 * Math.sin(x * a + p) + 0.25 * Math.cos(y * b + p * 0.5)).toFloat()
        }
    }

    private fun jitter(f: FloatArray, seed: Int) = Random(seed).let { r -> FloatArray(f.size) { (f[it] + r.nextDouble(-0.004, 0.004)).toFloat() } }

    @Test fun findsACut() {
        val a = scene(1); val b = scene(2)
        val frames = listOf(a, jitter(a, 1), jitter(a, 2), b, jitter(b, 3), jitter(b, 4))
        val m = FrameMath.motion(frames, 0.5)
        assertEquals(listOf(1.5), m.cuts)
        assertTrue(m.zooms.isEmpty())
    }

    @Test fun findsAPunchIn() {
        val a = scene(5)
        val z = FrameMath.scaled(a, 1.2)
        val frames = listOf(a, jitter(a, 1), jitter(a, 2), z, jitter(z, 3), jitter(z, 4))
        val m = FrameMath.motion(frames, 0.5)
        assertTrue(m.cuts.isEmpty())
        assertEquals(1, m.zooms.size)
        assertEquals(1.2, m.zoomScales.single(), 0.05)
    }

    @Test fun shotLength() {
        assertEquals(10.0, FrameMath.shotLength(listOf(10.0, 20.0), 30.0)!!, 1e-9)
        assertNull(FrameMath.shotLength(emptyList(), 5.0))
    }

    @Test fun musicBedIsHeardInTheGaps() {
        // Speech at -20 dB with silent gaps: no music.
        val talk = DoubleArray(200) { if (it % 5 == 0) -80.0 else -20.0 }
        assertNull(FrameMath.musicDb(talk))
        // Music keeps the gaps at -34 dB.
        val withMusic = DoubleArray(200) { if (it % 5 == 0) -34.0 else -20.0 }
        val db = FrameMath.musicDb(withMusic)
        assertNotNull(db)
        assertEquals(-16.0, db!!, 1e-9)
    }
}
