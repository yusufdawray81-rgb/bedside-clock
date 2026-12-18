package com.dawray.edity.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Export-time audio cleanup, one channel at a time:
 * 1. high-pass at 80 Hz (rumble, wind, handling noise),
 * 2. a gentle noise gate that turns room noise down by up to 12 dB between words,
 * 3. gain to reach -14 LUFS,
 * 4. a soft limiter so peaks never clip.
 */
class Cleanup(rate: Int, private val gainDb: Double, private val gateDb: Double, private val denoise: Boolean) {
    private val hp = Biquad.highPass(rate, 80.0)
    private val gain = 10.0.pow(gainDb / 20)
    private val gateLevel = 10.0.pow(gateDb / 20)
    private val floorGain = 10.0.pow(-12.0 / 20)
    private val attack = exp(-1.0 / (0.005 * rate))
    private val release = exp(-1.0 / (0.120 * rate))
    private var env = 0.0
    private var gateGain = 1.0

    fun process(x: Double): Double {
        var y = x
        if (denoise) {
            y = hp.process(y)
            val level = abs(y)
            env = if (level > env) attack * env + (1 - attack) * level else release * env + (1 - release) * level
            val target = if (env >= gateLevel) 1.0 else floorGain
            gateGain = if (target > gateGain) attack * gateGain + (1 - attack) * target else release * gateGain + (1 - release) * target
            y *= gateGain
        }
        return limit(y * gain)
    }

    /** Linear below 0.9; above that, smoothly bends towards 1.0 (about -0.1 dBFS). */
    private fun limit(x: Double): Double {
        val a = abs(x)
        if (a <= 0.9) return x
        val over = (a - 0.9) / 0.1
        return (0.9 + 0.1 * tanh(over)) * if (x < 0) -1 else 1
    }
}
