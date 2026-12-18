package com.dawray.edity.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Tempo and beat grid of a music track. */
data class BeatGrid(val bpm: Double, val firstBeat: Double) {
    val period: Double get() = 60.0 / bpm

    /** Beat times from [from] to [to] seconds (track time). */
    fun beats(from: Double, to: Double): List<Double> {
        if (bpm <= 0) return emptyList()
        var k = kotlin.math.ceil((from - firstBeat) / period).toInt()
        val out = mutableListOf<Double>()
        while (true) {
            val t = firstBeat + k * period
            if (t > to) break
            if (t >= from) out += t
            k++
        }
        return out
    }
}

/**
 * On-device beat detection: an onset-strength curve (rises in short-term
 * energy), tempo by autocorrelation between 70 and 180 BPM, and the beat
 * phase that lines up best with the onsets. Assumes a steady tempo, which
 * suits background music.
 */
object Beats {
    const val HOP = 0.01 // 10 ms frames

    fun detect(audio: FloatArray, rate: Int): BeatGrid {
        val onset = onsetCurve(audio, rate)
        if (onset.size < 400) return BeatGrid(0.0, 0.0)
        val fps = 1.0 / HOP
        val minLag = (fps * 60 / 180).toInt()
        val maxLag = (fps * 60 / 70).toInt()
        var bestLag = minLag
        var best = -1.0
        for (lag in minLag..maxLag) {
            var s = 0.0
            for (i in lag until onset.size) s += onset[i] * onset[i - lag]
            // Gentle preference for tempos near 120 BPM, which breaks half/double ties.
            val bpm = 60 * fps / lag
            val weight = kotlin.math.exp(-0.5 * (kotlin.math.ln(bpm / 120.0) / 0.6).let { it * it })
            s *= weight
            if (s > best) { best = s; bestLag = lag }
        }
        // Refine the lag to a fraction of a frame with a parabola through the peak.
        val bpm = 60 * fps / refine(onset, bestLag)
        val period = 60.0 / bpm
        // Phase: shift that collects the most onset energy on the grid.
        val steps = 40
        var bestPhase = 0.0
        var bestScore = -1.0
        for (p in 0 until steps) {
            val phase = period * p / steps
            var s = 0.0
            var t = phase
            while (t < onset.size * HOP) {
                val i = (t / HOP).toInt()
                if (i < onset.size) s += onset[i] + 0.5 * (onset.getOrElse(i - 1) { 0.0 } + onset.getOrElse(i + 1) { 0.0 })
                t += period
            }
            if (s > bestScore) { bestScore = s; bestPhase = phase }
        }
        return BeatGrid(bpm, bestPhase)
    }

    private fun refine(onset: DoubleArray, lag: Int): Double {
        fun ac(l: Int): Double { var s = 0.0; for (i in l until onset.size) s += onset[i] * onset[i - l]; return s }
        val a = ac(lag - 1); val b = ac(lag); val c = ac(lag + 1)
        val denom = a - 2 * b + c
        return if (abs(denom) < 1e-12) lag.toDouble() else lag + 0.5 * (a - c) / denom
    }

    /** Half-wave rectified rise in log energy, per 10 ms frame, with the local mean removed. */
    fun onsetCurve(audio: FloatArray, rate: Int): DoubleArray {
        val hop = (rate * HOP).toInt().coerceAtLeast(1)
        val frames = audio.size / hop
        val energy = DoubleArray(frames) { f ->
            var s = 0.0
            for (i in f * hop until (f + 1) * hop) s += audio[i] * audio[i]
            kotlin.math.ln(1e-6 + sqrt(s / hop))
        }
        val rise = DoubleArray(frames) { if (it == 0) 0.0 else max(0.0, energy[it] - energy[it - 1]) }
        val window = 20
        return DoubleArray(frames) { i ->
            val from = max(0, i - window)
            val to = minOf(frames - 1, i + window)
            var mean = 0.0
            for (j in from..to) mean += rise[j]
            max(0.0, rise[i] - mean / (to - from + 1))
        }
    }

    /**
     * Picks where in the track to start so that as many cuts as possible land
     * on a beat. Tries every 10 ms within one beat of [preferredStart].
     */
    fun bestOffset(grid: BeatGrid, cuts: List<Double>, preferredStart: Double): Double {
        if (grid.bpm <= 0 || cuts.isEmpty()) return preferredStart
        var best = preferredStart
        var bestScore = Double.MAX_VALUE
        var off = preferredStart
        while (off < preferredStart + grid.period) {
            var score = 0.0
            for (c in cuts) {
                val t = off + c - grid.firstBeat
                val r = ((t % grid.period) + grid.period) % grid.period
                score += minOf(r, grid.period - r)
            }
            if (score < bestScore) { bestScore = score; best = off }
            off += 0.01
        }
        return best
    }

    /** Moves [t] onto the nearest beat if one is within [window] seconds. Beat times are in video time. */
    fun snap(t: Double, beats: List<Double>, window: Double = 0.12): Double {
        val nearest = beats.minByOrNull { abs(it - t) } ?: return t
        return if (abs(nearest - t) <= window) nearest else t
    }
}
