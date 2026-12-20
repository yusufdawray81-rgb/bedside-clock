package com.dawray.edity.presets

import com.dawray.edity.plan.Transition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * What a transition does to the frame at one moment. A transition sits on a
 * cut at output time t and runs from t - d/2 to t + d/2, so it hides the cut.
 * Shared by the preview and the export, so both move the same way.
 */
data class TransitionFrame(
    val scale: Double = 1.0,
    /** Degrees, clockwise. */
    val rotation: Double = 0.0,
    /** Slide as a fraction of the frame width / height. */
    val dx: Double = 0.0,
    val dy: Double = 0.0,
    /** A colour wash over the frame: 0xRRGGBB and how strong (0..1). */
    val wash: Int = 0xFFFFFF,
    val washAlpha: Double = 0.0,
    /** 0..1: how strong the glitch bars are. */
    val glitch: Double = 0.0,
) {
    val isIdentity: Boolean get() = this == NONE

    companion object {
        val NONE = TransitionFrame()
    }
}

object TransitionMath {
    /** The transition playing at [t], if any. */
    fun active(transitions: List<Transition>, t: Double): Transition? =
        transitions.firstOrNull { it.kind != "cut" && it.d > 0 && abs(t - it.t) < it.d / 2 }

    fun at(transitions: List<Transition>, t: Double): TransitionFrame {
        val tr = active(transitions, t) ?: return TransitionFrame.NONE
        // -1 at the start, 0 on the cut, 1 at the end.
        val u = ((t - tr.t) / (tr.d / 2)).coerceIn(-1.0, 1.0)
        // 1 on the cut, 0 at both ends: a smooth bump.
        val bump = (1 + kotlin.math.cos(PI * u)) / 2
        return when (tr.kind) {
            "flash" -> TransitionFrame(wash = 0xFFFFFF, washAlpha = bump * 0.95, scale = 1 + 0.04 * bump)
            "dip_black" -> TransitionFrame(wash = 0x000000, washAlpha = bump)
            // One video stream can't show two shots at once, so a dissolve is a soft half-dip through dark.
            "dissolve" -> TransitionFrame(wash = 0x101010, washAlpha = bump * 0.55, scale = 1 + 0.02 * bump)
            // Zooms into the cut, then lands on the new shot from a little too close.
            "zoom_in" -> TransitionFrame(scale = if (u < 0) 1 + 0.35 * ease(u + 1) else 1 + 0.35 * (1 - ease(u)))
            "zoom_out" -> TransitionFrame(scale = if (u < 0) 1 + 0.1 * ease(u + 1) else 1.3 - 0.3 * ease(u))
            "whip_left" -> TransitionFrame(dx = whip(u, -1.0), scale = 1 + 0.4 * bump, wash = 0xFFFFFF, washAlpha = 0.25 * bump)
            "whip_right" -> TransitionFrame(dx = whip(u, 1.0), scale = 1 + 0.4 * bump, wash = 0xFFFFFF, washAlpha = 0.25 * bump)
            "shake" -> TransitionFrame(
                dx = sin(u * 9 * PI) * 0.03 * bump,
                dy = sin(u * 7 * PI + 1) * 0.02 * bump,
                rotation = sin(u * 5 * PI) * 2.0 * bump,
                scale = 1 + 0.06 * bump,
            )
            "spin" -> TransitionFrame(rotation = if (u < 0) 180 * ease(u + 1) else -180 * (1 - ease(u)), scale = 1 + 0.5 * bump)
            "glitch" -> TransitionFrame(glitch = bump, dx = if (bump > 0.3) sin(t * 97) * 0.02 else 0.0)
            "blur_zoom" -> TransitionFrame(scale = 1 + 0.25 * bump, wash = 0xFFFFFF, washAlpha = 0.35 * bump)
            else -> TransitionFrame.NONE
        }
    }

    /** Slides the old shot out one way and the new shot in from the other side. */
    private fun whip(u: Double, dir: Double): Double = if (u < 0) dir * ease(u + 1) * 0.15 else -dir * (1 - ease(u)) * 0.15

    private fun ease(x: Double): Double {
        val c = x.coerceIn(0.0, 1.0)
        return c * c * (3 - 2 * c)
    }
}
