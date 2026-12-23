package com.dawray.edity.plan

/**
 * Finds voice that speech-to-text skipped. When someone says a line, stumbles
 * and says it again, the speech model often writes it down once, so the bad
 * take stays in the edit with no words on it. Such a stretch has far more
 * voice than words. Edity listens to it again in short pieces, which the
 * model can't skip, and the retake finder can then cut the bad take.
 */
object Relisten {
    /** Voice seconds a word can reasonably take, as a multiple of what it should take. */
    private const val SLOW = 1.5
    /** This much unexplained voice is worth a second listen. */
    private const val MISSING = 0.8

    /** Time ranges of one clip to hear again. [words] are that clip's, already moved onto the sound. */
    fun regions(words: List<Word>, spans: List<Speech.Span>): List<Speech.Span> {
        if (spans.isEmpty()) return emptyList()
        val extra = spans.map { s ->
            val said = words.filter { it.t >= s.start - 1e-3 && it.t < s.end }.sumOf { Speech.expected(it.text) }
            s.length - SLOW * said
        }.toDoubleArray()
        val out = mutableListOf<Speech.Span>()
        val used = BooleanArray(spans.size)
        while (true) {
            // The run of stretches with the most unexplained voice.
            var best = 0.0; var a = -1; var b = -1
            var sum = 0.0; var from = 0
            for (i in spans.indices) {
                if (used[i] || (i > 0 && spans[i].start - spans[i - 1].end > 2.0)) { sum = 0.0; from = if (used[i]) i + 1 else i }
                if (used[i]) continue
                if (sum <= 0) { sum = 0.0; from = i }
                sum += extra[i]
                if (sum > best) { best = sum; a = from; b = i }
            }
            if (a < 0 || best < MISSING) break
            out += Speech.Span(spans[a].start, spans[b].end)
            for (i in a..b) used[i] = true
        }
        return out.sortedBy { it.start }
    }

    /** Splits a range into pieces of about 2 to 4 seconds, only ever at a pause. */
    fun pieces(region: Speech.Span, spans: List<Speech.Span>): List<Speech.Span> {
        val inside = spans.filter { it.end > region.start && it.start < region.end }
        val out = mutableListOf<Speech.Span>()
        for (s in inside) {
            val last = out.lastOrNull()
            if (last != null && last.length < 2.0 && s.end - last.start <= 4.5) out[out.size - 1] = Speech.Span(last.start, s.end) else out += s
        }
        return out
    }

    private val invented = setOf("thank you", "thanks for watching", "thank you for watching", "you", "bye", "goodbye", "please subscribe", "subtitles by the amaraorg community")

    /**
     * Puts what was heard the second time in place of the words that were
     * there. [again] has source times. Pieces where the model made something
     * up (it says "Thank you." to noise) keep what they had.
     */
    fun merge(words: List<Word>, piece: Speech.Span, again: List<Word>): List<Word> {
        val said = again.joinToString(" ") { CleanCut.normalize(it.text) }.trim()
        if (said.isEmpty() || said in invented) return words
        val src = again.first().src
        val old = words.filter { it.src == src && it.t >= piece.start - 1e-3 && it.t < piece.end }
        if (again.size < old.size) return words
        val rest = words.filterNot { w -> old.any { it === w } }
        val at = rest.indexOfFirst { it.src == src && it.t >= piece.end - 1e-3 }.let { i ->
            if (i >= 0) i else (rest.indexOfLast { it.src == src } + 1).takeIf { it > 0 } ?: rest.size
        }
        return rest.take(at) + again + rest.drop(at)
    }
}
