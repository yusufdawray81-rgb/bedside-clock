package com.dawray.edity.style

import com.dawray.edity.look.Box
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Every frame of a reference video, small and grey, and what they say about
 * the edit: the exact frame of each cut, how much closer or wider each shot
 * is, and the photo cards that pop in. Pure Kotlin so it can be unit-tested.
 */
object Shots {
    private const val S = FrameMath.SIZE
    private const val GRID = 8
    private const val CELL = S / GRID

    /**
     * How much the picture as a whole changed between two frames: the middle
     * value of an 8 x 8 grid. A caption, a photo card or a waving hand changes
     * a few squares; a cut changes most of them.
     */
    fun change(a: FloatArray, b: FloatArray): Double {
        val cells = DoubleArray(GRID * GRID)
        for (y in 0 until S) for (x in 0 until S) {
            val i = y * S + x
            cells[(y / CELL) * GRID + x / CELL] += abs(a[i] - b[i]).toDouble()
        }
        cells.sort()
        return (cells[cells.size / 2 - 1] + cells[cells.size / 2]) / 2 / (CELL * CELL)
    }

    /** The first frame of each new shot, in seconds. */
    fun cuts(frames: List<FloatArray>, times: List<Double>): List<Double> {
        val n = min(frames.size, times.size)
        if (n < 4) return emptyList()
        val d = DoubleArray(n - 1) { change(frames[it], frames[it + 1]) }
        val found = mutableListOf<Pair<Int, Double>>()
        for (i in d.indices) {
            val from = max(0, i - 8)
            val to = min(d.size, i + 9)
            val around = d.copyOfRange(from, to).also { it.sort() }
            val usual = around[around.size / 2]
            if (d[i] > 0.006 && d[i] > usual * 3 + 0.002 && d[i] == around.last()) found += (i + 1) to d[i]
        }
        // Slow changes (a dissolve) never spike: compare frames a third of a second apart.
        val fps = (n - 1) / (times[n - 1] - times[0]).coerceAtLeast(0.1)
        val gap = (fps * 0.4).roundToInt().coerceAtLeast(3)
        if (n > gap * 4) {
            val wide = DoubleArray(n - gap) { change(frames[it], frames[it + gap]) }
            val usual = wide.sorted()[wide.size / 2]
            for (i in wide.indices) {
                val top = (max(0, i - gap)..min(wide.size - 1, i + gap)).all { wide[it] <= wide[i] }
                val at = i + gap / 2
                if (top && wide[i] > max(0.07, usual * 5) && found.none { abs(it.first - at) <= gap * 1.5 }) found += at to wide[i]
            }
        }
        // One change can spike twice (a flash in, a flash out): keep the stronger.
        val out = mutableListOf<Pair<Int, Double>>()
        for (c in found.sortedBy { it.first }) {
            val last = out.lastOrNull()
            if (last != null && times[c.first] - times[last.first] < 0.2) {
                if (c.second > last.second) out[out.size - 1] = c
            } else {
                out += c
            }
        }
        return out.map { r(times[it.first]) }
    }

    /**
     * How close each shot is, from the size of the face in it: 1.0 is the
     * widest the video gets. Null if there are too few faces to tell.
     */
    fun framing(cuts: List<Double>, faces: List<Pair<Double, Box?>>, duration: Double): List<Double>? {
        val bounds = listOf(0.0) + cuts.filter { it > 0 && it < duration } + duration
        val sizes = (0 until bounds.size - 1).map { k ->
            StyleLearner.median(faces.filter { it.first >= bounds[k] - 1e-6 && it.first < bounds[k + 1] - 1e-6 }.mapNotNull { it.second?.height })
        }
        val known = sizes.filterNotNull()
        if (known.size < 2 || known.size * 2 < sizes.size) return null
        val wide = known.sorted()[(known.size - 1) / 6]
        var last = 1.0
        return sizes.map { s ->
            if (s != null) last = r((s / wide).coerceIn(1.0, 1.5))
            last
        }
    }

    /** A photo card popping up over the speaker: when, how long, where. */
    data class Card(val t: Double, val d: Double, val box: Box)

    /**
     * Cards that pop in inside a shot: a solid block that changes and then
     * holds perfectly still while the speaker keeps moving.
     */
    fun cards(frames: List<FloatArray>, times: List<Double>, cuts: List<Double>, captionY: Double?): List<Card> {
        val n = min(frames.size, times.size)
        if (n < 12) return emptyList()
        val starts = listOf(0) + cuts.map { c -> times.indexOfFirst { it >= c - 1e-3 }.coerceAtLeast(0) } + n
        val fps = (n - 1) / (times[n - 1] - times[0]).coerceAtLeast(0.1)
        val k = (fps / 30).coerceAtLeast(0.3)
        fun f(x: Int) = (x * k).roundToInt().coerceAtLeast(1)
        val out = mutableListOf<Card>()
        for (s in 0 until starts.size - 1) {
            val a = starts[s]
            val b = starts[s + 1]
            var i = a + 1
            var before: Box? = null
            while (i < b - f(6)) {
                val from = max(a, i - f(3))
                val to = min(b - 1, i + f(5))
                val later = min(b - 1, to + f(6))
                val box = block(frames[from], frames[to], captionY)
                val still = box != null && later > to && inside(frames[to], frames[later], box) < 0.012
                if (box != null && still && before != null && same(before, box)) {
                    // Card shaped, not a strip along the edge (the table, a shoulder).
                    if (box.width in 0.1..0.75 && box.height in 0.07..0.6 && box.left > 0.02 && box.right < 0.98 && out.none { same(it.box, box) && times[i] - it.t < 0.6 }) {
                        var e = to
                        while (e + 1 < n && inside(frames[to], frames[e + 1], box) < 0.04) e++
                        out += Card(r(times[i]), r(times[e] - times[i]), box)
                        i += f(6)
                        before = null
                        continue
                    }
                }
                before = if (still) box else null
                i += f(2)
            }
        }
        return out
    }

    /** How many cards sit side by side when a group is complete (1: they come alone). */
    fun cluster(cards: List<Card>): Int {
        if (cards.size < 2) return 1
        val groups = mutableListOf<MutableList<Card>>()
        for (c in cards.sortedBy { it.t }) {
            val g = groups.lastOrNull()
            val row = g != null && abs(centre(g.last().box) - centre(c.box)) < 0.05 && c.t - g.last().t < 2.5 && c.box.left > g.last().box.left + g.last().box.width * 0.5
            if (row) g!! += c else groups += mutableListOf(c)
        }
        val sizes = groups.map { g ->
            val w = StyleLearner.median(g.map { it.box.width })!!
            // A group sits in the middle, so how far its last card reaches says how many there are,
            // even when the first one came in right on a cut.
            val reach = ((g.last().box.right - 0.5) * 2 / w).roundToInt()
            max(g.size, if (abs(g.last().box.right - 0.5) > w * 0.6) reach else 1).coerceIn(1, 4)
        }
        return StyleLearner.median(sizes.map { it.toDouble() })!!.roundToInt().coerceIn(1, 3)
    }

    private fun centre(b: Box) = (b.top + b.bottom) / 2

    private fun same(a: Box, b: Box) = abs(a.left - b.left) < 0.06 && abs(a.right - b.right) < 0.06 && abs(a.top - b.top) < 0.06 && abs(a.bottom - b.bottom) < 0.06

    private fun inside(a: FloatArray, b: FloatArray, box: Box): Double {
        var s = 0.0
        var n = 0
        for (y in (box.top * S).roundToInt() + 1 until (box.bottom * S).roundToInt() - 1) for (x in (box.left * S).roundToInt() + 1 until (box.right * S).roundToInt() - 1) {
            s += abs(a[y * S + x] - b[y * S + x])
            n++
        }
        return if (n == 0) 1.0 else s / n
    }

    /** The biggest solid block that changed between two frames, or null. */
    private fun block(a: FloatArray, b: FloatArray, captionY: Double?): Box? {
        val raw = BooleanArray(S * S) { abs(a[it] - b[it]) > 0.07f }
        captionY?.let { c -> for (y in 0 until S) if (abs((y + 0.5) / S - c) < 0.04) for (x in 0 until S) raw[y * S + x] = false }
        if (raw.count { it } < 40) return null
        val m = BooleanArray(S * S) { i ->
            val y = i / S
            val x = i % S
            var c = 0
            for (v in max(0, y - 1)..min(S - 1, y + 1)) for (u in max(0, x - 1)..min(S - 1, x + 1)) if (raw[v * S + u]) c++
            c >= 5
        }
        val seen = BooleanArray(S * S)
        var best = IntArray(0)
        val stack = IntArray(S * S)
        for (i0 in m.indices) {
            if (!m[i0] || seen[i0]) continue
            var top = 0
            stack[top++] = i0
            seen[i0] = true
            val got = ArrayList<Int>()
            while (top > 0) {
                val i = stack[--top]
                got += i
                val x = i % S
                if (x > 0 && m[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[top++] = i - 1 }
                if (x < S - 1 && m[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[top++] = i + 1 }
                if (i >= S && m[i - S] && !seen[i - S]) { seen[i - S] = true; stack[top++] = i - S }
                if (i < S * (S - 1) && m[i + S] && !seen[i + S]) { seen[i + S] = true; stack[top++] = i + S }
            }
            if (got.size > best.size) best = got.toIntArray()
        }
        if (best.size < 40) return null
        val x0 = best.minOf { it % S }; val x1 = best.maxOf { it % S } + 1
        val y0 = best.minOf { it / S }; val y1 = best.maxOf { it / S } + 1
        if (best.size < (x1 - x0) * (y1 - y0) * 0.7) return null
        return Box(x0.toDouble() / S, y0.toDouble() / S, x1.toDouble() / S, y1.toDouble() / S)
    }

    /**
     * The longest silence the video leaves between words, from the gaps in its
     * voice. Null with music underneath (it never goes quiet).
     */
    fun pause(spans: List<com.dawray.edity.plan.Speech.Span>, duration: Double): Double? {
        val gaps = spans.zipWithNext { a, b -> b.start - a.end }.filter { it > 0.05 }
        if (gaps.isEmpty()) return null
        // It does go quiet, but hardly ever: the dead air was cut right out.
        if (gaps.size < 3 || gaps.size < duration / 12) return r(gaps.max().coerceIn(0.08, 0.15))
        return r(gaps.sorted()[((gaps.size - 1) * 0.8).roundToInt()].coerceIn(0.08, 0.8))
    }

    private fun r(x: Double) = Math.round(x * 1000) / 1000.0
}
