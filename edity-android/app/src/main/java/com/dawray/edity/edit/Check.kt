package com.dawray.edity.edit

import com.dawray.edity.plan.EditPlan

/**
 * The quick check after an AI edit: the whole video as text, in the order it
 * plays, with what was cut crossed out where it was said and photos sitting
 * after the word they belong to. Pure Kotlin, unit tested.
 */
object Check {
    sealed interface Piece {
        /** When to jump to in the finished video. */
        val at: Double
    }

    /** A word you hear. [index] is its place in plan.words, [position] its place in [ScriptOps.words]. */
    data class Said(val index: Int, val position: Int, val text: String, override val at: Double, val end: Double, val look: String? = null) : Piece

    /** Words next to each other that were cut for the same reason. */
    data class Gone(val indices: List<Int>, val text: String, val reason: String?, override val at: Double) : Piece

    /** Photos that show together, by their places in plan.overlays. */
    data class Pictures(val group: PhotoGroup, override val at: Double) : Piece

    /** Everything, in reading order, split into sentences. */
    fun read(plan: EditPlan): List<List<Piece>> {
        val said = ScriptOps.words(plan)
        val playing = said.mapTo(HashSet()) { it.index }
        // Cut words wait behind the word that was said just before them in the same clip.
        val after = HashMap<Int, MutableList<Int>>()
        val opening = HashMap<String, MutableList<Int>>()
        plan.words.withIndex().groupBy { it.value.src }.forEach { (src, list) ->
            var last: Int? = null
            list.sortedBy { it.value.t }.forEach { (i, _) ->
                if (i in playing) last = i else (last?.let { after.getOrPut(it) { mutableListOf() } } ?: opening.getOrPut(src) { mutableListOf() }) += i
            }
        }
        val looks = worthALook(plan, said)
        val groups = PhotoOps.groups(plan).toMutableList()
        val out = mutableListOf<Piece>()
        fun gone(list: List<Int>, at: Double) {
            var run = mutableListOf<Int>()
            fun flush() {
                if (run.isEmpty()) return
                out += Gone(run.toList(), run.joinToString(" ") { plan.words[it].text.trim() }, plan.words[run.first()].cut, at)
                run = mutableListOf()
            }
            list.forEach { i ->
                if (run.isNotEmpty() && plan.words[run.last()].cut != plan.words[i].cut) flush()
                run += i
            }
            flush()
        }
        val opened = HashSet<String>()
        val shown = HashSet<Int>()
        said.forEachIndexed { p, w ->
            val src = plan.words[w.index].src
            if (opened.add(src)) opening[src]?.let { gone(it, w.start) }
            out += Said(w.index, p, w.text.trim(), w.start, w.end, looks[p])
            // A photo belongs to the word being said when it comes up.
            val until = said.getOrNull(p + 1)?.start ?: Double.MAX_VALUE
            while (groups.isNotEmpty() && groups.first().start < until) groups.removeAt(0).let { out += Pictures(it, it.start) }
            // A clip used twice shows what was cut from it only once.
            if (shown.add(w.index)) after[w.index]?.let { gone(it, w.end) }
        }
        groups.forEach { out += Pictures(it, it.start) }
        return sentences(out)
    }

    /** Things that may need a fix, by position in [said], with why in a few plain words. */
    private fun worthALook(plan: EditPlan, said: List<ScriptOps.ScriptWord>): Map<Int, String> {
        val out = HashMap<Int, String>()
        said.forEachIndexed { p, w ->
            val word = plan.words[w.index]
            val seg = plan.segments[w.segment]
            val next = said.getOrNull(p + 1)
            when {
                seg.out < word.end - CLIPPED -> out[p] = "The end of this word may be cut off."
                next != null && next.segment == w.segment && next.start - w.end > PAUSE -> out[p] = "There's still a pause after this word."
            }
        }
        // The same three words again within a few seconds: probably a take that slipped through.
        val key = said.map { it.text.lowercase().filter(Char::isLetterOrDigit) }
        for (a in 0..key.size - 3) for (b in a + 3..minOf(a + 14, key.size - 3)) {
            if ((0..2).all { key[a + it].isNotEmpty() && key[a + it] == key[b + it] }) (0..2).forEach { out.putIfAbsent(a + it, "You say this twice. Keep the better one.") }
        }
        return out
    }

    private fun sentences(pieces: List<Piece>): List<List<Piece>> {
        val out = mutableListOf<MutableList<Piece>>(mutableListOf())
        pieces.forEachIndexed { i, p ->
            out.last() += p
            val ended = (0..i).asSequence().map { pieces[i - it] }.firstOrNull { it is Said }?.let { (it as Said).text.trimEnd('"', '\u201D').lastOrNull() in ENDS } ?: false
            // Photos and crossed-out words stay on the line of the word they follow.
            if (ended && pieces.getOrNull(i + 1) is Said) out += mutableListOf<Piece>()
        }
        return out.filter { it.isNotEmpty() }
    }

    /** Takes one word out. The same plan comes back if it's the last one left. */
    fun cut(plan: EditPlan, word: Said): EditPlan {
        val words = ScriptOps.words(plan)
        val at = words.indexOfFirst { it.index == word.index && kotlin.math.abs(it.start - word.at) < 0.01 }
        return if (at < 0) plan else ScriptOps.cut(plan, words, setOf(at))
    }

    /** Puts crossed-out words back where they were said. */
    fun restore(plan: EditPlan, gone: Gone): EditPlan = Decisions.restore(plan, gone.indices)

    /** Which piece is being said at [time], for following along. */
    fun wordAt(plan: List<List<Piece>>, time: Double): Said? =
        plan.asSequence().flatten().filterIsInstance<Said>().lastOrNull { it.at <= time + 0.02 }

    /** Seconds of raw video that went in, for "47 s cut to 18 s". */
    fun rawSeconds(plan: EditPlan): Double = plan.sources.filter { s -> plan.segments.any { it.src == s.id } }.sumOf { it.duration }

    private const val CLIPPED = 0.08
    private const val PAUSE = 0.7
    private val ENDS = setOf('.', '?', '!')
}
