package com.dawray.edity.look

import com.dawray.edity.plan.CleanCut

/**
 * Writes the title at the start: short, about what the video is about, and
 * said the way a person would write it ("Here are the three non-negotiables
 * for 2027" becomes "the 2027 non-negotiables"). Rules first, because they
 * are right when they match; then Edi's brain; then the opening words.
 */
object TitleWriter {
    private val counts = setOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "couple", "few")
    private val openers = setOf("so", "okay", "ok", "hey", "hi", "guys", "everyone", "listen", "look", "well", "right", "alright", "um", "uh", "yo", "salam", "today", "now", "and", "but")
    private val dangling = setOf(
        "a", "an", "the", "to", "of", "for", "in", "on", "at", "by", "with", "from", "and", "or", "but", "my", "your", "is", "are", "was", "that", "this", "these",
        "it", "i", "you", "we", "they", "because", "if", "when", "so", "as", "be", "will", "can", "every",
    )
    private val describing = setOf("whole", "entire", "own", "first", "last", "next", "best", "worst", "biggest", "most", "same", "only", "new", "daily")
    private val joins = setOf("that", "because", "when", "before", "after", "and", "but", "so", "for", "with", "from", "while", "if", "in", "on", "at", "by")
    private val small = dangling + setOf("here", "there", "what", "how", "why", "do", "does", "did", "not", "just", "going", "want", "about", "his", "her", "our", "their", "me", "all")

    /** The opening sentence: up to the first full stop, but at least three words and at most fourteen. */
    fun opening(words: List<TimedWord>): List<TimedWord> {
        val out = mutableListOf<TimedWord>()
        for (w in words) {
            out += w
            if (out.size >= 14 || (out.size >= 3 && ends(w.text))) break
        }
        return out
    }

    /** When the hook sentence is over, so the title goes when it does (2 to 4.5 seconds). */
    fun hookEnd(words: List<TimedWord>, duration: Double): Double {
        val o = opening(words)
        if (o.isEmpty()) return minOf(3.0, duration)
        // The title goes with the picture change into the next sentence, not a beat before it.
        val next = words.getOrNull(o.size)?.start ?: (o.last().end + 0.1)
        return Math.round(next.coerceIn(2.0, 4.5).coerceAtMost(duration) * 1000) / 1000.0
    }

    /** The title for these words. [ai] is what Edi's brain suggested, if anything. */
    fun write(words: List<TimedWord>, ai: String? = null, lowercase: Boolean = true): Pair<String, String>? {
        val o = opening(words).map { it.text.trim().trim(',', '.', '!', '?', ';', ':', '"', '\u201C', '\u201D') }.filter { it.isNotEmpty() }
        val said = words.map { CleanCut.normalize(it.text) }.toSet()
        fun finish(t: String) = if (lowercase) t.lowercase() else t.replaceFirstChar { it.uppercase() }
        pattern(o)?.takeIf(::safe)?.let { return finish(it) to "rules" }
        ai?.let { check(it, said) }?.let { return finish(it) to "edi" }
        return trimmed(o)?.takeIf(::safe)?.let { finish(it) to "transcript" }
    }

    /** Titles for openings people use again and again. */
    private fun pattern(words: List<String>): String? {
        val w = words.map { it.lowercase() }
        fun find(vararg s: String): Int = (0..w.size - s.size).firstOrNull { i -> s.indices.all { w[i + it] == s[it] } } ?: -1

        // "Here are the three non-negotiables for 2027", "these are my five rules for getting up early".
        val list = listOf(find("here", "are"), find("these", "are"), find("here's"), find("this", "is")).filter { it in 0..3 }.minOrNull()
        if (list != null) {
            var i = list + if (w[list] == "here's") 1 else 2
            while (i < w.size && (w[i] in setOf("the", "my", "our", "your", "a") || w[i] in counts || w[i].toIntOrNull()?.let { it < 100 } == true)) i++
            val rest = words.drop(i)
            val low = rest.map { it.lowercase() }
            val join = low.indexOfFirst { it == "for" || it == "of" || it == "in" }
            if (join in 1..3) {
                val thing = rest.take(join)
                val about = rest.drop(join + 1)
                // A year or one word reads better in front: "the 2027 non-negotiables".
                if (about.size == 1 && about[0].length <= 10) return "the ${about[0]} ${thing.joinToString(" ")}"
                return clip(listOf("the") + rest)
            }
            if (rest.size >= 2 || (rest.size == 1 && rest[0].length >= 5)) return clip(listOf("the") + rest)
        }
        val how = find("how", "to")
        if (how >= 0 && w.size - how >= 3) return clip(words.drop(how))
        val want = find("if", "you", "want", "to")
        if (want >= 0) {
            val rest = words.drop(want + 4).takeWhile { it.lowercase() !in setOf("then", "you", "this", "here", "here's", "listen", "do", "stop") }
            if (rest.size >= 2) return clip(listOf("how", "to") + rest)
        }
        val about = listOf(find("talk", "about"), find("talking", "about"), find("tell", "you", "about")).firstOrNull { it >= 0 }
        if (about != null) {
            val rest = words.drop(about + if (w[about] == "tell") 3 else 2)
            if (rest.isNotEmpty()) return clip(rest).takeIf { it.split(" ").size >= 2 }
        }
        for (start in listOf("why", "stop", "never")) {
            val i = w.indexOf(start)
            if (i in 0..4 && w.size - i >= 3) return clip(words.drop(i))
        }
        return null
    }

    /** The opening words without "so, hey guys", never ending on a loose "the". */
    private fun trimmed(words: List<String>): String? =
        clip(words.dropWhile { it.lowercase() in openers }).takeIf { it.split(" ").size >= 2 }

    /** Up to six words and one line wide, or a word or two more when that finishes the sentence. Never left hanging. */
    private fun clip(words: List<String>): String {
        if (words.size <= 8 && words.joinToString(" ").length <= 40) return words.dropLastWhile { it.lowercase() in dangling }.joinToString(" ")
        var out = words.take(6)
        while (out.size > 3 && out.joinToString(" ").length > 32) out = out.dropLast(1)
        // Cut short: stop before the last "that", "for" or "before", so it isn't half a thought ("...changed my whole").
        val join = out.indexOfLast { it.lowercase() in joins }
        if (join >= 3) return out.take(join).dropLastWhile { it.lowercase() in dangling }.joinToString(" ")
        // "for 7" needs its "days", and "my whole" its "year".
        if (out.last().lowercase() in describing || out.last().lowercase() in counts || out.last().toIntOrNull() != null) out = words.take(out.size + 1)
        while (out.size > 1 && out.last().lowercase() in dangling) out = out.dropLast(1)
        return out.joinToString(" ")
    }

    /**
     * Edi's suggestion, only if it's a real title for this video: 2 to 6 words,
     * uses at least one of the words said, and no count it could get wrong.
     */
    fun check(raw: String, said: Set<String>): String? {
        val text = raw.trim().trim('"', '\u201C', '\u201D', '\'').trimEnd('.', ',', '!').replace(Regex("\\s+"), " ")
        val words = text.split(" ").filter { it.isNotBlank() }
        if (words.size !in 2..6 || text.length > 34 || !safe(text)) return null
        val keys = words.map { CleanCut.normalize(it) }
        if (keys.none { it !in small && it.length > 2 && it in said }) return null
        if (keys.any { it in counts || it.toIntOrNull()?.let { n -> n < 100 } == true }) return null
        if (keys.any { k -> k.toIntOrNull() != null && k !in said }) return null
        return text
    }

    /** The owner's rule: never say how old they are. */
    private fun safe(text: String): Boolean {
        val t = text.lowercase()
        return !Regex("\\b(year|years|yr|yrs)[ -]old\\b|\\byear-old\\b|\\bteen(ager)?\\b|\\bi'?m \\d+\\b|\\bat \\d{1,2}\\b|\\bmy age\\b").containsMatchIn(t)
    }

    private fun ends(s: String) = s.trimEnd().lastOrNull()?.let { it in ".?!" } == true
}
