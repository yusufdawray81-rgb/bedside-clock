package com.dawray.edity.ai

import com.dawray.edity.plan.CleanCut
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import kotlin.math.abs

/**
 * Finds the best short clips in a long video, the way clip finders like Opus
 * Clip do: a strong hook in the first sentence, a complete thought that makes
 * sense without the rest of the video, lively speech, and a length that suits
 * Shorts, Reels and TikTok. Pure Kotlin, offline, unit tested.
 */
object ClipFinder {
    data class Settings(
        val minLength: Double = 20.0,
        val maxLength: Double = 60.0,
        /** Length that scores best. */
        val idealLength: Double = 35.0,
    )

    /** A clip worth posting: [from]..[to] in the source, its opening line and why it scored. */
    data class Clip(
        val src: String,
        val from: Double,
        val to: Double,
        val score: Double,
        val opening: String,
        val reasons: List<String>,
    ) {
        val length: Double get() = to - from
    }

    private val hookPhrases = listOf(
        "here's", "here is", "the secret", "the truth", "the reason", "the problem", "the biggest", "the best", "the worst",
        "stop", "never", "always", "nobody", "no one", "most people", "everyone", "mistake", "why", "how to", "how i",
        "what if", "imagine", "if you", "you need", "you should", "don't", "i wish", "the one thing", "number one",
        "biggest", "changed my", "hack", "tip", "lesson", "secret", "simple", "easy", "fast",
    )

    /** Opening words that lean on something said earlier, so the clip wouldn't stand alone. */
    private val leansOnBefore = setOf(
        "and", "but", "so", "because", "or", "also", "then", "which", "that", "this", "it", "they", "he", "she",
        "those", "these", "them", "plus", "anyway", "yeah", "okay", "ok", "right",
    )

    /**
     * Up to [count] clips that don't overlap, best first, from every source.
     * [words] are the whole video's words (fillers and retakes may already be marked).
     */
    fun find(sources: List<Source>, words: List<Word>, count: Int = 3, settings: Settings = Settings()): List<Clip> {
        val candidates = sources.flatMap { src -> candidates(src, words.filter { it.src == src.id }.sortedBy { it.t }, settings) }
        val chosen = mutableListOf<Clip>()
        for (c in candidates.sortedByDescending { it.score }) {
            if (chosen.size >= count) break
            if (chosen.none { it.src == c.src && it.from < c.to && c.from < it.to }) chosen += c
        }
        return chosen
    }

    private fun candidates(src: Source, words: List<Word>, s: Settings): List<Clip> {
        if (words.isEmpty()) return emptyList()
        val sentences = CleanCut.sentences(words, listOf(src.copy()))
            .map { sent -> sent.indices.map { words[it] } }
            .filter { it.any { w -> w.cut == null } }
        val out = mutableListOf<Clip>()
        for (a in sentences.indices) {
            val opening = sentences[a]
            val start = opening.first().t
            var b = a
            while (b < sentences.size) {
                val end = sentences[b].last().end
                val length = end - start
                if (length > s.maxLength) break
                if (length >= s.minLength) out += score(src.id, sentences.subList(a, b + 1), s)
                b++
            }
        }
        return out
    }

    fun score(src: String, sentences: List<List<Word>>, s: Settings = Settings()): Clip {
        val reasons = mutableListOf<String>()
        val opening = sentences.first()
        val all = sentences.flatten()
        val kept = all.filter { it.cut == null }
        val from = opening.first().t
        val to = sentences.last().last().end
        val length = to - from
        val openText = opening.filter { it.cut == null }.joinToString(" ") { it.text.trim() }
        val openLower = " " + openText.lowercase() + " "
        val firstWord = CleanCut.normalize(opening.firstOrNull { it.cut == null }?.text.orEmpty())
        var score = 0.0

        // Hook: the first sentence has to make people stay.
        if (openText.trimEnd().endsWith("?")) { score += 2.0; reasons += "opens with a question" }
        val hits = hookPhrases.count { openLower.contains(" $it") }
        if (hits > 0) { score += minOf(3.0, 1.5 * hits); reasons += "strong opening line" }
        if (opening.any { w -> w.text.any(Char::isDigit) }) { score += 1.0; reasons += "has a number up front" }
        if (Regex("\\byou(r|'re)?\\b").containsMatchIn(openLower)) { score += 1.0; reasons += "talks to the viewer" }
        val openWords = opening.count { it.cut == null }
        if (openWords in 4..16) score += 1.0 else if (openWords > 25) score -= 1.0
        if (firstWord in leansOnBefore) { score -= 2.5; reasons += "starts mid-thought" }

        // Ending: a finished thought.
        val lastText = sentences.last().lastOrNull { it.cut == null }?.text?.trimEnd().orEmpty()
        if (lastText.endsWith(".") || lastText.endsWith("!") || lastText.endsWith("?")) score += 1.0 else score -= 1.0
        if (lastText.endsWith("!")) score += 0.5

        // Energy: lively, packed speech beats slow speech.
        val wps = if (length > 0) kept.size / length else 0.0
        score += ((wps - 1.8) * 1.5).coerceIn(-2.0, 2.0)
        if (wps >= 2.6) reasons += "lively pace"
        val punch = kept.count { it.text.trimEnd().endsWith("!") || it.text.any(Char::isDigit) || it.emphasis }
        score += minOf(1.5, punch * 0.3)

        // Clean takes: lots of ums and retakes means a messier clip.
        val messy = all.count { it.cut != null }.toDouble() / all.size.coerceAtLeast(1)
        score -= messy * 4.0

        // Length: near the sweet spot.
        score -= abs(length - s.idealLength) / 15.0

        return Clip(src, from, to, score, openText, reasons.distinct())
    }
}
