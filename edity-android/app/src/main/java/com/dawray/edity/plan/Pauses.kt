package com.dawray.edity.plan

import com.dawray.edity.edit.TimelineOps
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

    /**
     * Cuts the quiet ranges (source time, per source id) out of every clip. Parts under 0.1 s
     * are dropped. Text, photos, zooms and the title move with the footage they sit on.
     */
    fun remove(plan: EditPlan, silences: Map<String, List<Pair<Double, Double>>>): EditPlan {
        var next = plan
        for (i in plan.segments.indices.reversed()) {
            val seg = plan.segments[i]
            var parts = listOf(seg.`in` to seg.out)
            for ((a, b) in silences[seg.src].orEmpty()) {
                parts = parts.flatMap { (s, e) ->
                    if (b <= s || a >= e) listOf(s to e) else listOf(s to max(s, a), minOf(e, b) to e)
                }
            }
            parts = parts.filter { (s, e) -> e - s >= 0.1 }
            // What goes, last first, so earlier times stay right while things move.
            val edges = listOf(seg.`in`) + parts.flatMap { listOf(it.first, it.second) } + seg.out
            val start = TimelineOps.starts(plan)[i]
            for ((a, b) in edges.chunked(2).map { it[0] to it[1] }.filter { (a, b) -> b - a > 1e-9 }.reversed()) {
                next = TimelineOps.ripple(next, start + (b - seg.`in`) / seg.speed, -(b - a) / seg.speed)
            }
            next = next.copy(segments = next.segments.take(i) + parts.map { (s, e) -> seg.copy(`in` = s, out = e) } + next.segments.drop(i + 1))
        }
        return if (next.segments.isEmpty()) plan else next
    }
}
