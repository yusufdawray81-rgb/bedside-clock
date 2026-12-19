package com.dawray.edity.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioTest {
    private fun sine(rate: Int, seconds: Double, amp: Double, freq: Double = 997.0) =
        FloatArray((rate * seconds).toInt()) { (amp * sin(2 * PI * freq * it / rate)).toFloat() }

    @Test fun fullScaleSineMeasuresMinus3Lufs() {
        // BS.1770 reference: a full-scale 997 Hz sine in one channel reads -3.01 LUFS.
        assertEquals(-3.01, Loudness.integratedLufs(sine(48_000, 5.0, 1.0), 48_000), 0.1)
        // Edity measures the 16 kHz copy it already has for speech-to-text.
        assertEquals(-3.01, Loudness.integratedLufs(sine(16_000, 5.0, 1.0), 16_000), 0.3)
    }

    @Test fun twentyDbQuieterReadsTwentyLower() {
        val loud = Loudness.integratedLufs(sine(16_000, 5.0, 0.5), 16_000)
        val quiet = Loudness.integratedLufs(sine(16_000, 5.0, 0.05), 16_000)
        assertEquals(20.0, loud - quiet, 0.1)
    }

    @Test fun gainReachesMinus14() {
        val measured = Loudness.integratedLufs(sine(16_000, 5.0, 0.05), 16_000)
        val gain = Loudness.gainDb(measured)
        val c = Cleanup(16_000, gain, gateDb = -90.0, denoise = false)
        val out = sine(16_000, 5.0, 0.05).map { c.process(it.toDouble()).toFloat() }.toFloatArray()
        assertEquals(-14.0, Loudness.integratedLufs(out, 16_000), 0.2)
    }

    @Test fun limiterNeverClips() {
        val c = Cleanup(16_000, gainDb = 20.0, gateDb = -90.0, denoise = false)
        val out = sine(16_000, 1.0, 0.9).map { c.process(it.toDouble()) }
        assertTrue(out.all { abs(it) <= 1.0 })
    }

    @Test fun gateTurnsDownQuietNoiseButNotSpeech() {
        val rate = 16_000
        val c = Cleanup(rate, gainDb = 0.0, gateDb = -40.0, denoise = true)
        val noise = sine(rate, 1.0, 0.003, 1000.0) // about -50 dBFS
        val speech = sine(rate, 1.0, 0.3, 1000.0)
        val noiseOut = noise.map { c.process(it.toDouble()) }.takeLast(4000).maxOf { abs(it) }
        val speechOut = speech.map { c.process(it.toDouble()) }.takeLast(4000).maxOf { abs(it) }
        assertTrue("noise should drop about 12 dB", noiseOut < 0.003 * 0.3)
        assertEquals(0.3, speechOut, 0.03)
    }

    @Test fun noiseFloorFindsTheQuietParts() {
        val rate = 16_000
        val audio = sine(rate, 1.0, 0.001) + sine(rate, 4.0, 0.3)
        assertTrue(Loudness.noiseFloorDb(audio, rate) < -55)
    }

    @Test fun audioTrackClipsLandAtTheirStartWithFades() {
        val rate = 1000
        val song = FloatArray(5000) { 0.5f }
        val clip = com.dawray.edity.plan.AudioClip("a", "u", "song", start = 1.0, `in` = 2.0, out = 3.0, fileDuration = 5.0, volume = 0.5)
        val out = Bed.addClips(FloatArray(4000), listOf(clip to song), rate)
        assertEquals(0f, out[999], 1e-6f)
        assertEquals(0.25f, out[1500], 1e-6f)
        assertTrue(out[1001] < 0.25f) // fading in
        assertEquals(0f, out[2001], 1e-6f)
    }
}
