package com.dawray.edity.transcribe

import org.junit.Assert.assertEquals
import org.junit.Test

class ResamplerTest {
    @Test fun oneSecondAt48kBecomesOneSecondAt16k() {
        val r = Resampler(16_000)
        repeat(48_000) { r.push(0.5f, 48_000) }
        val out = r.result()
        assertEquals(16_000.0, out.size.toDouble(), 2.0)
        assertEquals(0.5f, out[100], 1e-6f)
    }

    @Test fun interpolatesBetweenSamples() {
        val r = Resampler(2)
        listOf(0f, 1f, 2f, 3f).forEach { r.push(it, 4) }
        // Output at input positions 0 and 2.
        assertEquals(listOf(0f, 2f), r.result().toList())
    }

    @Test fun resamplerHandsOverInPiecesWhatItWouldGiveAtOnce() {
        val whole = Resampler(48_000)
        val parts = Resampler(48_000)
        val got = mutableListOf<Float>()
        repeat(100_000) { i ->
            val v = kotlin.math.sin(i * 0.02).toFloat()
            whole.push(v, 44_100)
            parts.push(v, 44_100)
            if (i % 7_001 == 0) got += parts.take().toList()
        }
        got += parts.take().toList()
        assertEquals(whole.result().toList(), got)
    }
}
