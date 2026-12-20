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
        val padBefore: Double = 0.06,
        val padAfter: Double = 0.10,
    )

    private val fillers = setOf("um", "umm", "uh", "uhh", "uhm", "erm", "er", "ah", "hmm", "mm", "mhm")

    fun plan(styleId: String, sources: List<Source>, words: List<Word>, settings: Settings = Settings()): EditPlan {
        val marked = markRetakes(sources, markFillers(words), settings)
        return EditPlan(
            styleId = styleId,
            sources = sources,
            segments = segments(sources, marked, settings),
            words = marked,
        )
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
        }
        return words.mapIndexed { i, w -> if (i in cutIdx && w.cut == null) w.copy(cut = "retake") else w }
    }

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
                val to = min(min(source.duration, upperLimit), e.end + settings.padAfter)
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
                    // Split the silence evenly between the two parts' padding.
                    close(upperLimit = w.t)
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
