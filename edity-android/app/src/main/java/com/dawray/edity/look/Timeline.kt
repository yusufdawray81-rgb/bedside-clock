package com.dawray.edity.look

import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Word

/** A kept word placed on the finished video's timeline (seconds). */
data class TimedWord(val text: String, val start: Double, val end: Double, val emphasis: Boolean, val index: Int)

/**
 * Maps source time to the finished video's time. Words in the plan are in
 * source time; captions, the hook and zooms are in output time.
 */
class Timeline(private val plan: EditPlan) {
    /** Where each kept segment starts in the finished video. */
    val segmentStarts: List<Double> = plan.segments.runningFold(0.0) { acc, s -> acc + s.length }.dropLast(1)

    val duration: Double get() = plan.duration

    /** Output time for a moment in a source, or null if that moment was cut. */
    fun toOutput(src: String, t: Double): Double? {
        plan.segments.forEachIndexed { i, s ->
            if (s.src == src && t >= s.`in` - 1e-6 && t <= s.out + 1e-6) return segmentStarts[i] + (t - s.`in`) / s.speed
        }
        return null
    }

    /** Kept words in play order, on the output timeline. Index is the word's position in plan.words. */
    fun words(): List<TimedWord> = plan.words.withIndex()
        .filter { (_, w) -> w.cut == null }
        .mapNotNull { (i, w) -> timed(i, w) }
        .sortedBy { it.start }

    private fun timed(i: Int, w: Word): TimedWord? {
        val at = plan.segments.indexOfFirst { it.src == w.src && w.t >= it.`in` - 1e-6 && w.t <= it.out + 1e-6 }
        if (at < 0) return null
        val s = plan.segments[at]
        val start = segmentStarts[at] + (w.t - s.`in`) / s.speed
        val end = toOutput(w.src, w.end) ?: (start + w.d / s.speed)
        return TimedWord(w.text, start, maxOf(end, start + 0.05), w.emphasis, i)
    }
}
