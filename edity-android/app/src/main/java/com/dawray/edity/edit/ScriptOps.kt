package com.dawray.edity.edit

import com.dawray.edity.plan.CleanCut
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Segment

/**
 * Edit by script, like Descript: the video's words in play order, and cutting
 * words out of the video by picking them. Pure Kotlin so it is unit tested.
 */
object ScriptOps {
    /** A word you can hear in the finished video. [index] is its place in plan.words. */
    data class ScriptWord(
        val index: Int,
        val text: String,
        /** Which clip on the timeline it plays in. */
        val segment: Int,
        /** When it plays in the finished video. */
        val start: Double,
        val end: Double,
    )

    /** Every word that plays, in play order. A word belongs to the clip its start falls in. */
    fun words(plan: EditPlan): List<ScriptWord> {
        val starts = TimelineOps.starts(plan)
        val bySrc = plan.words.withIndex().groupBy { it.value.src }
        val out = mutableListOf<ScriptWord>()
        plan.segments.forEachIndexed { si, seg ->
            val list = bySrc[seg.src] ?: return@forEachIndexed
            list.filter { (_, w) -> w.cut == null && w.t >= seg.`in` - 1e-6 && w.t < seg.out - 1e-6 }
                .sortedBy { it.value.t }
                .forEach { (i, w) ->
                    val s = starts[si] + (w.t - seg.`in`)
                    val e = starts[si] + (minOf(w.end, seg.out) - seg.`in`)
                    out += ScriptWord(i, w.text, si, s, maxOf(e, s + 0.05))
                }
        }
        return out
    }

    /** Words that are "um", "uh" and friends, as positions in [words]. */
    fun fillers(words: List<ScriptWord>, plan: EditPlan): Set<Int> {
        val marked = CleanCut.markFillers(plan.words)
        return words.indices.filter { marked[words[it].index].cut == "filler" }.toSet()
    }

    /**
     * Cuts the picked words (positions in [words], from [words] of the same plan)
     * out of the video. Each run of picked words goes with half the pause on
     * either side, so the speech left behind keeps its natural rhythm. Things on
     * the finished video's timeline (text, photos, zooms) move with the cut.
     * Nothing happens if it would cut the whole video.
     */
    fun cut(plan: EditPlan, words: List<ScriptWord>, picked: Set<Int>): EditPlan {
        if (picked.isEmpty()) return plan
        val runs = runs(words, picked)
        // Work out each removal as (clip, from, to) in source time.
        data class Removal(val segment: Int, val from: Double, val to: Double)
        val removals = runs.mapNotNull { (a, b) ->
            val first = words[a]
            val last = words[b]
            val seg = plan.segments.getOrNull(first.segment) ?: return@mapNotNull null
            val fw = plan.words[first.index]
            val lw = plan.words[last.index]
            val prev = words.getOrNull(a - 1)?.takeIf { it.segment == first.segment }?.let { plan.words[it.index] }
            val next = words.getOrNull(b + 1)?.takeIf { it.segment == first.segment }?.let { plan.words[it.index] }
            val from = if (prev == null) seg.`in` else (prev.end + fw.t) / 2
            val to = if (next == null) seg.out else (lw.end + next.t) / 2
            Removal(first.segment, from.coerceIn(seg.`in`, seg.out), to.coerceIn(seg.`in`, seg.out))
        }.filter { it.to > it.from }
        if (removals.isEmpty()) return plan
        val removedTotal = removals.sumOf { it.to - it.from }
        if (plan.duration - removedTotal < TimelineOps.MIN_LENGTH) return plan

        // Last first, so earlier output times stay right while we work.
        var next = plan
        for (r in removals.sortedWith(compareByDescending<Removal> { it.segment }.thenByDescending { it.from })) {
            val seg = next.segments.getOrNull(r.segment) ?: continue
            if (seg.src != plan.segments[r.segment].src || r.from < seg.`in` - 1e-6 || r.to > seg.out + 1e-6) continue
            val outStart = TimelineOps.starts(next)[r.segment] + (r.from - seg.`in`)
            val pieces = listOf(Segment(seg.src, seg.`in`, r.from), Segment(seg.src, r.to, seg.out))
                .filter { it.out - it.`in` >= 0.05 }
            val segments = next.segments.take(r.segment) + pieces + next.segments.drop(r.segment + 1)
            if (segments.isEmpty()) return plan
            val removedHere = (seg.out - seg.`in`) - pieces.sumOf { it.out - it.`in` }
            next = TimelineOps.ripple(next.copy(segments = segments), outStart + removedHere, -removedHere)
        }
        return next
    }

    /** Groups picked positions into runs of neighbours in the same clip, as (first, last). */
    fun runs(words: List<ScriptWord>, picked: Set<Int>): List<Pair<Int, Int>> {
        val sorted = picked.filter { it in words.indices }.sorted()
        val out = mutableListOf<Pair<Int, Int>>()
        var start = -1
        var prev = -1
        for (i in sorted) {
            if (start >= 0 && i == prev + 1 && words[i].segment == words[prev].segment) {
                prev = i
                continue
            }
            if (start >= 0) out += start to prev
            start = i
            prev = i
        }
        if (start >= 0) out += start to prev
        return out
    }
}
