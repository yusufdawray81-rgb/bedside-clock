package com.dawray.edity.look

import com.dawray.edity.plan.Zoom
import kotlinx.serialization.Serializable

/**
 * How a style frames its shots: each shot sits at one size and the next one at
 * another, so a jump cut looks meant. The eyes stay at the same height.
 */
@Serializable
data class FramingStyle(
    /** Picture sizes used in turn (1.0 is the whole frame). */
    val scales: List<Double> = listOf(1.0, 1.16),
    /** Seconds a shot lasts, about. */
    val shot: Double = 1.4,
    /** The opening creeps in rather than sitting still. */
    val pushOpening: Boolean = true,
)

object Framing {
    /** Shortest shot worth changing the framing for. */
    private const val MIN_SHOT = 0.7

    /**
     * Where the picture changes size: at real cuts first, then at the start of a
     * phrase inside anything that runs too long. [phrases] are caption start times.
     */
    fun shots(cuts: List<Double>, phrases: List<Double>, duration: Double, target: Double): List<Double> {
        val out = mutableListOf(0.0)
        // Real cuts close together would flicker, so tiny shots share one framing.
        for (c in cuts.sorted()) if (c - out.last() >= MIN_SHOT && duration - c >= MIN_SHOT) out += c
        val all = mutableListOf<Double>()
        val bounds = out + duration
        for (k in 0 until bounds.size - 1) {
            var t = bounds[k]
            val to = bounds[k + 1]
            all += t
            while (to - t > target * 1.6) {
                val want = t + target
                val at = phrases.filter { it > t + MIN_SHOT && it < to - MIN_SHOT }.minByOrNull { kotlin.math.abs(it - want) } ?: break
                if (at - t > target * 2.2 && phrases.none { it > t + MIN_SHOT && it < at }) { all += at; t = at; continue }
                all += at
                t = at
            }
        }
        return all
    }

    /** The zooms for a whole video, one per shot that isn't the plain wide frame. */
    fun plan(style: FramingStyle, cuts: List<Double>, phrases: List<Double>, duration: Double, hookEnd: Double, anchor: Pair<Double, Double>): List<Zoom> {
        val starts = shots(cuts, phrases, duration, style.shot.coerceIn(0.8, 12.0))
        val scales = style.scales.map { it.coerceIn(1.0, 1.4) }.ifEmpty { listOf(1.0) }
        return starts.mapIndexedNotNull { i, s ->
            val d = (starts.getOrNull(i + 1) ?: duration) - s
            val scale = scales[i % scales.size]
            when {
                d < 0.05 -> null
                // The hook builds: the first shot creeps from wide, so there's movement from frame one.
                i == 0 && style.pushOpening && hookEnd > 0 ->
                    Zoom(t = r(s), d = r(d), scale = r(1.0 + (scales.max() - 1.0) * 0.5), cx = anchor.first, cy = anchor.second, ease = Zooms.PUSH, from = 1.0)
                scale < 1.01 -> null
                else -> Zoom(t = r(s), d = r(d), scale = scale, cx = anchor.first, cy = anchor.second, ease = Zooms.CUT)
            }
        }
    }

    private fun r(x: Double) = Math.round(x * 1000) / 1000.0
}
