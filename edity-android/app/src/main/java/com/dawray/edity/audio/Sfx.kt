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

    /** Every effect in the Sound FX picker: id to name. */
    val all = listOf(
        "whoosh" to "Whoosh",
        "pop" to "Pop",
        "click" to "Click",
        "ding" to "Ding",
        "boom" to "Boom",
        "riser" to "Riser",
        "swipe" to "Swipe",
        "tick" to "Tick tock",
    )

    fun render(name: String, rate: Int): FloatArray = when (name) {
        WHOOSH -> whoosh(rate)
        "click" -> click(rate)
        "ding" -> ding(rate)
        "boom" -> boom(rate)
        "riser" -> riser(rate)
        "swipe" -> swipe(rate)
        "tick" -> tick(rate)
        else -> pop(rate)
    }

    /** 25 ms bright tap. */
    private fun click(rate: Int): FloatArray {
        val n = (0.025 * rate).toInt()
        val rnd = Random(3)
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            ((sin(2 * PI * 2400 * t) * 0.6 + (rnd.nextDouble() * 2 - 1) * 0.4) * exp(-t * 220) * 0.8).toFloat()
        }
    }

    /** A small bell: a few harmonics that ring out over a second. */
    private fun ding(rate: Int): FloatArray {
        val n = (1.0 * rate).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val v = sin(2 * PI * 1320 * t) * exp(-t * 4) * 0.5 +
                sin(2 * PI * 2640 * t) * exp(-t * 7) * 0.25 +
                sin(2 * PI * 3960 * t) * exp(-t * 11) * 0.12
            (v * minOf(1.0, t * 400) * 0.8).toFloat()
        }
    }

    /** Deep hit: a falling low sine with a burst of noise on top. */
    private fun boom(rate: Int): FloatArray {
        val n = (0.9 * rate).toInt()
        val rnd = Random(11)
        var phase = 0.0
        var lp = 0.0
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val freq = 40 + 90 * exp(-t * 8)
            phase += 2 * PI * freq / rate
            lp += 0.08 * ((rnd.nextDouble() * 2 - 1) - lp)
            ((sin(phase) * exp(-t * 4) + lp * exp(-t * 18) * 1.5) * 0.85).toFloat()
        }
    }

    /** 1.5 s of noise that climbs in pitch and level, for build-ups. */
    private fun riser(rate: Int): FloatArray {
        val n = (1.5 * rate).toInt()
        val rnd = Random(5)
        var lp = 0.0
        var phase = 0.0
        return FloatArray(n) { i ->
            val x = i.toDouble() / n
            lp += (0.01 + 0.4 * x * x) * ((rnd.nextDouble() * 2 - 1) - lp)
            phase += 2 * PI * (200 + 1200 * x * x) / rate
            val env = x * x * (if (x > 0.96) (1 - x) / 0.04 else 1.0)
            ((lp * 0.8 + sin(phase) * 0.2) * env * 0.9).toFloat()
        }
    }

    /** Short bright swish, faster than the whoosh. */
    private fun swipe(rate: Int): FloatArray {
        val n = (0.18 * rate).toInt()
        val rnd = Random(9)
        var lp = 0.0
        return FloatArray(n) { i ->
            val x = i.toDouble() / n
            lp += (0.6 - 0.5 * x) * ((rnd.nextDouble() * 2 - 1) - lp)
            (lp * sin(PI * x) * 0.8).toFloat()
        }
    }

    /** Clock ticks: four alternating ticks over two seconds. */
    private fun tick(rate: Int): FloatArray {
        val n = 2 * rate
        val out = FloatArray(n)
        for (k in 0 until 4) {
            val at = k * rate / 2
            val freq = if (k % 2 == 0) 3000.0 else 2200.0
            for (j in 0 until (0.03 * rate).toInt()) {
                val t = j.toDouble() / rate
                if (at + j < n) out[at + j] = (sin(2 * PI * freq * t) * exp(-t * 180) * 0.7).toFloat()
            }
        }
        return out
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
