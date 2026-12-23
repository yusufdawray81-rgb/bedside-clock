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
    fun plan(style: FramingStyle, cuts: List<Double>, phrases: List<Double>, duration: Double, hookEnd: Double, anchor: Pair<Double, Double>,
        /** Where the eyes are in one shot, if known: people move between takes, and the next shot should pull them back to the same spot. */
        eyesIn: ((Double, Double) -> Pair<Double, Double>?)? = null,
    ): List<Zoom> {
        val starts = shots(cuts, phrases, duration, style.shot.coerceIn(0.8, 12.0))
        val scales = style.scales.map { it.coerceIn(1.0, 1.4) }.ifEmpty { listOf(1.0) }
        return starts.mapIndexedNotNull { i, s ->
            val d = (starts.getOrNull(i + 1) ?: duration) - s
            val scale = scales[i % scales.size]
            val eyes = eyesIn?.invoke(s, s + d) ?: anchor
            val off = maxOf(kotlin.math.abs(eyes.first - anchor.first), kotlin.math.abs(eyes.second - anchor.second))
            when {
                d < 0.05 -> null
                // The hook builds: the first shot creeps from wide, so there's movement from frame one.
                i == 0 && style.pushOpening && hookEnd > 0 ->
                    Zoom(t = r(s), d = r(d), scale = r(1.0 + (scales.max() - 1.0) * 0.5), cx = r(eyes.first), cy = r(eyes.second), ease = Zooms.PUSH, from = 1.0)
                // The whole picture can't slide, so a wide shot that sits off comes in a touch to make room.
                scale < 1.01 -> if (off < 0.018) null else held(s, d, (1.0 + off * 1.6).coerceAtMost(1.1), eyes, anchor)
                else -> held(s, d, scale, eyes, anchor)
            }
        }
    }

    /** A shot at [scale] that lands the [eyes] on [target], as near as the edges of the picture allow. */
    private fun held(t: Double, d: Double, scale: Double, eyes: Pair<Double, Double>, target: Pair<Double, Double>): Zoom {
        // Zooming about c puts a point e at c + (e - c) * scale; this is the c that puts the eyes on the target.
        fun about(e: Double, to: Double) = ((to - e * scale) / (1 - scale)).coerceIn(0.0, 1.0)
        return Zoom(t = r(t), d = r(d), scale = r(scale), cx = r(about(eyes.first, target.first)), cy = r(about(eyes.second, target.second)), ease = Zooms.CUT)
    }

    private fun r(x: Double) = Math.round(x * 1000) / 1000.0
}
