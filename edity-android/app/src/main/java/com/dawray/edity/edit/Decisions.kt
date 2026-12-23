package com.dawray.edity.edit

import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Segment

/**
 * "Why?": every choice the AI made in an edit, with the reason, and a way to
 * undo just that one (the idea Cobble is loved for). Pure Kotlin, unit tested.
 */
object Decisions {
    sealed interface Decision {
        val title: String
        val why: String
        /** When it happens in the finished video, if it's on screen; null for cut parts. */
        val at: Double?
        /** What the undo button says. */
        val undo: String
    }

    /** Words the AI cut (plan.words indices), grouped. */
    data class CutWords(val indices: List<Int>, val reason: String, override val title: String, override val why: String) : Decision {
        override val at: Double? = null
        override val undo = "Put back"
    }
    data class ZoomAt(val index: Int, override val at: Double, override val title: String, override val why: String) : Decision {
        override val undo = "Remove"
    }
    data class PhotoAt(val index: Int, override val at: Double, override val title: String, override val why: String) : Decision {
        override val undo = "Remove"
    }
    data class Title(override val title: String, override val why: String) : Decision {
        override val at: Double = 0.0
        override val undo = "Remove"
    }

    fun list(plan: EditPlan): List<Decision> {
        val out = mutableListOf<Decision>()
        plan.hook?.let { h ->
            out += Title(
                "Title: \u201C${h.text}\u201D",
                if (h.source == "edi" || h.source == "rules") "I wrote it from your opening line. It stays up while you say it." else "Your opening words, shown big so people stay past the first seconds.",
            )
        }
        // Cut words, in runs of the same reason.
        var run = mutableListOf<Int>()
        fun flush() {
            if (run.isEmpty()) return
            val ws = run.map { plan.words[it] }
            val reason = ws.first().cut.orEmpty()
            val text = ws.joinToString(" ") { it.text.trim() }.let { if (it.length > 60) it.take(57) + "…" else it }
            out += when (reason) {
                "filler" -> CutWords(run.toList(), reason, "Cut \u201C$text\u201D", "A filler word. Cutting it makes you sound sharper.")
                "stumble" -> CutWords(run.toList(), reason, "Cut a stumble: \u201C$text\u201D", "You said these words twice in a row. I kept the second go.")
                "retake" -> CutWords(run.toList(), reason, "Cut a take: \u201C$text\u201D", "You said this line more than once. I kept the cleanest, most complete take.")
                else -> CutWords(run.toList(), reason, "Cut \u201C$text\u201D", "Cut while editing.")
            }
            run = mutableListOf()
        }
        plan.words.forEachIndexed { i, w ->
            val prev = run.lastOrNull()?.let { plan.words[it] }
            if (w.cut == null || w.cut == "script" || (prev != null && (prev.src != w.src || prev.cut != w.cut || i != run.last() + 1))) flush()
            if (w.cut != null && w.cut != "script") run += i
        }
        flush()
        plan.zooms.forEachIndexed { i, z ->
            out += ZoomAt(
                i, z.t, "Zoom in at ${clock(z.t)}",
                if (z.ease == "push") "The opening creeps in slowly, so something moves from the first frame." else if (z.ease == "cut") "A closer shot on the cut, with your eyes at the same height, so the cut looks meant." else "You stress a word here, so I punch in to make it land.",
            )
        }
        plan.overlays.forEachIndexed { i, o ->
            out += PhotoAt(i, o.t, "Photo at ${clock(o.t)}", "Shows what you're saying here. ${o.credit}".trim())
        }
        return out.sortedBy { it.at ?: Double.MAX_VALUE }
    }

    /** Undoes one decision and nothing else. */
    fun undo(plan: EditPlan, d: Decision): EditPlan = when (d) {
        is Title -> plan.copy(hook = null)
        is ZoomAt -> plan.copy(zooms = plan.zooms.filterIndexed { i, _ -> i != d.index })
        is PhotoAt -> plan.copy(overlays = plan.overlays.filterIndexed { i, _ -> i != d.index })
        is CutWords -> restore(plan, d.indices)
    }

    /**
     * Puts cut words back into the video, with a little breathing room, right
     * where they were said. Things placed after that point move along with it.
     */
    fun restore(plan: EditPlan, indices: List<Int>): EditPlan {
        val ws = indices.mapNotNull { plan.words.getOrNull(it) }
        if (ws.isEmpty()) return plan
        val src = ws.first().src
        val srcLen = plan.sources.firstOrNull { it.id == src }?.duration ?: (ws.maxOf { it.end } + 1.0)
        var a = (ws.minOf { it.t } - 0.06).coerceAtLeast(0.0)
        var b = (ws.maxOf { it.end } + 0.10).coerceAtMost(srcLen)
        val words = plan.words.toMutableList()
        indices.forEach { i -> words.getOrNull(i)?.let { words[i] = it.copy(cut = null) } }
        val segs = plan.segments
        // Already playing? Then only the word marks change.
        if (segs.any { it.src == src && it.`in` <= a + 0.07 && it.out >= b - 0.11 }) return plan.copy(words = words)

        // The clip just before (same source, ends before the words) and just after.
        val before = segs.indices.filter { segs[it].src == src && segs[it].out <= a + 0.07 }.maxByOrNull { segs[it].out }
        val after = before?.let { k -> (k + 1).takeIf { it < segs.size && segs[it].src == src && segs[it].`in` >= b - 0.11 } }
            ?: segs.indices.filter { segs[it].src == src && segs[it].`in` >= b - 0.11 }.minByOrNull { segs[it].`in` }
        before?.let { a = maxOf(a, segs[it].out) }
        after?.let { b = minOf(b, segs[it].`in`) }
        if (b - a < 0.01) {
            // Nothing left between them: join the two clips.
            if (before != null && after == before + 1 && segs[before].speed == segs[after].speed) {
                val joined = segs[before].copy(out = segs[after].out)
                val starts = TimelineOps.starts(plan)
                val list = segs.take(before) + joined + segs.drop(after + 1)
                return plan.copy(words = words, segments = list).let { TimelineOps.ripple(it, starts[after], 0.0) }
            }
            return plan.copy(words = words)
        }
        val insertAt = when {
            before != null -> before + 1
            after != null -> after
            else -> segs.size
        }
        val starts = TimelineOps.starts(plan)
        val outAt = if (insertAt < segs.size) starts[insertAt] else plan.duration
        val back = Segment(src, a, b, (before ?: after)?.let { segs[it].speed } ?: 1.0)
        var list = segs.take(insertAt) + back + segs.drop(insertAt)
        // Join neighbours that now touch, so the clip list stays tidy.
        list = list.fold(mutableListOf()) { acc, s ->
            val p = acc.lastOrNull()
            if (p != null && p.src == s.src && p.speed == s.speed && kotlin.math.abs(p.out - s.`in`) < 0.001) acc[acc.size - 1] = p.copy(out = s.out) else acc += s
            acc
        }
        return TimelineOps.ripple(plan.copy(words = words, segments = list), outAt, back.length)
    }

    private fun clock(t: Double): String {
        val s = t.toInt().coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }
}
