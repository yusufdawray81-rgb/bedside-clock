package com.dawray.edity.style

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The maths for studying a reference video, on small greyscale frames
 * ([SIZE] x [SIZE], values 0..1). Pure Kotlin so it can be unit-tested.
 */
object FrameMath {
    const val SIZE = 48

    /** Mean absolute difference between two frames (0..1). */
    fun diff(a: FloatArray, b: FloatArray): Double {
        var s = 0.0
        for (i in a.indices) s += abs(a[i] - b[i])
        return s / a.size
    }

    /**
     * How much [cur] looks like [prev] zoomed in about the centre. Returns the
     * best scale (1.0 = no zoom) and how much better it fits than no zoom
     * (0 = no better, 1 = perfect).
     */
    fun zoom(prev: FloatArray, cur: FloatArray, maxScale: Double = 1.4): Pair<Double, Double> {
        val base = diff(prev, cur)
        if (base < 1e-4) return 1.0 to 0.0
        var best = 1.0
        var bestErr = base
        var s = 1.02
        while (s <= maxScale + 1e-9) {
            val e = diff(scaled(prev, s), cur)
            if (e < bestErr) {
                bestErr = e
                best = s
            }
            s += 0.02
        }
        return best to (1 - bestErr / base)
    }

    /** [frame] zoomed in by [scale] about its centre (bilinear). */
    fun scaled(frame: FloatArray, scale: Double): FloatArray {
        val out = FloatArray(SIZE * SIZE)
        val c = (SIZE - 1) / 2.0
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val sx = c + (x - c) / scale
            val sy = c + (y - c) / scale
            val x0 = sx.toInt().coerceIn(0, SIZE - 2)
            val y0 = sy.toInt().coerceIn(0, SIZE - 2)
            val fx = (sx - x0).coerceIn(0.0, 1.0)
            val fy = (sy - y0).coerceIn(0.0, 1.0)
            val top = frame[y0 * SIZE + x0] * (1 - fx) + frame[y0 * SIZE + x0 + 1] * fx
            val bottom = frame[(y0 + 1) * SIZE + x0] * (1 - fx) + frame[(y0 + 1) * SIZE + x0 + 1] * fx
            out[y * SIZE + x] = (top * (1 - fy) + bottom * fy).toFloat()
        }
        return out
    }

    /** What changed between frames sampled every [step] seconds. */
    data class Motion(val cuts: List<Double>, val zooms: List<Double>, val zoomScales: List<Double>)

    /**
     * Finds cuts (a big change that isn't a zoom) and punch-ins (the next frame
     * is the last one zoomed in, either suddenly or over a few frames).
     */
    fun motion(frames: List<FloatArray>, step: Double): Motion {
        if (frames.size < 2) return Motion(emptyList(), emptyList(), emptyList())
        val diffs = (1 until frames.size).map { diff(frames[it - 1], frames[it]) }
        val typical = diffs.sorted()[diffs.size / 2]
        val cutLevel = max(0.08, typical * 4)
        val cuts = mutableListOf<Double>()
        val zooms = mutableListOf<Double>()
        val scales = mutableListOf<Double>()
        var creep = 1.0
        var creepStart = -1
        for (i in diffs.indices) {
            val t = (i + 1) * step
            val d = diffs[i]
            val (scale, gain) = if (d > typical * 1.5 && d > 0.01) zoom(frames[i], frames[i + 1]) else 1.0 to 0.0
            val zoomed = scale >= 1.06 && gain > 0.45
            when {
                zoomed && d > cutLevel * 0.5 -> {
                    zooms += t
                    scales += scale
                    creep = 1.0
                }
                d > cutLevel && (i == 0 || d > diffs[i - 1]) -> {
                    cuts += t
                    creep = 1.0
                }
                scale >= 1.02 && gain > 0.3 -> {
                    // Slow push-in: adds up over a few frames.
                    if (creep == 1.0) creepStart = i
                    creep *= scale
                    if (creep >= 1.08 && (i - creepStart) * step <= 2.0) {
                        zooms += creepStart * step + step
                        scales += creep
                        creep = 1.0
                    }
                }
                else -> creep = 1.0
            }
        }
        // A zoom that lands right on a cut is part of the cut.
        val realZooms = zooms.indices.filter { k -> cuts.none { abs(it - zooms[k]) < step * 0.5 } }
        return Motion(cuts, realZooms.map { zooms[it] }, realZooms.map { scales[it] })
    }

    /** Average seconds between cuts, or null if there were too few to tell. */
    fun shotLength(cuts: List<Double>, duration: Double): Double? =
        if (cuts.isEmpty()) (if (duration >= 8) duration else null) else duration / (cuts.size + 1)

    /** Saturation (0..1) and warmth (-1..1) of an RGB colour given as 0..255 channels. */
    fun saturation(r: Int, g: Int, b: Int): Double {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        return if (mx == 0) 0.0 else (mx - mn) / mx.toDouble()
    }

    fun warmth(r: Int, b: Int): Double = (r - b) / 255.0

    fun luminance(c: Int): Double = 0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)

    fun distance(a: Int, b: Int): Double {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return sqrt((dr * dr + dg * dg + db * db).toDouble())
    }
}

/** Rectangle where a picture popped up between two frames (frame fractions), or null. */
fun FrameMath.changedBox(prev: FloatArray, cur: FloatArray, face: com.dawray.edity.look.Box?): com.dawray.edity.look.Box? {
    val s = FrameMath.SIZE
    val mask = BooleanArray(s * s) { kotlin.math.abs(cur[it] - prev[it]) > 0.12f }
    val total = mask.count { it }
    if (total < s * s * 0.04) return null
    // Rows and columns with a real run of change (ignores speckles).
    val rows = (0 until s).filter { y -> (0 until s).count { x -> mask[y * s + x] } >= 3 }
    val cols = (0 until s).filter { x -> (0 until s).count { y -> mask[y * s + x] } >= 3 }
    if (rows.isEmpty() || cols.isEmpty()) return null
    val x0 = cols.first(); val x1 = cols.last() + 1
    val y0 = rows.first(); val y1 = rows.last() + 1
    val area = (x1 - x0) * (y1 - y0)
    if (area < s * s * 0.04 || area > s * s * 0.75) return null
    var inside = 0
    for (y in y0 until y1) for (x in x0 until x1) if (mask[y * s + x]) inside++
    val outside = total - inside
    if (inside < area * 0.5 || outside > (s * s - area) * 0.03) return null
    val box = com.dawray.edity.look.Box(x0.toDouble() / s, y0.toDouble() / s, x1.toDouble() / s, y1.toDouble() / s)
    if (face != null) {
        val ix = (minOf(box.right, face.right) - maxOf(box.left, face.left)).coerceAtLeast(0.0)
        val iy = (minOf(box.bottom, face.bottom) - maxOf(box.top, face.top)).coerceAtLeast(0.0)
        if (ix * iy > face.width * face.height * 0.3) return null
    }
    return box
}
