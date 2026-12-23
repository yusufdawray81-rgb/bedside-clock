package com.dawray.edity.look

/** A few words shown together; the word being spoken is highlighted. */
data class CaptionGroup(val words: List<TimedWord>, val start: Double, val end: Double) {
    val text: String get() = words.joinToString(" ") { it.text }

    /** Index in [words] of the word being said at time [t] (the last one started). */
    fun activeIndex(t: Double): Int = words.indexOfLast { it.start <= t + 1e-6 }.coerceAtLeast(0)
}

/** Word-by-word captions: short groups that never run into a pause or the next sentence. */
object Captions {
    const val MAX_WORDS = 3
    const val MAX_CHARS = 18
    /** A group stays up this long after its last word if nobody speaks next. */
    const val LINGER = 0.4

    fun groups(words: List<TimedWord>, maxWords: Int = MAX_WORDS, lines: Int = 1): List<CaptionGroup> {
        val maxChars = (if (maxWords == MAX_WORDS) MAX_CHARS else maxWords * 6 + 2) * lines.coerceIn(1, 2)
        val groups = mutableListOf<MutableList<TimedWord>>()
        for (w in words) {
            val current = groups.lastOrNull()
            val startNew = current == null ||
                current.size >= maxWords ||
                (current.sumOf { it.text.length + 1 } + w.text.length) > maxChars ||
                w.start - current.last().end > 0.25 ||
                current.last().text.trimEnd().let { it.endsWith(".") || it.endsWith("?") || it.endsWith("!") }
            if (startNew) groups += mutableListOf(w) else current!!.add(w)
        }
        return groups.mapIndexed { i, g ->
            val next = groups.getOrNull(i + 1)?.first()?.start
            val end = minOf(next ?: Double.MAX_VALUE, g.last().end + LINGER)
            CaptionGroup(g.map { it.copy(text = cleanWord(it.text)) }, g.first().start, end)
        }
    }

    private val leadIn = setOf(
        "a", "an", "the", "to", "of", "for", "in", "on", "at", "by", "with", "from", "and", "or", "but", "so", "because", "if", "when", "that", "who", "which", "as",
        "without", "into", "about", "than",
    )
    private val clingy = setOf(
        "a", "an", "the", "to", "of", "for", "in", "on", "at", "by", "with", "from", "and", "or", "but", "my", "your", "his", "her", "our", "their", "this", "these",
        "those", "i", "you", "we", "they", "he", "she", "is", "are", "was", "were", "be", "you're", "i'm", "it's", "we're", "they're", "very", "every",
    )

    /**
     * Captions grouped the way a person would break the line: after a full stop
     * or comma, before a word that opens a new bit ("in the morning", "and
     * evening."), never leaving "the" or "your" hanging, two or three words where
     * it can. Every way of breaking the words is weighed up and the best one wins.
     */
    fun phrases(words: List<TimedWord>, maxWords: Int = MAX_WORDS, maxChars: Int = 22, keepStops: Boolean = true): List<CaptionGroup> {
        if (words.isEmpty()) return emptyList()
        val n = words.size
        fun plain(i: Int) = words[i].text.lowercase().trim { !it.isLetterOrDigit() }
        fun gap(i: Int) = if (i + 1 < n) words[i + 1].start - words[i].end else 9.0
        // What it costs to break after word i.
        val breakCost = DoubleArray(n) { i ->
            if (i == n - 1) return@DoubleArray 0.0
            val end = words[i].text.trimEnd().lastOrNull() ?: ' '
            when {
                end in ".?!" || gap(i) > 0.45 -> -6.0
                end in ",;:" -> -3.5
                else -> (if (plain(i + 1) in leadIn) -1.3 else 0.6) + (if (plain(i) in clingy) 2.6 else 0.0) - (gap(i).coerceIn(0.0, 0.3) * 4)
            }
        }
        val best = DoubleArray(n + 1) { Double.MAX_VALUE }
        val prev = IntArray(n + 1)
        best[0] = 0.0
        for (j in 1..n) for (i in maxOf(0, j - maxWords) until j) {
            if (best[i] == Double.MAX_VALUE) continue
            val size = j - i
            val chars = (i until j).sumOf { words[it].text.length } + size - 1
            if (chars > maxChars && size > 1) continue
            // Nothing runs on past a full stop.
            if ((i until j - 1).any { words[it].text.trimEnd().lastOrNull()?.let { c -> c in ".?!" } == true }) continue
            val shown = (if (j < n) words[j].start else words[j - 1].end + LINGER) - words[i].start
            val c = best[i] + breakCost[j - 1] +
                (when (size) { 1 -> 2.2; 2 -> 0.5; else -> 0.4 }) +
                (if (size == 1 && words[i].text.length >= 9) -1.2 else 0.0) +
                (0.45 - shown).coerceAtLeast(0.0) * 9 + (chars - 18).coerceAtLeast(0) * 0.25
            if (c < best[j]) { best[j] = c; prev[j] = i }
        }
        val cuts = generateSequence(n) { prev[it].takeIf { p -> p > 0 } }.toList().reversed()
        var from = 0
        return cuts.map { to ->
            val g = words.subList(from, to)
            from = to
            val end = minOf(if (to < n) words[to].start else Double.MAX_VALUE, g.last().end + LINGER)
            CaptionGroup(g.map { it.copy(text = if (keepStops) it.text.trim().trimEnd(',', ';', ':') else cleanWord(it.text)) }, g.first().start, end)
        }
    }

    /** The groups for a caption style. */
    fun forStyle(words: List<TimedWord>, style: CaptionStyle): List<CaptionGroup> =
        if (style.phrases) phrases(words, style.maxWords, keepStops = style.keepStops) else groups(words, style.maxWords, style.lines)

    /** Captions drop trailing commas and full stops but keep ? and !. */
    fun cleanWord(text: String): String = text.trim().trimEnd(',', '.', ';', ':')

    fun at(groups: List<CaptionGroup>, t: Double): CaptionGroup? = groups.firstOrNull { t >= it.start && t < it.end }
}
