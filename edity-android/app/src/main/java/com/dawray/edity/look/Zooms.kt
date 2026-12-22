package com.dawray.edity.look

import com.dawray.edity.plan.Zoom
import kotlin.math.pow

/** Punch-in zooms on emphasis words, eased, centred on the face. */
object Zooms {
    const val EASE_IN = 0.25
    const val EASE_OUT = 0.30
    /** A smooth punch-in and back out. */
    const val EASE = "easeOutCubic"
    /** A zoom that snaps in and out, so it reads as a cut. */
    const val CUT = "cut"
    /** A slow creep over the whole shot. */
    const val PUSH = "push"

    /**
     * Chooses zooms from emphasis words, at most one every [minGap] seconds and
     * never in the hook's first [skipBefore] seconds. [scale] is clamped to the
     * PRD's 110-130%.
     */
    fun plan(
        words: List<TimedWord>,
        scale: Double,
        minGap: Double,
        videoEnd: Double,
        skipBefore: Double = 0.0,
        /** The eye point (x, y) for the clip a word comes from; the zoom keeps it still. */
        anchor: (TimedWord) -> Pair<Double, Double> = { 0.5 to 0.4 },
    ): List<Zoom> {
        val s = scale.coerceIn(1.10, 1.30)
        val zooms = mutableListOf<Zoom>()
        var lastEnd = -Double.MAX_VALUE
        for (w in words.filter { it.emphasis }.sortedBy { it.start }) {
            if (w.start < skipBefore || w.start - lastEnd < minGap) continue
            val d = minOf(1.2, videoEnd - w.start)
            if (d < EASE_IN + EASE_OUT) continue
            val (cx, cy) = anchor(w)
            zooms += Zoom(t = round(w.start), d = round(d), scale = s, cx = cx, cy = cy)
            lastEnd = w.start + d
        }
        return zooms
    }

    /** The zoom (scale, anchor) at output time [t]; scale 1.0 when no zoom is active. */
    fun at(zooms: List<Zoom>, t: Double): Triple<Double, Double, Double> {
        val z = zooms.firstOrNull { t >= it.t && t < it.t + it.d } ?: return Triple(1.0, 0.5, 0.5)
        val local = t - z.t
        if (z.ease == PUSH) return Triple(z.from + (z.scale - z.from) * (local / z.d.coerceAtLeast(0.01)).coerceIn(0.0, 1.0), z.cx, z.cy)
        val amount = when {
            z.ease == CUT -> 1.0
            local < EASE_IN -> easeOutCubic(local / EASE_IN)
            local > z.d - EASE_OUT -> easeOutCubic((z.d - local) / EASE_OUT)
            else -> 1.0
        }
        return Triple(1.0 + (z.scale - 1.0) * amount, z.cx, z.cy)
    }

    fun easeOutCubic(x: Double): Double = 1 - (1 - x.coerceIn(0.0, 1.0)).pow(3)

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
