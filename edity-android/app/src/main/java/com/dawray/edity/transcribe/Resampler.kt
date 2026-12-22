package com.dawray.edity.transcribe

/** Streaming linear resampler to a fixed output rate. */
class Resampler(private val outRate: Int) {
    private var data = FloatArray(outRate * 60)
    var size = 0
        private set
    private var inCount = 0L
    private var prev = 0f

    fun push(sample: Float, inRate: Int) {
        // Output sample k sits at input position k * inRate / outRate.
        while (true) {
            val pos = size.toDouble() * inRate / outRate
            if (pos > inCount) break
            val frac = (pos - (inCount - 1)).toFloat().coerceIn(0f, 1f)
            add(if (inCount == 0L) sample else prev + (sample - prev) * frac)
        }
        prev = sample
        inCount++
    }

    private fun add(v: Float) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = v
    }

    fun result(): FloatArray = data.copyOf(size)
}
