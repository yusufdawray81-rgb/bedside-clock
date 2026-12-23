package com.dawray.edity.style

import com.dawray.edity.look.Box
import com.dawray.edity.look.TimedWord
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.Zoom
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * How a video is built from start to finish: the opening, the middle and the
 * ending, how fast each part cuts, the title and the closing line, and when
 * pictures come in. Pure Kotlin so it can be unit-tested.
 */
object Structure {
    /** The opening: the first 5 seconds (or first fifth of a short video). */
    fun introLength(duration: Double) = min(5.0, duration * 0.2)

    fun outroLength(duration: Double) = min(5.0, duration * 0.2)

    /** Average seconds per shot in the opening, middle and ending. */
    fun sectionShots(cuts: List<Double>, duration: Double): Triple<Double, Double, Double> {
        val a = introLength(duration)
        val b = duration - outroLength(duration)
        fun shot(from: Double, to: Double): Double {
            val len = (to - from).coerceAtLeast(0.1)
            return len / (cuts.count { it > from && it <= to } + 1)
        }
        return Triple(shot(0.0, a), shot(a, b), shot(b, duration))
    }

    /** Groups text lines by height on screen (bands of 8% of the frame). */
    private fun bands(lines: List<TextLine>) = lines.groupBy { (it.centerY / 0.08).roundToInt() }

    /**
     * The title: text in the opening seconds that isn't the captions and doesn't
     * stay on screen all video (that's a username or watermark).
     */
    fun title(lines: List<TextLine>, captionY: Double?, duration: Double): TextBlock? {
        val end = max(3.0, min(6.0, duration * 0.3))
        return block(lines, captionY, inside = { it <= end }, outside = { it > end + 2.0 }, useText = false)
    }

    /** The closing line ("Follow for more"): text in the last seconds that isn't the captions. */
    fun ending(lines: List<TextLine>, captionY: Double?, duration: Double): TextBlock? {
        val start = duration - max(3.0, min(6.0, duration * 0.25))
        return block(lines, captionY, inside = { it >= start }, outside = { it < start - 2.0 }, useText = true)
    }

    private fun block(
        lines: List<TextLine>,
        captionY: Double?,
        inside: (Double) -> Boolean,
        outside: (Double) -> Boolean,
        useText: Boolean,
    ): TextBlock? {
        val candidates = lines.filter { inside(it.time) && (captionY == null || abs(it.centerY - captionY) > 0.08) }
        val best = bands(candidates)
            .filter { (band, ls) ->
                ls.map { it.frame }.distinct().size >= 2 &&
                    // Text that is also there outside this part of the video is a watermark.
                    lines.count { outside(it.time) && (it.centerY / 0.08).roundToInt() == band } <= 1
            }
            .maxByOrNull { (_, ls) -> ls.map { it.frame }.distinct().size }
            ?.value ?: return null
        val text = if (useText) best.groupingBy { tidy(it.content) }.eachCount().maxByOrNull { it.value }!!.key else ""
        return TextBlock(
            text = text,
            look = CaptionReader.look(best),
            y = round(StyleLearner.median(best.map { it.centerY })!!),
            from = round(best.minOf { it.time }),
            to = round(best.maxOf { it.time } + 0.33),
            lowercase = best.count { l -> l.content.none { it.isUpperCase() } } * 2 > best.size,
        )
    }

    private fun tidy(s: String) = s.trim().replace(Regex("\\s+"), " ")

    /**
     * Pictures in a video sampled every [step] seconds: cut-aways (no face in a
     * video that's mostly a speaker) and cards (a box that pops up beside the
     * face). Returns each with the frame index to label it from.
     */
    fun pictures(thumbs: List<FloatArray>, faces: List<Box?>, step: Double, withCards: Boolean = true): List<Pair<PictureEvent, Int>> {
        val n = min(thumbs.size, faces.size)
        if (n < 3) return emptyList()
        val events = mutableListOf<Pair<PictureEvent, Int>>()
        val faceShare = faces.take(n).count { it != null }.toDouble() / n
        if (faceShare >= 0.5) {
            var i = 0
            while (i < n) {
                if (faces[i] == null) {
                    var j = i
                    while (j < n && faces[j] == null) j++
                    val len = (j - i) * step
                    if (j - i >= 2 && len <= 8.0) events += PictureEvent(round(i * step), round(len), true, listOf(0.0, 0.0, 1.0, 1.0)) to (i + j) / 2
                    i = j
                } else {
                    i++
                }
            }
        }
        var i = if (withCards) 1 else n
        while (i < n) {
            val f0 = faces[i - 1]
            val f1 = faces[i]
            val box = if (f0 != null && f1 != null && still(f0, f1)) FrameMath.changedBox(thumbs[i - 1], thumbs[i], f1) else null
            if (box == null) { i++; continue }
            // It stays until it goes away in the same place, the face goes, or 8 seconds pass.
            var j = i + 1
            while (j < n && faces[j] != null && (j - i) * step < 8.0) {
                val gone = FrameMath.changedBox(thumbs[j - 1], thumbs[j], faces[j])
                if (gone != null && overlap(gone, box) > 0.5) break
                j++
            }
            events += PictureEvent(round(i * step), round((j - i) * step), false, listOf(box.left, box.top, box.width, box.height).map(::round)) to (i + j) / 2
            i = j + 1
        }
        return events.sortedBy { it.first.t }
    }

    private fun still(a: Box, b: Box) = abs((a.left + a.right) - (b.left + b.right)) / 2 < 0.05 && abs((a.top + a.bottom) - (b.top + b.bottom)) / 2 < 0.05

    private fun overlap(a: Box, b: Box): Double {
        val ix = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0.0)
        val iy = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0.0)
        return ix * iy / min(a.width * a.height, b.width * b.height).coerceAtLeast(1e-9)
    }

    /** Cuts that are really a picture appearing or leaving don't count as cuts. */
    fun cutsWithoutPictures(cuts: List<Double>, pictures: List<PictureEvent>, step: Double): List<Double> =
        cuts.filter { c -> pictures.none { abs(it.t - c) <= step * 1.01 || abs(it.t + it.d - c) <= step * 1.01 } }

    /**
     * Jump-zoom "cuts" so a clip cuts as often as the owner's videos do, part by
     * part. Only added inside long stretches with no real cut, snapped to the
     * start of a word, and never on top of a punch-in.
     */
    fun zoomCuts(
        words: List<TimedWord>,
        realCuts: List<Double>,
        duration: Double,
        shots: Triple<Double, Double, Double>,
        existing: List<Zoom>,
        scale: Double,
        anchor: Pair<Double, Double> = 0.5 to 0.4,
    ): List<Zoom> {
        val a = introLength(duration)
        val b = duration - outroLength(duration)
        fun target(t: Double) = when {
            t < a -> shots.first
            t >= b -> shots.third
            else -> shots.second
        }
        val bounds = (listOf(0.0) + realCuts.filter { it > 0 && it < duration } + duration).distinct().sorted()
        val starts = words.map { it.start }
        val out = mutableListOf<Zoom>()
        for (k in 0 until bounds.size - 1) {
            val from = bounds[k]
            val to = bounds[k + 1]
            val points = mutableListOf<Double>()
            var t = from
            while (true) {
                val shot = target(t)
                if (shot >= 4.0) { t += shot; if (t >= to) break; continue }
                val want = t + shot
                if (want > to - shot * 0.5) break
                val snapped = starts.filter { abs(it - want) <= 0.4 && it > t + 0.5 && it < to - 0.5 }.minByOrNull { abs(it - want) } ?: want
                points += snapped
                t = snapped
            }
            // Every other jump zooms in; the next one zooms back out.
            points.forEachIndexed { i, p ->
                if (i % 2 == 0) {
                    val end = points.getOrNull(i + 1) ?: to
                    if (end - p >= 0.3 && existing.none { z -> p < z.t + z.d && z.t < end }) {
                        out += Zoom(t = round(p), d = round(end - p), scale = round(scale.coerceIn(1.06, 1.2)), cx = anchor.first, cy = anchor.second, ease = Zooms.CUT)
                    }
                }
            }
        }
        return out
    }

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
