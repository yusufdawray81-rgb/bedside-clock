package com.dawray.edity.plan

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Finds the quiet gaps in a clip's sound and cuts them out of the timeline.
 * Edi's "Remove pauses" job uses this; it needs no transcript, so it's instant.
 */
object Pauses {
    /** Loudness (dBFS) of each [frame]-sample block. */
    fun levels(samples: FloatArray, frame: Int): DoubleArray = DoubleArray(samples.size / frame) { i ->
        var sum = 0.0
        for (j in i * frame until (i + 1) * frame) sum += samples[j] * samples[j].toDouble()
        val rms = sqrt(sum / frame)
        if (rms <= 1e-9) -120.0 else 20 * log10(rms)
    }

    /** Quiet means 30 dB under the loud parts (the 90th percentile), never above -35 dBFS. */
    fun threshold(levels: DoubleArray): Double {
        if (levels.isEmpty()) return -50.0
        val sorted = levels.sorted()
        val loud = sorted[((sorted.size - 1) * 0.9).toInt()]
        return minOf(loud - 30, -35.0).coerceAtLeast(-70.0)
    }

    /**
     * Quiet stretches longer than [minGap] seconds, in seconds, each shrunk by
     * [pad] at both ends so words keep their breath.
     */
    fun find(levels: DoubleArray, framesPerSecond: Double, threshold: Double = threshold(levels), minGap: Double = 0.6, pad: Double = 0.12): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        var start = -1
        for (i in 0..levels.size) {
            val quiet = i < levels.size && levels[i] < threshold
            if (quiet && start < 0) start = i
            if (!quiet && start >= 0) {
                val a = start / framesPerSecond
                val b = i / framesPerSecond
                if (b - a >= minGap) {
                    // Keep the very start and end of the clip as they are trimmed by pad too.
                    out += (a + pad) to (b - pad)
                }
                start = -1
            }
        }
        return out
    }

    /** Cuts the quiet ranges (source time, per source id) out of every clip. Parts under 0.1 s are dropped. */
    fun remove(plan: EditPlan, silences: Map<String, List<Pair<Double, Double>>>): EditPlan {
        val segs = plan.segments.flatMap { seg ->
            var parts = listOf(seg.`in` to seg.out)
            for ((a, b) in silences[seg.src].orEmpty()) {
                parts = parts.flatMap { (s, e) ->
                    if (b <= s || a >= e) listOf(s to e) else listOf(s to max(s, a), minOf(e, b) to e)
                }
            }
            parts.filter { (s, e) -> e - s >= 0.1 }.map { (s, e) -> seg.copy(`in` = s, out = e) }
        }
        return if (segs.isEmpty()) plan else plan.copy(segments = segs)
    }
}
