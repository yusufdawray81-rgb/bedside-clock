package com.dawray.edity.transcribe

/** Streaming linear resampler to a fixed output rate. */
class Resampler(private val outRate: Int) {
    private var data = FloatArray(outRate * 60)

    /** Samples made since the start, taken or not. */
    var size = 0
        private set
    private var taken = 0

    /** Samples made but not yet [take]n. */
    val waiting: Int get() = size - taken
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
        if (waiting == data.size) data = data.copyOf(data.size * 2)
        data[waiting] = v
        size++
    }

    fun result(): FloatArray = data.copyOf(waiting)

    /** Hands over what is ready and forgets it. */
    fun take(): FloatArray = result().also { taken = size }
}
