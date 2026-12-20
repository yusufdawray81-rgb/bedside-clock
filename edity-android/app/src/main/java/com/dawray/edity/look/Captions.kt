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

    /** Captions drop trailing commas and full stops but keep ? and !. */
    fun cleanWord(text: String): String = text.trim().trimEnd(',', '.', ';', ':')

    fun at(groups: List<CaptionGroup>, t: Double): CaptionGroup? = groups.firstOrNull { t >= it.start && t < it.end }
}
