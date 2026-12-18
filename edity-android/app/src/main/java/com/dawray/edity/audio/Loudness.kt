package com.dawray.edity.audio

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/** One second-order IIR filter section. */
class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun process(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    companion object {
        /** Butterworth-style high-pass (RBJ cookbook). */
        fun highPass(rate: Int, freq: Double, q: Double = 0.7071): Biquad {
            val w = 2 * PI * freq / rate
            val alpha = kotlin.math.sin(w) / (2 * q)
            val cos = kotlin.math.cos(w)
            val a0 = 1 + alpha
            return Biquad((1 + cos) / 2 / a0, -(1 + cos) / a0, (1 + cos) / 2 / a0, -2 * cos / a0, (1 - alpha) / a0)
        }

        /** ITU-R BS.1770 K-weighting, stage 1 (high shelf), for any sample rate. */
        fun kShelf(rate: Int): Biquad {
            val f0 = 1681.974450955533
            val g = 3.999843853973347
            val q = 0.7071752369554196
            val k = tan(PI * f0 / rate)
            val vh = 10.0.pow(g / 20)
            val vb = vh.pow(0.4996667741545416)
            val a0 = 1 + k / q + k * k
            return Biquad(
                (vh + vb * k / q + k * k) / a0,
                2 * (k * k - vh) / a0,
                (vh - vb * k / q + k * k) / a0,
                2 * (k * k - 1) / a0,
                (1 - k / q + k * k) / a0,
            )
        }

        /** ITU-R BS.1770 K-weighting, stage 2 (RLB high-pass), for any sample rate. */
        fun kHighPass(rate: Int): Biquad {
            val f0 = 38.13547087602444
            val q = 0.5003270373238773
            val k = tan(PI * f0 / rate)
            val a0 = 1 + k / q + k * k
            return Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        }
    }
}

/** Integrated loudness (LUFS) per ITU-R BS.1770-4 for mono audio, with absolute and relative gating. */
object Loudness {
    fun integratedLufs(audio: FloatArray, rate: Int): Double {
        val shelf = Biquad.kShelf(rate)
        val hp = Biquad.kHighPass(rate)
        val weighted = DoubleArray(audio.size) { hp.process(shelf.process(audio[it].toDouble())) }
        // 400 ms blocks with 75% overlap.
        val block = (0.4 * rate).toInt()
        val step = block / 4
        if (audio.size < block) return -70.0
        val blocks = mutableListOf<Double>()
        var start = 0
        while (start + block <= weighted.size) {
            var sum = 0.0
            for (i in start until start + block) sum += weighted[i] * weighted[i]
            blocks += sum / block
            start += step
        }
        fun lufs(ms: Double) = -0.691 + 10 * log10(max(ms, 1e-12))
        val absolute = blocks.filter { lufs(it) > -70.0 }
        if (absolute.isEmpty()) return -70.0
        val relGate = lufs(absolute.average()) - 10.0
        val relative = absolute.filter { lufs(it) > relGate }
        return lufs(relative.average())
    }

    /** Gain to reach [target] LUFS, limited so quiet noise is not boosted absurdly. */
    fun gainDb(measured: Double, target: Double = -14.0): Double = (target - measured).coerceIn(-12.0, 24.0)

    /** Noise floor: the 10th percentile of 50 ms RMS levels, in dBFS. */
    fun noiseFloorDb(audio: FloatArray, rate: Int): Double {
        val win = (0.05 * rate).toInt().coerceAtLeast(1)
        val levels = mutableListOf<Double>()
        var i = 0
        while (i + win <= audio.size) {
            var sum = 0.0
            for (j in i until i + win) sum += audio[j] * audio[j]
            levels += 20 * log10(sqrt(sum / win) + 1e-9)
            i += win
        }
        if (levels.isEmpty()) return -90.0
        levels.sort()
        return levels[levels.size / 10]
    }
}
