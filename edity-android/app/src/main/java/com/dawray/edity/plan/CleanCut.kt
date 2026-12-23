package com.dawray.edity.plan

import kotlin.math.max
import kotlin.math.min

/**
 * Phase 2's "Clean cut": removes silences, filler words and retakes.
 * Pure Kotlin with no Android code, so it is fully unit tested.
 */
object CleanCut {
    data class Settings(
        /** Pauses longer than this are cut (PRD: 0.4 s, configurable per style). */
        val maxSilence: Double = 0.4,
        /** A retake must start within this many seconds of the earlier take (PRD: 30 s). */
        val retakeWindow: Double = 30.0,
        /** Breathing room kept before the first and after the last word of each kept part. */
        val padBefore: Double = 0.05,
        val padAfter: Double = 0.08,
        /** Room after a finished sentence, a beat longer than mid-thought. */
        val padSentence: Double = 0.13,
    )

    /** Settings that keep about [pause] seconds at most between phrases. */
    fun pace(pause: Double): Settings = Settings(
        maxSilence = pause,
        padBefore = (pause * 0.2).coerceIn(0.03, 0.06),
        padAfter = (pause * 0.3).coerceIn(0.05, 0.12),
        padSentence = (pause * 0.5).coerceIn(0.07, 0.25),
    )

    private val fillers = setOf("um", "umm", "uh", "uhh", "uhm", "erm", "er", "ah", "hmm", "mm", "mhm")

    /**
     * [levels] is each source's loudness ([Speech.levels]). With it, word times
     * are first moved onto the sound, so pauses are found and cut where they
     * really are. Without it the words' own times are trusted.
     */
    fun plan(
        styleId: String,
        sources: List<Source>,
        words: List<Word>,
        settings: Settings = Settings(),
        levels: Map<String, DoubleArray> = emptyMap(),
    ): EditPlan {
        val timed = align(words, levels)
        val marked = markStumbles(markRetakes(sources, markRestarts(markFillers(timed)), settings))
        return EditPlan(
            styleId = styleId,
            sources = sources,
            segments = segments(sources, marked, settings),
            words = marked,
        )
    }

    /** Every clip's words moved onto its sound. */
    fun align(words: List<Word>, levels: Map<String, DoubleArray>): List<Word> =
        if (levels.isEmpty()) words else words.groupBy { it.src }.flatMap { (src, ws) ->
            levels[src]?.let { Speech.align(ws, Speech.spans(it)) } ?: ws
        }

    private val little = setOf(
        "a", "an", "the", "to", "of", "for", "in", "on", "at", "and", "or", "but", "so", "is", "are", "was", "be", "it", "its", "i", "you", "we", "they", "he", "she",
        "your", "my", "me", "this", "that", "do", "with", "as", "if", "some", "something", "then", "just", "will", "can",
    )

    /**
     * Marks false starts: a line begun, fumbled, and begun again with the same
     * words ("Spend one hour a day to something for... Spend one hour a day
     * building something"). Everything from the first go to the second is cut.
     * Lines that only open the same way on purpose ("I want you to eat well.
     * I want you to sleep.") say something new after the opening, so they stay.
     */
    fun markRestarts(words: List<Word>, window: Double = 20.0): List<Word> {
        val kept = words.indices.filter { words[it].cut == null && normalize(words[it].text).isNotEmpty() }
        val tokens = kept.map { same(normalize(words[it].text)) }
        val cut = mutableSetOf<Int>()
        for (j in 3 until kept.size) {
            if (j in cut) continue
            // The latest earlier place that opens with the same words.
            for (i in j - 3 downTo 0) {
                val a = words[kept[i]]
                val b = words[kept[j]]
                if (a.src != b.src || b.t - a.t > window) break
                if (i in cut) continue
                // It has to be the start of something: the first word, or after a pause or full stop.
                val before = if (i > 0) words[kept[i - 1]] else null
                if (before != null && before.src == a.src && a.t - before.end < 0.12 && before.text.trimEnd().last() !in ".?!,") continue
                var n = 0
                while (i + n < j && j + n < kept.size && tokens[i + n] == tokens[j + n]) n++
                if (n < 3 || (0 until n).count { tokens[i + it] !in little } < 1) continue
                val left = (i + n until j).map { tokens[it] }.filter { it !in little }.distinct()
                // How far the second go gets before its line ends.
                var end = j + n
                while (end < kept.size && end < j + 25) { end++; if (words[kept[end - 1]].text.trimEnd().last() in ".?!") break }
                val again = tokens.subList(j, end).toSet()
                val fresh = left.count { it !in again }
                val finished = words[kept[j - 1]].text.trimEnd().last() in ".?!"
                val fumbled = left.isEmpty() || fresh * 5 <= left.size * 2 || (!finished && left.size <= 2)
                // A finished line that is as long as the new one and has its own words is a line of its own.
                if (!fumbled) continue
                for (k in i until j) cut += k
                break
            }
        }
        if (cut.isEmpty()) return words
        val gone = cut.map { kept[it] }.toSet()
        return words.mapIndexed { k, w -> if (k in gone) w.copy(cut = "retake") else w }
    }

    private val digits = mapOf("one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10")
    private fun same(token: String) = digits[token] ?: token

    /** Words people do say twice on purpose. */
    private val doubles = setOf("very", "really", "so", "no", "yes", "yeah", "that", "had", "bye", "ha", "go", "more", "never", "again", "many", "much", "long", "way")

    /**
     * Marks stumbles inside a sentence: the same words said twice in a row
     * ("spend one, spend one hour", "I I think"). The first go is cut.
     */
    fun markStumbles(words: List<Word>): List<Word> {
        val kept = words.indices.filter { words[it].cut == null && normalize(words[it].text).isNotEmpty() }
        val tokens = kept.map { normalize(words[it].text) }
        val cut = mutableSetOf<Int>()
        var i = 0
        while (i < kept.size) {
            var hit = 0
            for (n in min(6, (kept.size - i) / 2) downTo 1) {
                val same = (0 until n).all { tokens[i + it] == tokens[i + n + it] }
                if (!same || words[kept[i]].src != words[kept[i + 2 * n - 1]].src) continue
                if (words[kept[i + n]].t - words[kept[i + n - 1]].end > 3.0) continue
                if (n == 1 && (tokens[i] in doubles || tokens[i].any { it.isDigit() })) continue
                // "day by day by day" and lists that end each line the same are not stumbles.
                if (n > 1 && words[kept[i + n - 1]].text.trimEnd().last() in ".!?") continue
                hit = n
                break
            }
            for (k in 0 until hit) cut += kept[i + k]
            i += max(1, hit)
        }
        return if (cut.isEmpty()) words else words.mapIndexed { k, w -> if (k in cut) w.copy(cut = "stumble") else w }
    }

    /** Lowercase letters, digits and apostrophes only: "Um," -> "um". */
    fun normalize(text: String): String = text.lowercase().filter { it.isLetterOrDigit() || it == '\'' }

    /**
     * Marks "um", "uh" and friends. "like" counts as a filler only when it is set
     * off by a comma ("like," or after "so,"), which is how speech-to-text writes
     * the filler use; "I like this" is kept.
     */
    fun markFillers(words: List<Word>): List<Word> = words.mapIndexed { i, w ->
        val norm = normalize(w.text)
        val prevEndsWithComma = i > 0 && words[i - 1].src == w.src && words[i - 1].text.trimEnd().endsWith(",")
        val isFiller = norm in fillers ||
            (norm == "like" && (w.text.trimEnd().endsWith(",") || prevEndsWithComma))
        if (isFiller && w.cut == null) w.copy(cut = "filler") else w
    }

    /** A run of words that ends at . ? ! or at a long pause. */
    data class Sentence(val indices: List<Int>, val tokens: List<String>, val start: Double)

    fun sentences(words: List<Word>, sources: List<Source>, pause: Double = 1.0): List<Sentence> {
        val offsets = timelineOffsets(sources)
        val out = mutableListOf<Sentence>()
        var current = mutableListOf<Int>()
        fun flush() {
            val tokens = current.filter { words[it].cut == null }.map { normalize(words[it].text) }.filter { it.isNotEmpty() }
            if (tokens.isNotEmpty()) {
                val first = words[current.first()]
                out += Sentence(current.toList(), tokens, (offsets[first.src] ?: 0.0) + first.t)
            }
            current = mutableListOf()
        }
        words.forEachIndexed { i, w ->
            if (current.isNotEmpty()) {
                val prev = words[current.last()]
                if (prev.src != w.src || w.t - prev.end > pause) flush()
            }
            current += i
            if (w.text.trimEnd().let { it.endsWith(".") || it.endsWith("?") || it.endsWith("!") }) flush()
        }
        flush()
        return out
    }

    /**
     * A retake is a sentence that repeats another one within the retake window.
     * "Repeats" means at least 70% of the shorter sentence's words appear in
     * order in the other one, and the shorter sentence has at least 3 words
     * (so "Yeah." twice is not a retake). This also catches false starts:
     * "So the main thing" then "So the main thing is focus."
     *
     * Every take of the same line is grouped, and only the best take is kept
     * (like Cobble's "keeps the best one of each line"): the most complete
     * one, ending on a finished sentence, with the fewest ums and stumbles.
     * When takes are equally good, the last one wins (people usually nail it last).
     */
    fun markRetakes(sources: List<Source>, words: List<Word>, settings: Settings): List<Word> {
        val list = sentences(words, sources)
        // Group the takes: each sentence joins the first later one it repeats.
        val parent = IntArray(list.size) { it }
        fun root(x: Int): Int { var r = x; while (parent[r] != r) r = parent[r]; return r }
        for (a in list.indices) {
            for (b in a + 1 until list.size) {
                if (list[b].start - list[a].start > settings.retakeWindow) break
                if (isRepeat(list[a].tokens, list[b].tokens)) {
                    parent[root(a)] = root(b)
                    break
                }
            }
        }
        val cutIdx = mutableSetOf<Int>()
        list.indices.groupBy(::root).values.filter { it.size > 1 }.forEach { takes ->
            val most = takes.maxOf { list[it].tokens.size }.coerceAtLeast(1)
            val best = takes.maxWithOrNull(compareBy<Int>({ takeScore(list[it], words, most) }, { it }))!!
            takes.filter { it != best }.forEach { cutIdx += list[it].indices }
            // The tail of a fumbled take, written down as a sentence of its own ("...to something.
            // Building something to some...") goes with it: it sits between the takes and says nothing new.
            val first = takes.min()
            for (k in first + 1 until best) {
                if (k in takes || list[best].start - list[k].start > 10.0) continue
                val said = (list[first].tokens + list[best].tokens).toSet()
                val known = list[k].tokens.count { t -> said.any { near(t, it) } }
                if (known >= 2 && known * 4 >= list[k].tokens.size * 3) cutIdx += list[k].indices
            }
        }
        return words.mapIndexed { i, w -> if (i in cutIdx && w.cut == null) w.copy(cut = "retake") else w }
    }

    /** The same word, or a mumbled piece of it ("bur-building", "some-"). */
    private fun near(a: String, b: String): Boolean =
        a == b || (min(a.length, b.length) >= 4 && (b in a || a in b || a.take(4) == b.take(4)))

    /** How good one take is: complete, finished, few ums, no stumbling pauses. Rounded so near-ties go to the later take. */
    fun takeScore(take: Sentence, words: List<Word>, mostTokens: Int): Double {
        val ws = take.indices.map { words[it] }
        val complete = take.tokens.size.toDouble() / mostTokens
        val last = ws.lastOrNull { it.cut == null }?.text?.trimEnd().orEmpty()
        val finished = if (last.endsWith(".") || last.endsWith("!") || last.endsWith("?")) 1.0 else 0.0
        val ums = ws.count { it.cut == "filler" }
        val stumbles = ws.zipWithNext().count { (a, b) -> b.t - a.end > 0.6 }
        val score = complete * 3.0 + finished - ums * 0.6 - stumbles * 0.4
        return Math.round(score * 10) / 10.0
    }

    fun isRepeat(a: List<String>, b: List<String>): Boolean {
        val shorter = min(a.size, b.size)
        if (shorter < 3) return false
        return lcs(a, b).toDouble() / shorter >= 0.7
    }

    private fun lcs(a: List<String>, b: List<String>): Int {
        val dp = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in 1..a.size) for (j in 1..b.size) {
            dp[i][j] = if (a[i - 1] == b[j - 1]) dp[i - 1][j - 1] + 1 else max(dp[i - 1][j], dp[i][j - 1])
        }
        return dp[a.size][b.size]
    }

    /**
     * Turns kept words into kept parts of each source. A new part starts after a
     * cut word or a pause longer than [Settings.maxSilence]. A source with no
     * words at all (no speech found) is kept whole.
     */
    fun segments(sources: List<Source>, words: List<Word>, settings: Settings): List<Segment> {
        val result = mutableListOf<Segment>()
        for (source in sources) {
            val all = words.filter { it.src == source.id }.sortedBy { it.t }
            if (all.isEmpty()) {
                result += Segment(source.id, 0.0, source.duration)
                continue
            }
            var runStart: Word? = null
            var runEnd: Word? = null
            // Limits so padding never reaches into a cut word.
            var lowerLimit = 0.0
            fun close(upperLimit: Double) {
                val s = runStart ?: return
                val e = runEnd ?: return
                val from = max(max(0.0, lowerLimit), s.t - settings.padBefore)
                val pad = if (e.text.trimEnd().lastOrNull()?.let { it in ".?!" } == true) settings.padSentence else settings.padAfter
                val to = min(min(source.duration, upperLimit), e.end + pad)
                if (to > from) result += Segment(source.id, round(from), round(to))
                runStart = null
                runEnd = null
            }
            for (w in all) {
                if (w.cut != null) {
                    close(upperLimit = w.t)
                    lowerLimit = w.end
                    continue
                }
                val last = runEnd
                if (last != null && w.t - last.end > settings.maxSilence) {
                    // The pause goes; each side keeps a breath of its own.
                    close(upperLimit = w.t - settings.padBefore)
                    lowerLimit = last.end
                }
                if (runStart == null) runStart = w
                runEnd = w
            }
            close(upperLimit = source.duration)
        }
        return mergeTouching(result)
    }

    private fun mergeTouching(segments: List<Segment>): List<Segment> {
        val out = mutableListOf<Segment>()
        for (s in segments) {
            val prev = out.lastOrNull()
            if (prev != null && prev.src == s.src && s.`in` <= prev.out + 0.001) {
                out[out.size - 1] = prev.copy(out = max(prev.out, s.out))
            } else {
                out += s
            }
        }
        return out
    }

    /** Where each source starts once the clips are joined in order. */
    fun timelineOffsets(sources: List<Source>): Map<String, Double> {
        var t = 0.0
        return sources.associate { s -> (s.id to t).also { t += s.duration } }
    }

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
