package com.dawray.edity.plan

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Where there is really a voice in a clip, measured from the sound itself.
 *
 * Speech-to-text gives good words but poor times: it stretches a word across
 * the silence next to it, so gaps between words look shorter than they are
 * (one test found 1 pause of 13 from word times, and all 13 from the sound).
 * So pauses always come from here, and word times are moved onto the sound.
 */
object Speech {
    /** Seconds per measuring step. */
    const val HOP = 0.01

    /** A stretch of sound with no real pause in it, in source seconds. */
    data class Span(val start: Double, val end: Double) {
        val length: Double get() = end - start
    }

    /** Loudness in dBFS every [HOP] seconds, each over a 20 ms window. */
    fun levels(samples: FloatArray, rate: Int): DoubleArray {
        val hop = max(1, (rate * HOP).toInt())
        val n = samples.size / hop
        return DoubleArray(n) { i ->
            val a = max(0, i * hop - hop / 2)
            val b = min(samples.size, i * hop + hop + hop / 2)
            var sum = 0.0
            for (j in a until b) sum += samples[j] * samples[j].toDouble()
            val rms = sqrt(sum / (b - a))
            if (rms <= 1e-6) -120.0 else 20 * log10(rms)
        }
    }

    /** The line between room noise and voice for this clip, in dBFS. */
    fun threshold(levels: DoubleArray): Double {
        if (levels.isEmpty()) return -45.0
        val s = levels.sorted()
        fun pct(p: Double) = s[((s.size - 1) * p).toInt()]
        val voice = pct(0.90)
        val floor = max(pct(0.08), -80.0)
        // A third of the way up from the room noise, but 18 to 34 dB under the voice.
        return (floor + (voice - floor) * 0.36).coerceIn(voice - 34, voice - 18)
    }

    /**
     * Stretches of voice. Sounds shorter than [minSound] (a click, a mouse) are
     * dropped; silences shorter than [minSilence] (the stop inside "p" or "t")
     * don't split a stretch. Quiet starts and tails of words are kept by walking
     * outwards while the sound is still clearly above the room.
     */
    fun spans(levels: DoubleArray, threshold: Double = threshold(levels), minSilence: Double = 0.12, minSound: Double = 0.07): List<Span> {
        if (levels.isEmpty()) return emptyList()
        val raw = mutableListOf<IntArray>()
        var start = -1
        for (i in 0..levels.size) {
            val on = i < levels.size && levels[i] >= threshold
            if (on && start < 0) start = i
            if (!on && start >= 0) { raw += intArrayOf(start, i); start = -1 }
        }
        // Soft edges: "s", "f" and breathy endings sit up to 9 dB under the line.
        val soft = threshold - 9
        raw.forEachIndexed { k, r ->
            val lo = if (k == 0) 0 else raw[k - 1][1]
            val hi = if (k == raw.lastIndex) levels.size else raw[k + 1][0]
            var a = r[0]; var b = r[1]
            while (a > lo && r[0] - a < 10 && levels[a - 1] >= soft) a--
            while (b < hi && b - r[1] < 14 && levels[b] >= soft) b++
            r[0] = a; r[1] = b
        }
        val merged = mutableListOf<IntArray>()
        for (r in raw) {
            val last = merged.lastOrNull()
            if (last != null && (r[0] - last[1]) * HOP < minSilence) last[1] = max(last[1], r[1]) else merged += r
        }
        return merged.filter { (it[1] - it[0]) * HOP >= minSound }.map { Span(it[0] * HOP, it[1] * HOP) }
    }

    /** About how long a word takes to say, from its letters. */
    fun expected(text: String): Double = (0.10 + 0.055 * text.count { it.isLetterOrDigit() }).coerceIn(0.12, 0.9)

    /**
     * Moves word times onto the sound: a word that was stretched over a silence
     * is put on the side it was really said on, and no word starts or ends in
     * silence. [spans] are the voice stretches of the words' clip.
     */
    fun align(words: List<Word>, spans: List<Span>): List<Word> {
        if (words.isEmpty() || spans.isEmpty()) return words
        val home = IntArray(words.size)
        var from = 0
        words.forEachIndexed { i, w ->
            var best = -1
            var bestScore = -Double.MAX_VALUE
            for (k in from until spans.size) {
                val s = spans[k]
                if (s.start > w.end + 1.0) break
                val inside = min(w.end, s.end) - max(w.t, s.start)
                // Sound under the word counts for it; distance counts against it.
                val score = if (inside > 0) min(inside, expected(w.text)) + fits(w, s) else max(inside, -2.0)
                if (score > bestScore + 1e-9) { bestScore = score; best = k }
            }
            if (best < 0) best = from
            home[i] = best
            from = best
        }
        val out = words.toMutableList()
        var i = 0
        while (i < words.size) {
            var j = i
            while (j + 1 < words.size && home[j + 1] == home[i]) j++
            place(words, i, j, spans[home[i]], out)
            i = j + 1
        }
        return out
    }

    /** A little extra for a stretch that the word starts or ends close to. */
    private fun fits(w: Word, s: Span): Double {
        val near = min(abs(w.t - s.start), abs(w.end - s.end))
        return 0.08 * (1 - min(near, 0.4) / 0.4)
    }

    /** Lays words [a]..[b] out inside their stretch, keeping the times speech-to-text gave where they already fit. */
    private fun place(words: List<Word>, a: Int, b: Int, s: Span, out: MutableList<Word>) {
        val n = b - a + 1
        // Starts, held inside the stretch and in order.
        val starts = DoubleArray(n) { words[a + it].t.coerceIn(s.start, s.end) }
        val slack = 0.12
        if (starts[0] - s.start < slack || words[a].t < s.start) starts[0] = s.start
        val need = DoubleArray(n) { min(expected(words[a + it].text) * 0.45, s.length / n) }
        for (k in 1 until n) starts[k] = max(starts[k], starts[k - 1] + need[k - 1])
        var limit = s.end
        for (k in n - 1 downTo 0) {
            starts[k] = min(starts[k], limit - need[k])
            limit = starts[k]
        }
        // The first word owns any sound before it: there's no other word to own it.
        starts[0] = max(s.start, min(starts[0], starts[0]))
        for (k in 0 until n) {
            val w = words[a + k]
            val next = if (k + 1 < n) starts[k + 1] else s.end
            val rawEnd = w.end.coerceIn(starts[k] + need[k] * 0.5, max(next, starts[k] + 0.02))
            // The last word runs to the end of the sound, unless something else follows it for a while.
            val end = if (k == n - 1) (if (s.end - rawEnd < 0.45 || w.end > s.end) s.end else rawEnd) else min(rawEnd, next)
            out[a + k] = w.copy(t = r3(starts[k]), d = r3(max(0.02, end - starts[k])))
        }
    }

    /** The quietest moment between [from] and [to] seconds (the best place to cut), or the middle. */
    fun quietest(levels: DoubleArray, from: Double, to: Double): Double {
        val a = (from / HOP).toInt().coerceIn(0, levels.size)
        val b = (to / HOP).toInt().coerceIn(a, levels.size)
        if (b - a < 1) return (from + to) / 2
        var best = a
        for (i in a until b) if (levels[i] < levels[best] - 1e-9) best = i
        return best * HOP + HOP / 2
    }

    private fun r3(x: Double) = Math.round(x * 1000) / 1000.0
}
