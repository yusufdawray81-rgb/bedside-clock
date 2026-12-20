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

    /** Every effect in the Sound FX picker: id to name (the full list is in PresetLibrary). */
    val all: List<Pair<String, String>> get() = com.dawray.edity.presets.PresetLibrary.sfx.map { it.id to it.name }

    /** The effect as mono PCM at [rate], kept within -1..1. */
    fun render(name: String, rate: Int): FloatArray = synth(name, rate).also { pcm ->
        for (i in pcm.indices) pcm[i] = pcm[i].coerceIn(-1f, 1f)
    }

    private fun synth(name: String, rate: Int): FloatArray = when (name) {
        WHOOSH -> whoosh(rate)
        "whoosh_soft" -> softWhoosh(rate)
        "click" -> click(rate)
        "tap" -> tap(rate)
        "typing" -> typing(rate)
        "bubble" -> bubble(rate)
        "ding" -> ding(rate)
        "sparkle" -> sparkle(rate)
        "cash" -> cash(rate)
        "notify" -> notify(rate)
        "error" -> error(rate)
        "boom" -> boom(rate)
        "hit" -> hit(rate)
        "punch" -> punch(rate)
        "drop" -> drop(rate)
        "glitch" -> glitch(rate)
        "scratch" -> scratch(rate)
        "riser" -> riser(rate)
        "swipe" -> swipe(rate)
        "tick" -> tick(rate)
        "shutter" -> shutter(rate)
        "heartbeat" -> heartbeat(rate)
        else -> pop(rate)
    }

    // ---- helpers ----

    private fun tone(rate: Int, seconds: Double, f: (Double) -> Double): FloatArray {
        val n = (seconds * rate).toInt()
        return FloatArray(n) { i -> f(i.toDouble() / rate).toFloat().coerceIn(-1f, 1f) }
    }

    /** A short bell partial set: [freq] with a few inharmonic overtones. */
    private fun bell(t: Double, freq: Double, decay: Double): Double =
        sin(2 * PI * freq * t) * exp(-t * decay) * 0.5 +
            sin(2 * PI * freq * 2.76 * t) * exp(-t * decay * 1.8) * 0.2 +
            sin(2 * PI * freq * 5.4 * t) * exp(-t * decay * 3) * 0.08

    private fun mixAt(out: FloatArray, sound: FloatArray, at: Int, gain: Float = 1f) {
        for (j in sound.indices) if (at + j in out.indices) out[at + j] += sound[j] * gain
    }

    /** Wider, slower whoosh for calm cuts. */
    private fun softWhoosh(rate: Int): FloatArray {
        val n = (0.6 * rate).toInt()
        val rnd = Random(17)
        var lp = 0.0
        var lp2 = 0.0
        return FloatArray(n) { i ->
            val x = i.toDouble() / n
            val a = 0.01 + 0.12 * sin(PI * x)
            lp += a * ((rnd.nextDouble() * 2 - 1) - lp)
            lp2 += a * (lp - lp2)
            (lp2 * sin(PI * x) * 1.6).toFloat()
        }
    }

    /** A softer, rounder click. */
    private fun tap(rate: Int): FloatArray = tone(rate, 0.05) { t -> sin(2 * PI * 900 * t) * exp(-t * 120) * 0.7 }

    /** Keyboard typing: eight uneven clicks. */
    private fun typing(rate: Int): FloatArray {
        val out = FloatArray((1.0 * rate).toInt())
        val rnd = Random(21)
        var at = 0
        repeat(8) {
            val f = 1800.0 + rnd.nextDouble() * 1400
            val key = tone(rate, 0.03) { t -> (sin(2 * PI * f * t) * 0.5 + (rnd.nextDouble() * 2 - 1) * 0.5) * exp(-t * 260) * 0.6 }
            mixAt(out, key, at)
            at += (rate * (0.08 + rnd.nextDouble() * 0.06)).toInt()
        }
        return out
    }

    /** A bubble: a quick rising chirp. */
    private fun bubble(rate: Int): FloatArray {
        var phase = 0.0
        return tone(rate, 0.12) { t ->
            phase += 2 * PI * (400 + 2200 * t / 0.12) / rate
            sin(phase) * exp(-t * 28) * minOf(1.0, t * 600) * 0.75
        }
    }

    /** Twinkly bells going up. */
    private fun sparkle(rate: Int): FloatArray {
        val out = FloatArray((1.2 * rate).toInt())
        listOf(2093.0, 2637.0, 3136.0, 4186.0).forEachIndexed { k, f ->
            mixAt(out, tone(rate, 0.8) { t -> bell(t, f, 6.0) * minOf(1.0, t * 800) }, (k * 0.07 * rate).toInt(), 0.45f)
        }
        return out
    }

    /** Cash register: a drawer clunk then two bright bells. */
    private fun cash(rate: Int): FloatArray {
        val out = FloatArray((1.3 * rate).toInt())
        val rnd = Random(33)
        mixAt(out, tone(rate, 0.08) { t -> ((rnd.nextDouble() * 2 - 1) * 0.6 + sin(2 * PI * 180 * t) * 0.4) * exp(-t * 60) }, 0, 0.7f)
        mixAt(out, tone(rate, 1.0) { t -> bell(t, 2637.0, 4.0) }, (0.09 * rate).toInt(), 0.7f)
        mixAt(out, tone(rate, 1.0) { t -> bell(t, 3520.0, 4.0) }, (0.16 * rate).toInt(), 0.6f)
        return out
    }

    /** Two-note phone notification. */
    private fun notify(rate: Int): FloatArray {
        val out = FloatArray((0.6 * rate).toInt())
        mixAt(out, tone(rate, 0.3) { t -> sin(2 * PI * 1046.5 * t) * exp(-t * 14) * minOf(1.0, t * 500) * 0.6 }, 0)
        mixAt(out, tone(rate, 0.35) { t -> sin(2 * PI * 1568.0 * t) * exp(-t * 12) * minOf(1.0, t * 500) * 0.6 }, (0.12 * rate).toInt())
        return out
    }

    /** Wrong-answer buzz: two low falling tones. */
    private fun error(rate: Int): FloatArray {
        val out = FloatArray((0.6 * rate).toInt())
        for (k in 0..1) {
            val f = if (k == 0) 220.0 else 165.0
            mixAt(out, tone(rate, 0.25) { t ->
                val sq = if (sin(2 * PI * f * t) >= 0) 1.0 else -1.0
                sq * 0.35 * minOf(1.0, t * 300) * minOf(1.0, (0.25 - t) * 40)
            }, (k * 0.27 * rate).toInt())
        }
        return out
    }

    /** A tight hit: short low thump plus a noise snap. */
    private fun hit(rate: Int): FloatArray {
        val rnd = Random(41)
        var phase = 0.0
        return tone(rate, 0.35) { t ->
            phase += 2 * PI * (60 + 140 * exp(-t * 35)) / rate
            sin(phase) * exp(-t * 14) * 0.9 + (rnd.nextDouble() * 2 - 1) * exp(-t * 70) * 0.5
        }
    }

    /** A punch: mid thud with a sharp attack. */
    private fun punch(rate: Int): FloatArray {
        val rnd = Random(43)
        var phase = 0.0
        var lp = 0.0
        return tone(rate, 0.25) { t ->
            phase += 2 * PI * (110 + 260 * exp(-t * 50)) / rate
            lp += 0.3 * ((rnd.nextDouble() * 2 - 1) - lp)
            sin(phase) * exp(-t * 22) * 0.8 + lp * exp(-t * 45) * 0.8
        }
    }

    /** Bass drop: a deep sine sliding down with a long tail. */
    private fun drop(rate: Int): FloatArray {
        var phase = 0.0
        return tone(rate, 1.6) { t ->
            phase += 2 * PI * (30 + 120 * exp(-t * 3)) / rate
            sin(phase) * exp(-t * 1.6) * minOf(1.0, t * 200) * 0.95
        }
    }

    /** Digital glitch: chopped bursts of buzz and noise. */
    private fun glitch(rate: Int): FloatArray {
        val rnd = Random(51)
        val n = (0.35 * rate).toInt()
        val chunk = (0.025 * rate).toInt()
        var mode = 0
        var f = 400.0
        return FloatArray(n) { i ->
            if (i % chunk == 0) { mode = rnd.nextInt(3); f = 200 + rnd.nextDouble() * 1800 }
            val t = i.toDouble() / rate
            val v = when (mode) {
                0 -> if (sin(2 * PI * f * t) >= 0) 0.5 else -0.5
                1 -> (rnd.nextDouble() * 2 - 1) * 0.6
                else -> 0.0
            }
            (v * (1 - i.toDouble() / n * 0.5)).toFloat()
        }
    }

    /** Record scratch: noise swept fast up and down. */
    private fun scratch(rate: Int): FloatArray {
        val rnd = Random(61)
        var lp = 0.0
        val n = (0.45 * rate).toInt()
        return FloatArray(n) { i ->
            val x = i.toDouble() / n
            val speed = sin(PI * x * 3).let { it * it }
            lp += (0.05 + 0.6 * speed) * ((rnd.nextDouble() * 2 - 1) - lp)
            (lp * (0.4 + 0.6 * speed) * sin(PI * x) * 1.2).toFloat()
        }
    }

    /** Camera shutter: two quick mechanical clacks. */
    private fun shutter(rate: Int): FloatArray {
        val out = FloatArray((0.25 * rate).toInt())
        val rnd = Random(71)
        val clack = tone(rate, 0.04) { t -> ((rnd.nextDouble() * 2 - 1) * 0.7 + sin(2 * PI * 3200 * t) * 0.3) * exp(-t * 150) }
        mixAt(out, clack, 0, 0.9f)
        mixAt(out, clack, (0.09 * rate).toInt(), 0.6f)
        return out
    }

    /** Heartbeat: lub-dub, twice. */
    private fun heartbeat(rate: Int): FloatArray {
        val out = FloatArray((1.7 * rate).toInt())
        val beat = { f: Double -> tone(rate, 0.18) { t -> sin(2 * PI * f * t) * exp(-t * 25) * minOf(1.0, t * 300) } }
        for (k in 0..1) {
            mixAt(out, beat(55.0), (k * 0.85 * rate).toInt(), 1f)
            mixAt(out, beat(48.0), ((k * 0.85 + 0.22) * rate).toInt(), 0.7f)
        }
        return out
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
