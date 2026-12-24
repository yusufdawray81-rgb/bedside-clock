package com.dawray.edity.audio

/** Finds how much later one recording is than another copy of it. */
object Align {
    /**
     * How many samples [late] lags behind [early] (0 to [most]), by sliding one
     * over the other until they match best. Looks at the loudest part, where a
     * match means something. Zero when there is nothing to compare.
     */
    fun lag(early: FloatArray, late: FloatArray, most: Int, window: Int = 24_000): Int {
        val n = minOf(early.size, late.size)
        if (n <= most + 1_000) return 0
        val length = minOf(window, n - most)
        val step = (length / 2).coerceAtLeast(1)
        val from = (0..(n - most - length) step step).maxByOrNull { s -> energy(early, s, length) } ?: 0
        if (energy(early, from, length) < 1e-6) return 0
        // Every 4th sample first, then exactly around the best of those.
        val rough = (0..most step 4).maxByOrNull { match(early, late, from, length, it, 3) } ?: 0
        return ((rough - 4).coerceAtLeast(0)..(rough + 4).coerceAtMost(most)).maxByOrNull { match(early, late, from, length, it, 1) } ?: rough
    }

    private fun energy(a: FloatArray, from: Int, length: Int): Double {
        var sum = 0.0
        for (i in from until from + length step 8) sum += a[i] * a[i]
        return sum
    }

    private fun match(a: FloatArray, b: FloatArray, from: Int, length: Int, lag: Int, step: Int): Double {
        var sum = 0.0
        for (i in from until from + length step step) sum += a[i] * b[i + lag]
        return sum
    }
}
