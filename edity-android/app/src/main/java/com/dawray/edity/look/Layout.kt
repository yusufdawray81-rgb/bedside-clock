package com.dawray.edity.look

import kotlinx.serialization.Serializable

/** A box in output-frame fractions: 0..1 left to right and top to bottom. */
@Serializable
data class Box(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2

    fun overlaps(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom
    fun inside(o: Box) = left >= o.left - 1e-9 && right <= o.right + 1e-9 && top >= o.top - 1e-9 && bottom <= o.bottom + 1e-9
    fun union(o: Box) = Box(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))
    fun grow(f: Double) = Box(left - width * f, top - height * f, right + width * f, bottom + height * f)
}

/** Where the caption and hook go on screen. */
@Serializable
data class Placement(val captionY: Double, val hookTop: Double)

/**
 * PRD layout rules: captions, title and photos stay inside the safe zone
 * (13-87% width, 15-85% height) and nothing sits on the face.
 */
object Layout {
    val SAFE = Box(0.13, 0.15, 0.87, 0.85)
    const val CAPTION_H = 0.10
    const val HOOK_H = 0.13
    private val captionCandidates = listOf(0.66, 0.72, 0.78, 0.60, 0.55, 0.36, 0.30, 0.22)
    // Above the head first; if the face fills the top, under the captions.
    private val hookCandidates = listOf(0.15, 0.20, 0.25, 0.72, 0.60, 0.68, 0.40)

    fun captionBox(y: Double) = Box(SAFE.left, y - CAPTION_H / 2, SAFE.right, y + CAPTION_H / 2)
    fun hookBox(top: Double) = Box(SAFE.left, top, SAFE.right, top + HOOK_H)

    /** Picks the first spot (in order of preference) that is in the safe zone and clear of every face. */
    fun place(faces: List<Box>): Placement {
        val keepOut = faces.map { it.grow(0.08) }
        fun clear(b: Box) = b.inside(SAFE) && keepOut.none { it.overlaps(b) }
        // Best caption spot first, then the best hook spot that fits with it.
        for (captionY in captionCandidates.filter { clear(captionBox(it)) }) {
            val caption = captionBox(captionY)
            val hookTop = hookCandidates.firstOrNull { clear(hookBox(it)) && !hookBox(it).overlaps(caption) }
            if (hookTop != null) return Placement(captionY, hookTop)
        }
        // Face fills the screen: keep the defaults (still inside the safe zone).
        return Placement(captionCandidates.first(), hookCandidates.first())
    }

    /**
     * Maps a face box found in a source frame (fractions of that frame) into the
     * output frame, given that the source is scaled to fill and centre-cropped.
     */
    fun toOutput(face: Box, srcW: Int, srcH: Int, outW: Int, outH: Int, centerX: Double = 0.5): Box {
        val scale = maxOf(outW.toDouble() / srcW, outH.toDouble() / srcH)
        // The crop is centred on [centerX] (a fraction of the source width), never past its edges.
        val dx = (outW / 2.0 - centerX * srcW * scale).coerceIn(outW - srcW * scale, 0.0)
        val dy = (outH - srcH * scale) / 2
        fun x(f: Double) = ((f * srcW * scale + dx) / outW).coerceIn(0.0, 1.0)
        fun y(f: Double) = ((f * srcH * scale + dy) / outH).coerceIn(0.0, 1.0)
        return Box(x(face.left), y(face.top), x(face.right), y(face.bottom))
    }

    /**
     * Where to centre the crop on wide footage so the face is in the middle of
     * a vertical frame, kept so the crop never runs off the picture. Null when
     * the footage isn't clearly wider than the output (nothing to gain).
     */
    fun cropCenter(faceCx: Double, srcW: Int, srcH: Int, outW: Int, outH: Int): Double? {
        if (srcW <= 0 || srcH <= 0) return null
        val srcAspect = srcW.toDouble() / srcH
        val outAspect = outW.toDouble() / outH
        if (srcAspect < outAspect * 1.2) return null
        val visible = outAspect / srcAspect
        return faceCx.coerceIn(visible / 2, 1 - visible / 2)
    }
}
