package com.dawray.edity.extras

import com.dawray.edity.look.Box
import com.dawray.edity.look.Layout
import com.dawray.edity.look.TimedWord

/** A word chosen for a stock photo, and what to search for. */
data class PhotoPick(val word: TimedWord, val query: String)

object Photos {
    const val SHOW_FOR = 1.6
    private val stop = setOf(
        "about", "after", "again", "because", "before", "being", "could", "doing", "every", "going", "gonna",
        "having", "maybe", "never", "other", "really", "right", "should", "something", "start", "still",
        "their", "there", "these", "thing", "things", "think", "those", "today", "want", "where", "which",
        "while", "would", "actually", "basically", "literally", "people", "everyone", "anything", "nothing",
    )

    /** How many photo moments a video of [duration] seconds gets (PRD: 2 to 4 per minute). */
    fun target(duration: Double, perMinute: Double): Int =
        if (duration < 6) 0 else maxOf(1, Math.round(duration / 60.0 * perMinute.coerceIn(2.0, 4.0)).toInt())

    /** Offline guess at nouns: longer words that aren't common filler. */
    fun candidates(words: List<TimedWord>): List<PhotoPick> = words.mapNotNull { w ->
        val clean = w.text.lowercase().filter { it.isLetter() }
        if (clean.length >= 5 && clean !in stop && !clean.endsWith("ly") && !clean.endsWith("ing")) PhotoPick(w, clean) else null
    }

    /**
     * Spreads [picks] across the video: at most [count], never during the hook,
     * and at least [minGap] seconds apart. Earlier entries in [picks] win.
     */
    fun spread(picks: List<PhotoPick>, count: Int, duration: Double, skipBefore: Double, minGap: Double = 4.0): List<PhotoPick> {
        if (count <= 0) return emptyList()
        val usable = picks.filter { it.word.start >= skipBefore && it.word.start + SHOW_FOR <= duration }
        // Aim for one pick per equal slice of the video, then fill gaps.
        val slice = (duration - skipBefore) / count
        val chosen = mutableListOf<PhotoPick>()
        for (k in 0 until count) {
            val from = skipBefore + k * slice
            val to = from + slice
            usable.firstOrNull { p -> p.word.start in from..to && chosen.none { kotlin.math.abs(it.word.start - p.word.start) < minGap } }
                ?.let { chosen += it }
        }
        return chosen.sortedBy { it.word.start }
    }

    /**
     * Where a photo goes: the biggest spot in the safe zone that keeps clear of
     * the faces and the hook, and still leaves room for a caption line.
     * Returns the photo box and the caption line to use while it shows.
     */
    fun place(faces: List<Box>, hook: Box?): Pair<Box, Double>? {
        val keepOut = faces.map { it.grow(0.06) } + listOfNotNull(hook)
        val safe = Layout.SAFE
        var best: Pair<Box, Double>? = null
        var bestArea = 0.0
        val step = 0.01
        var top = safe.top
        while (top < safe.bottom) {
            var bottom = top + 0.12
            while (bottom <= safe.bottom + 1e-9) {
                val box = Box(safe.left, top, safe.right, bottom)
                if (keepOut.none { it.overlaps(box) }) {
                    val captionY = captionSpot(box, keepOut)
                    if (captionY != null && box.width * box.height > bestArea) {
                        bestArea = box.width * box.height
                        best = box to captionY
                    }
                }
                bottom += step
            }
            top += step
        }
        // Photos taller than 40% of the screen feel like a cut-away, not a pop-in.
        return best?.let { (b, y) -> if (b.height > 0.4) Box(b.left, b.top, b.right, b.top + 0.4) to captionSpot(Box(b.left, b.top, b.right, b.top + 0.4), keepOut)!! else b to y }
    }

    private fun captionSpot(photo: Box, keepOut: List<Box>): Double? {
        var y = Layout.SAFE.bottom - Layout.CAPTION_H / 2
        while (y >= Layout.SAFE.top + Layout.CAPTION_H / 2) {
            val c = Layout.captionBox(y)
            if (!c.overlaps(photo) && keepOut.none { it.overlaps(c) }) return y
            y -= 0.01
        }
        return null
    }
}
