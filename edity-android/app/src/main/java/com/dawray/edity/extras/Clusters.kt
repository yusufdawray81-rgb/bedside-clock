package com.dawray.edity.extras

import com.dawray.edity.look.Box
import com.dawray.edity.look.Layout
import com.dawray.edity.look.TimedWord
import com.dawray.edity.plan.CleanCut

/** Two or three photos that build up side by side while one sentence is said. */
data class ClusterPlan(
    /** What to search for, best first. */
    val queries: List<String>,
    /** When each photo pops in (its size is how many photos there are). */
    val at: List<Double>,
    /** When they all go. */
    val end: Double,
    /** The word they illustrate. */
    val word: TimedWord,
    /** Prayer and faith: no pictures of people's faces. */
    val sacred: Boolean = false,
    /** Which hand-picked photos fit ([PhotoIndex]), or empty when only a search will do. */
    val topic: String = "",
)

/**
 * The owner's way of using photos: small groups of two or three real photos
 * under the chin that match the sentence, one popping in after another, gone
 * when the sentence is. None on the title or on "follow me".
 */
object Clusters {
    /** "Follow me for more", "subscribe", "link in bio": the goodbye, which stays clean. */
    private val goodbye = Regex("\\b(follow|subscribe|like and|comment below|link in|share this|see you|let me know)\\b")

    /** Sentences on the output timeline: split at full stops and long breaths. */
    fun sentences(words: List<TimedWord>): List<List<TimedWord>> {
        val out = mutableListOf<MutableList<TimedWord>>()
        for (w in words) {
            val last = out.lastOrNull()
            val p = last?.lastOrNull()
            if (last == null || p!!.text.trimEnd().lastOrNull()?.let { it in ".?!" } == true || w.start - p.end > 0.7) out += mutableListOf(w) else last += w
        }
        return out
    }

    /**
     * Which sentences get photos, what of, and when each photo pops in.
     * [picks] are moments Edi's brain chose, used for sentences the topic list
     * doesn't know. [size] is how many photos a group has at most.
     */
    fun plan(
        words: List<TimedWord>,
        duration: Double,
        hookEnd: Double,
        size: Int = 3,
        picks: List<PhotoPick> = emptyList(),
        most: Int = Int.MAX_VALUE,
        /** Where the picture cuts, so photos leave with the shot. */
        cuts: List<Double> = emptyList(),
    ): List<ClusterPlan> {
        val list = sentences(words)
        val out = mutableListOf<ClusterPlan>()
        list.forEachIndexed { i, s ->
            val from = s.first().start
            val next = list.getOrNull(i + 1)?.first()?.start ?: duration
            // The cut into the next sentence, a touch before its first word.
            val end = cuts.lastOrNull { it in s.last().end - 0.1..next + 0.01 } ?: minOf(next, s.last().end + 0.3)
            if (from < hookEnd - 0.05 || end - from < 0.9) return@forEachIndexed
            val said = s.joinToString(" ") { it.text.lowercase() }
            if (goodbye.containsMatchIn(said) && i >= list.size - 2) return@forEachIndexed
            val about = subject(s, picks) ?: return@forEachIndexed
            val word = about.word
            // Long enough to see each one: a photo needs about half a second before the next lands.
            val count = minOf(size, ((end - from) / 0.65).toInt()).coerceAtLeast(1)
            val first = minOf(word.start, end - 0.45 * count - 0.3).coerceAtLeast(from)
            val starts = s.map { it.start }
            var t = starts.lastOrNull { it <= first + 1e-6 } ?: from
            val at = mutableListOf(t)
            while (at.size < count) {
                t = starts.firstOrNull { it >= at.last() + 0.32 && it <= end - 0.4 } ?: break
                at += t
            }
            out += ClusterPlan(about.queries, at.map(::r), r(end), word, about.topic?.sacred ?: false, about.topic?.id.orEmpty())
        }
        if (out.size <= most) return out
        // Too many for the length: keep them spread out.
        return (0 until most).map { out[it * out.size / most] }
    }

    private class Subject(val word: TimedWord, val queries: List<String>, val topic: PhotoTopic? = null)

    private fun subject(s: List<TimedWord>, picks: List<PhotoPick>): Subject? {
        val known = PhotoTopics.best(s)?.let { (w, t) -> Subject(w, t.queries, t) }
        // Something you can point at. Vaguer matches wait to see if there's a better idea.
        if (known != null && known.topic!!.rank >= 2) return known
        picks.firstOrNull { p -> s.any { it.index == p.word.index } }?.let { return Subject(it.word, listOf(it.query)) }
        if (known != null) return known
        // A thing being named: "a guitar", "my passport".
        for (k in 1 until s.size) {
            val w = key(s[k].text)
            if (key(s[k - 1].text) in setOf("a", "an", "my", "your", "the", "his", "her", "our") && w.length >= 5 && w !in vague && !w.endsWith("ly") && !w.endsWith("ing") && !w.endsWith("est")) {
                return Subject(s[k], listOf(w))
            }
        }
        return null
    }

    private val vague = setOf(
        "thing", "things", "stuff", "whole", "other", "first", "second", "third", "point", "reason", "problem", "answer", "question", "person", "people", "moment", "world",
        "same", "right", "wrong", "little", "great", "really", "actual", "entire", "version", "different", "truth", "trick", "tricks", "secret", "middle", "opposite", "matter", "start", "chance",
    )

    private fun key(s: String) = CleanCut.normalize(s)

    /**
     * Where a group sits: between the chin and the captions, inside the safe
     * zone, edges touching, a little tilted. Null if there's no room.
     * [face] is the face at its biggest (punched in).
     */
    fun boxes(count: Int, captionY: Double, face: Box?): List<Box>? {
        val aspect = 9.0 / 16.0
        val chin = face?.bottom ?: 0.5
        val bottom = captionY - 0.043
        val top = maxOf(chin + 0.015, bottom - 0.162)
        val h = bottom - top
        if (h < 0.085 || top < Layout.SAFE.top) return null
        // Portrait cards, 5 wide to 7 tall, in pixels.
        var w = h * 0.735 / aspect
        val room = Layout.SAFE.width - 0.04
        if (w * count > room) w = room / count
        val left = 0.5 - w * count / 2
        return (0 until count).map { k -> Box(left + k * w, top, left + (k + 1) * w, bottom) }
    }

    /** A small lean for each photo, so a group looks dropped there by hand. */
    fun tilt(k: Int): Double = listOf(-2.0, 1.2, 2.4)[k % 3]

    private fun r(x: Double) = Math.round(x * 1000) / 1000.0
}
