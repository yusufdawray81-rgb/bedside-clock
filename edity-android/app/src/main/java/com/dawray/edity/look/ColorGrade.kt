package com.dawray.edity.look

import com.dawray.edity.plan.Grade

/** A filter is a set of slider moves with a name. */
data class Filter(
    val id: String,
    val name: String,
    val brightness: Double = 0.0,
    val contrast: Double = 0.0,
    val saturation: Double = 0.0,
    val warmth: Double = 0.0,
    /** Per-channel gain (r, g, b), like a LUT's highlights tint. */
    val gain: List<Double> = listOf(1.0, 1.0, 1.0),
    /** Per-channel lift (r, g, b), like a LUT's shadows tint; also fades blacks. */
    val lift: List<Double> = listOf(0.0, 0.0, 0.0),
)

/**
 * Turns the Adjust sliders and a filter into one 4x4 colour matrix. The GPU
 * applies it to every pixel as matrix * (r, g, b, 1), in preview and export alike.
 */
object ColorGrade {
    val filters = listOf(
        Filter("none", "None"),
        Filter("warm", "Warm", warmth = 0.6, saturation = 0.1),
        Filter("cool", "Cool", warmth = -0.6),
        Filter("vivid", "Vivid", saturation = 0.45, contrast = 0.2),
        Filter("film", "Film", warmth = 0.35, contrast = 0.15, saturation = -0.15),
        Filter("fade", "Fade", contrast = -0.35, brightness = 0.08, saturation = -0.25),
        Filter("mono", "Mono", saturation = -1.0),
        Filter("noir", "Noir", saturation = -1.0, contrast = 0.45, brightness = -0.05),
        // Film-style looks, built as colour matrices so preview and export match exactly.
        Filter("teal_orange", "Teal & orange", contrast = 0.2, saturation = 0.15, gain = listOf(1.08, 1.0, 0.9), lift = listOf(-0.03, 0.02, 0.06)),
        Filter("golden", "Golden hour", warmth = 0.5, saturation = 0.12, contrast = 0.08, gain = listOf(1.06, 1.02, 0.9), lift = listOf(0.03, 0.015, 0.0)),
        Filter("moody", "Moody", contrast = 0.3, saturation = -0.3, brightness = -0.08, gain = listOf(0.96, 1.0, 1.04), lift = listOf(0.0, 0.01, 0.03)),
        Filter("clean_bright", "Clean bright", brightness = 0.12, contrast = 0.1, saturation = 0.1),
        Filter("cinematic", "Cinematic", contrast = 0.25, saturation = -0.1, gain = listOf(1.04, 1.0, 0.94), lift = listOf(0.0, 0.03, 0.05)),
        Filter("retro", "Retro", contrast = -0.15, saturation = -0.2, warmth = 0.4, gain = listOf(1.04, 1.0, 0.86), lift = listOf(0.06, 0.04, 0.02)),
        Filter("bleach", "Bleach", saturation = -0.55, contrast = 0.4),
        Filter("matte", "Matte", contrast = -0.25, lift = listOf(0.07, 0.07, 0.07)),
        Filter("punchy", "Punchy", saturation = 0.6, contrast = 0.35),
        Filter("cold_blue", "Cold blue", warmth = -0.7, saturation = -0.1, gain = listOf(0.92, 1.0, 1.08), lift = listOf(0.0, 0.02, 0.05)),
    )

    fun filter(id: String): Filter = filters.firstOrNull { it.id == id } ?: filters.first()

    /** The slider values after adding the filter at its intensity, each kept in -1..1. */
    fun combined(g: Grade): DoubleArray {
        val f = filter(g.filter)
        val k = g.intensity.coerceIn(0.0, 1.0)
        return doubleArrayOf(
            (g.brightness + f.brightness * k).coerceIn(-1.0, 1.0),
            (g.contrast + f.contrast * k).coerceIn(-1.0, 1.0),
            (g.saturation + f.saturation * k).coerceIn(-1.0, 1.0),
            (g.warmth + f.warmth * k).coerceIn(-1.0, 1.0),
        )
    }

    /** Row-major 4x4 matrix (rows r, g, b, a; last column is the offset). */
    fun rowMajor(g: Grade): Array<DoubleArray> {
        val (b, c, s, w) = combined(g).toList()
        // Saturation around the BT.709 luminance.
        val lr = 0.2126; val lg = 0.7152; val lb = 0.0722
        val sat = 1 + s
        var m = arrayOf(
            doubleArrayOf((1 - sat) * lr + sat, (1 - sat) * lg, (1 - sat) * lb, 0.0),
            doubleArrayOf((1 - sat) * lr, (1 - sat) * lg + sat, (1 - sat) * lb, 0.0),
            doubleArrayOf((1 - sat) * lr, (1 - sat) * lg, (1 - sat) * lb + sat, 0.0),
            doubleArrayOf(0.0, 0.0, 0.0, 1.0),
        )
        // Warmth: a touch more red, a touch less blue (or the other way).
        m = times(diag(1 + 0.12 * w, 1.0, 1 - 0.12 * w), m)
        // Contrast around mid grey, then brightness as a lift.
        val k = 1 + 0.8 * c
        val contrast = arrayOf(
            doubleArrayOf(k, 0.0, 0.0, 0.5 * (1 - k) + 0.25 * b),
            doubleArrayOf(0.0, k, 0.0, 0.5 * (1 - k) + 0.25 * b),
            doubleArrayOf(0.0, 0.0, k, 0.5 * (1 - k) + 0.25 * b),
            doubleArrayOf(0.0, 0.0, 0.0, 1.0),
        )
        m = times(contrast, m)
        // The filter's own tint: gain on each channel, then a lift (offset), at the filter's strength.
        val f = filter(g.filter)
        val q = g.intensity.coerceIn(0.0, 1.0)
        val tint = arrayOf(
            doubleArrayOf(1 + (f.gain[0] - 1) * q, 0.0, 0.0, f.lift[0] * q),
            doubleArrayOf(0.0, 1 + (f.gain[1] - 1) * q, 0.0, f.lift[1] * q),
            doubleArrayOf(0.0, 0.0, 1 + (f.gain[2] - 1) * q, f.lift[2] * q),
            doubleArrayOf(0.0, 0.0, 0.0, 1.0),
        )
        return times(tint, m)
    }

    /** The same matrix in OpenGL's column-major float layout. */
    fun columnMajor(g: Grade): FloatArray {
        val m = rowMajor(g)
        return FloatArray(16) { i -> m[i % 4][i / 4].toFloat() }
    }

    /** Applies the matrix to one colour (for tests and the filter swatches). */
    fun apply(g: Grade, r: Double, gr: Double, b: Double): DoubleArray {
        val m = rowMajor(g)
        return DoubleArray(3) { row -> (m[row][0] * r + m[row][1] * gr + m[row][2] * b + m[row][3]).coerceIn(0.0, 1.0) }
    }

    private fun diag(r: Double, g: Double, b: Double) = arrayOf(
        doubleArrayOf(r, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, g, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, b, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, 1.0),
    )

    private fun times(a: Array<DoubleArray>, b: Array<DoubleArray>) =
        Array(4) { i -> DoubleArray(4) { j -> (0 until 4).sumOf { k -> a[i][k] * b[k][j] } } }
}
