package com.dawray.edity.look

import com.dawray.edity.plan.Grade

/** A filter is a set of slider moves with a name. */
data class Filter(val id: String, val name: String, val brightness: Double = 0.0, val contrast: Double = 0.0, val saturation: Double = 0.0, val warmth: Double = 0.0)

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
        return times(contrast, m)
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
