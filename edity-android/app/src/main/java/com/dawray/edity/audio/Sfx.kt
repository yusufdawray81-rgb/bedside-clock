package com.dawray.edity.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Edity's sound-effect pack, synthesised on the phone (so it's free, offline and
 * needs no licence): a whoosh for zooms and a pop for photos and key words.
 */
object Sfx {
    const val WHOOSH = "whoosh"
    const val POP = "pop"

    fun render(name: String, rate: Int): FloatArray = when (name) {
        WHOOSH -> whoosh(rate)
        else -> pop(rate)
    }

    /** 0.35 s of filtered noise that sweeps up then fades. */
    private fun whoosh(rate: Int): FloatArray {
        val n = (0.35 * rate).toInt()
        val rnd = Random(7)
        var lp = 0.0
        return FloatArray(n) { i ->
            val x = i.toDouble() / n
            // Cut-off sweeps from dark to bright: a moving one-pole low-pass.
            val a = 0.02 + 0.5 * x
            lp += a * ((rnd.nextDouble() * 2 - 1) - lp)
            val env = sin(PI * x).let { it * it }
            (lp * env * 0.9).toFloat()
        }
    }

    /** 90 ms bubbly pop: a quick downward pitch drop with a fast decay. */
    private fun pop(rate: Int): FloatArray {
        val n = (0.09 * rate).toInt()
        var phase = 0.0
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val freq = 900.0 * exp(-t * 30) + 300
            phase += 2 * PI * freq / rate
            (sin(phase) * exp(-t * 45) * 0.8).toFloat()
        }
    }
}
