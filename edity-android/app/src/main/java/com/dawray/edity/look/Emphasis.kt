package com.dawray.edity.look

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Finds emphasis words offline: words said noticeably louder than the words
 * around them, plus numbers and words ending in "!". Short filler-ish words
 * ("the", "and") never count.
 */
object Emphasis {
    private val skip = setOf("the", "and", "but", "that", "this", "with", "from", "have", "just", "your", "you're", "they", "then", "what")

    /** RMS loudness in dB of [audio] (at [rate] Hz) between [from] and [to] seconds. */
    fun loudnessDb(audio: FloatArray, rate: Int, from: Double, to: Double): Double {
        val a = (from * rate).toInt().coerceIn(0, audio.size)
        val b = (to * rate).toInt().coerceIn(a, audio.size)
        if (b <= a) return -100.0
        var sum = 0.0
        for (i in a until b) sum += audio[i] * audio[i]
        return 20 * log10(sqrt(sum / (b - a)) + 1e-9)
    }

    /**
     * Returns true for each word that should be emphasised. [db] is each word's
     * loudness; a word must beat the median of its 9 neighbours by [marginDb].
     */
    fun pick(texts: List<String>, db: List<Double>, marginDb: Double = 3.0): List<Boolean> = texts.indices.map { i ->
        val word = texts[i].trim()
        val clean = word.lowercase().filter { it.isLetterOrDigit() }
        if (clean.isEmpty()) return@map false
        if (clean.any { it.isDigit() } || word.endsWith("!")) return@map true
        if (clean.length < 4 || clean in skip) return@map false
        val from = (i - 4).coerceAtLeast(0)
        val to = (i + 4).coerceAtMost(texts.size - 1)
        val neighbours = (from..to).filter { it != i }.map { db[it] }.sorted()
        if (neighbours.isEmpty()) return@map false
        db[i] >= neighbours[neighbours.size / 2] + marginDb
    }
}
