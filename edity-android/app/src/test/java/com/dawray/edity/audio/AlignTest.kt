package com.dawray.edity.audio

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class AlignTest {
    /** Something like a voice: bursts of tones that change, with quiet in between. */
    private fun voice(n: Int) = FloatArray(n) { i ->
        val word = i / 9_000
        val on = if (word % 3 == 2) 0.0 else 1.0
        (on * 0.4 * Math.sin(i * (0.02 + 0.007 * (word * 7 % 11))) * Math.sin(Math.PI * (i % 9_000) / 9_000.0)).toFloat()
    }

    @Test fun findsHowLateACleanedCopyIs() {
        val clean = voice(200_000)
        val r = Random(3)
        val noisy = FloatArray(clean.size) { clean[it] + (r.nextGaussian() * 0.05).toFloat() }
        for (late in listOf(0, 480, 1_440, 1_921, 3_333)) {
            val out = FloatArray(clean.size) { if (it < late) 0f else clean[it - late] }
            assertEquals(late, Align.lag(noisy, out, 4_800))
        }
    }

    @Test fun silenceAndVeryShortClipsStayPut() {
        assertEquals(0, Align.lag(FloatArray(100_000), FloatArray(100_000), 4_800))
        assertEquals(0, Align.lag(voice(3_000), voice(3_000), 4_800))
    }

    @Test fun resamplerHandsOverInPiecesWhatItWouldGiveAtOnce() {
        val whole = com.dawray.edity.transcribe.Resampler(48_000)
        val parts = com.dawray.edity.transcribe.Resampler(48_000)
        val got = mutableListOf<Float>()
        voice(100_000).forEachIndexed { i, v ->
            whole.push(v, 44_100)
            parts.push(v, 44_100)
            if (i % 7_001 == 0) got += parts.take().toList()
        }
        got += parts.take().toList()
        assertEquals(whole.result().toList(), got)
    }
}
