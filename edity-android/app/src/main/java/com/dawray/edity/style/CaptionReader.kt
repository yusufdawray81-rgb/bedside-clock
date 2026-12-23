package com.dawray.edity.style

import com.dawray.edity.look.CaptionStyles
import com.dawray.edity.plan.CaptionLook
import kotlin.math.roundToInt

/** One line of on-screen text found in one frame, with its colours already read. */
data class TextLine(
    val frame: Int,
    /** Centre of the line, fraction of the frame height. */
    val centerY: Double,
    /** Line height as a fraction of the frame width. */
    val height: Double,
    val words: Int,
    val uppercase: Boolean,
    /** Colour of most of the words. */
    val text: Int,
    /** A word in a different colour (the highlighted word), if any. */
    val accent: Int?,
    val outline: Boolean,
    val box: Int?,
    /** Closest of Edity's fonts (see FontMatch). */
    val font: String = "classic",
    /** Seconds into the video. */
    val time: Double = 0.0,
    /** The words read. */
    val content: String = "",
    /** Letter size as a fraction of the frame width, from the matched font (null: guess from [height]). */
    val em: Double? = null,
    /** Font weight of the matched font. */
    val weight: Int = 800,
    /** Outline thickness as a fraction of the letter size (0 when there's no outline). */
    val stroke: Double = 0.0,
    val strokeColor: Int = 0xFF000000.toInt(),
    /** Drop shadow strength 0..1. */
    val shadow: Double = 0.0,
    /** Colour of a box behind just one word (the word being said), if any. */
    val wordBox: Int? = null,
    /** One word is drawn clearly bigger than the rest. */
    val bigWord: Boolean = false,
    /** Centre of the line across, fraction of the frame width. */
    val centerX: Double = 0.5,
    /** Lines of text this caption is made of (2 when it wraps). */
    val rows: Int = 1,
    /** Words not said yet are dimmer than the ones already said: the colour they wait in. */
    val waiting: Int? = null,
)

/**
 * The pixels of one word: what's ink, what colour it is. [ink] is the share
 * of the word's box that is letter fill; [edge] is dark edge pixels (an
 * outline or a shadow) for every fill pixel; [drop] is how far the dark
 * pixels sit below the fill, as a fraction of the word's height (a shadow
 * hangs below, an outline sits evenly around).
 */
data class WordInk(
    val color: Int,
    val outline: Boolean,
    val heavy: Boolean,
    val ink: Double = 0.0,
    val edge: Double = 0.0,
    val drop: Double = 0.0,
    val shadow: Boolean = false,
    val edgeColor: Int = 0xFF000000.toInt(),
)

/**
 * Works out a video's caption look from the text lines seen across its frames.
 * Captions are the text that keeps coming back at about the same height.
 */
object CaptionReader {
    /** The caption look and line position, or null if the video has no captions. */
    fun summarise(lines: List<TextLine>, framesRead: Int): Pair<CaptionLook, Double>? {
        if (lines.isEmpty() || framesRead == 0) return null
        // Group by height on screen (bands of 8% of the frame).
        val bands = lines.groupBy { (it.centerY / 0.08).roundToInt() }
        // Captions keep changing; text that never changes (a username, a logo) isn't captions.
        val (_, best) = bands.filter { (_, ls) ->
            val said = ls.map { it.content.lowercase() }.filter { it.isNotBlank() }
            val different = said.distinct().size
            // Phrases that stay up a second or more are read several times each, so count how many there are too.
            said.isEmpty() || different * 2 >= said.size || (different >= 4 && different * 7 >= said.size)
        }.maxByOrNull { (_, ls) -> ls.map { it.frame }.distinct().size } ?: return null
        val frames = best.map { it.frame }.distinct().size
        if (frames < 3 || frames < framesRead * 0.25) return null

        val look = look(best).copy(animation = animation(best))
        val y = StyleLearner.median(best.map { it.centerY })!!.coerceIn(0.12, 0.88)
        return look to Math.round(y * 1000) / 1000.0
    }

    /**
     * Puts lines of one frame that sit right on top of each other (a caption
     * that wraps onto two lines) together as one. [aspect] is the frame's
     * width / height.
     */
    fun stack(lines: List<TextLine>, aspect: Double): List<TextLine> {
        val out = mutableListOf<TextLine>()
        for ((_, inFrame) in lines.groupBy { it.frame }) {
            val sorted = inFrame.sortedBy { it.centerY }.toMutableList()
            var i = 0
            while (i < sorted.size) {
                var cur = sorted[i]
                var j = i + 1
                while (j < sorted.size) {
                    val next = sorted[j]
                    // Line height as a fraction of the frame height.
                    val gap = (next.centerY - cur.centerY) / cur.rows
                    val lineH = maxOf(cur.height, next.height) * aspect
                    val sameLook = FrameMath.distance(quantise(cur.text), quantise(next.text)) < 60 && kotlin.math.abs(next.height - cur.height) < cur.height * 0.35
                    if (gap > lineH * 1.9 || !sameLook || kotlin.math.abs(next.centerX - cur.centerX) > 0.2) break
                    cur = cur.copy(
                        centerY = (cur.centerY * cur.rows + next.centerY) / (cur.rows + 1),
                        words = cur.words + next.words,
                        rows = cur.rows + 1,
                        content = cur.content + " " + next.content,
                        accent = cur.accent ?: next.accent,
                        wordBox = cur.wordBox ?: next.wordBox,
                        bigWord = cur.bigWord || next.bigWord,
                    )
                    j++
                }
                out += cur
                i = j
            }
        }
        return out.sortedWith(compareBy({ it.frame }, { it.centerY }))
    }

    /**
     * How captions come in, from frames in a row: one word at a time
     * ("word"), growing in ("pop"), sliding up ("slide"), or just appearing
     * ("none"). Frames are about a third of a second apart, so a quick pop is
     * only caught now and then; with too few captions to tell, it's "pop".
     */
    fun animation(lines: List<TextLine>): String {
        val seq = lines.sortedBy { it.time }
        var grow = 0; var fresh = 0; var measured = 0; var popped = 0; var slid = 0
        for (k in 0 until seq.size - 1) {
            val a = seq[k]
            val b = seq[k + 1]
            if (b.time - a.time > 0.5 || b.frame == a.frame) continue
            val ta = a.content.lowercase().trim()
            val tb = b.content.lowercase().trim()
            if (ta.isEmpty() || tb.isEmpty()) continue
            when {
                ta == tb -> {
                    // Same caption in two frames: was the first caught mid-animation?
                    val first = seq.getOrNull(k - 1)
                    val isStart = first == null || a.time - first.time > 0.5 || first.content.lowercase().trim() != ta
                    if (isStart) {
                        measured++
                        val ha = a.em ?: a.height
                        val hb = b.em ?: b.height
                        if (ha < hb * 0.92 || ha > hb * 1.12) popped++
                        else if (kotlin.math.abs(a.centerY - b.centerY) > 0.015) slid++
                    }
                }
                tb.startsWith(ta) && tb.length > ta.length -> grow++
                else -> fresh++
            }
        }
        return when {
            grow >= 3 && grow >= (fresh + grow) * 0.35 -> "word"
            measured < 5 -> "pop"
            popped >= measured * 0.15 -> "pop"
            slid >= measured * 0.15 -> "slide"
            else -> "none"
        }
    }

    /** The shared look of a group of lines: most common colours, median size and word count, most common font. */
    fun look(lines: List<TextLine>): CaptionLook {
        fun <T> mode(values: List<T>): T = values.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
        val text = mode(lines.map { quantise(it.text) })
        val accents = lines.mapNotNull { it.accent?.let(::quantise) }.filter { FrameMath.distance(it, text) > 90 }
        // Only a highlight colour that clearly shows up in the video, never a guess.
        val accent = if (accents.size >= lines.size * 0.4) mode(accents) else text
        val boxes = lines.mapNotNull { it.box?.let(::quantise) }
        val font = mode(lines.map { it.font })
        val outline = lines.count { it.outline } * 2 >= lines.size
        // The word being said: its own box, bigger letters, a different colour, or nothing.
        val wordBoxes = lines.mapNotNull { it.wordBox?.let(::quantise) }
        val activeBox = if (wordBoxes.size >= lines.size * 0.3) mode(wordBoxes) else null
        // Words that fill in as they're said show up half-filled in some frames, always from the left.
        val waiting = lines.mapNotNull { it.waiting?.let(::quantise) }
        val fills = waiting.size >= 3 && waiting.size >= lines.count { it.words > 1 } * 0.15
        val highlight = when {
            fills -> "fill"
            activeBox != null -> "box"
            accent != text -> "color"
            lines.count { it.bigWord } >= lines.size * 0.3 -> "scale"
            else -> "none"
        }
        return CaptionLook(
            text = CaptionStyles.hex(text),
            active = CaptionStyles.hex(if (fills) text else accent),
            outline = outline,
            box = if (boxes.size * 2 >= lines.size) CaptionStyles.hex(mode(boxes)) else null,
            uppercase = lines.count { it.uppercase } * 2 > lines.size,
            size = size(lines),
            font = font,
            maxWords = longest(lines),
            phrases = fills || longest(lines) in 2..4,
            keepStops = lines.count { it.content.trimEnd().endsWith('.') } >= maxOf(2.0, lines.size * 0.08),
            dim = if (fills) CaptionStyles.hex(mode(waiting)) else CaptionLook().dim,
            lines = if (lines.count { it.rows >= 2 } * 2 >= lines.size) 2 else 1,
            weight = StyleLearner.median(lines.filter { it.font == font }.map { it.weight.toDouble() })?.roundToInt() ?: 800,
            stroke = if (outline) round(StyleLearner.median(lines.filter { it.outline && it.stroke > 0 }.map { it.stroke }) ?: 0.12) else 0.0,
            strokeColor = CaptionStyles.hex(mode(lines.filter { it.outline }.map { quantise(it.strokeColor) }.ifEmpty { listOf(0xFF000000.toInt()) })),
            shadow = round(StyleLearner.median(lines.map { it.shadow }) ?: 0.0),
            highlight = highlight,
            activeBox = activeBox?.let(CaptionStyles::hex),
        )
    }

    /** Words in a full line: most of its captions are this long or shorter. */
    private fun longest(lines: List<TextLine>): Int {
        val counts = lines.map { it.words }.sorted()
        return counts[((counts.size - 1) * 0.8).toInt()].coerceIn(1, 8)
    }

    /**
     * Whether a line is part-way through filling in: the first words in one
     * colour, all the rest in one plain dimmer grey. Returns that grey.
     */
    fun waiting(colors: List<Int>): Int? {
        if (colors.size < 2) return null
        val bright = colors.first()
        val dim = colors.last()
        fun plain(c: Int) = FrameMath.saturation((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF) < 0.25
        if (!plain(dim) || FrameMath.luminance(bright) - FrameMath.luminance(dim) < 45 || FrameMath.luminance(dim) < 60) return null
        val turn = colors.indexOfFirst { FrameMath.distance(it, bright) > FrameMath.distance(it, dim) }
        val clean = colors.withIndex().all { (i, c) -> if (i < turn) FrameMath.distance(c, bright) < 60 else FrameMath.distance(c, dim) < 60 }
        return if (turn >= 1 && clean) dim else null
    }

    /** Letter size (fraction of frame width): from the matched font when known, else from the line's height. */
    fun size(lines: List<TextLine>): Double {
        val ems = lines.mapNotNull { it.em }
        // ML Kit's line box is about 0.8 of the font size for capitals, about 1.0 with hanging letters.
        val guess = ems.ifEmpty { lines.map { it.height / if (it.uppercase) 0.75 else 0.95 } }
        return round(StyleLearner.median(guess)!!.coerceIn(0.03, 0.12))
    }

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0

    /**
     * Reads one word's colours from its pixels. [ring] is the colour just
     * around the line (the background). Ink is anything clearly different.
     */
    fun word(pixels: IntArray, ring: Int, width: Int = 0): WordInk? {
        val ink = pixels.filter { FrameMath.distance(it, ring) > 70 }
        if (ink.size < 6) return null
        val dark = ink.filter { FrameMath.luminance(it) < 55 }
        val coloured = ink.filter { FrameMath.luminance(it) >= 55 }
        val main = if (coloured.size >= dark.size * 0.4) coloured else dark
        val color = main.groupingBy { quantise(it) }.eachCount().maxByOrNull { it.value }!!.key
        val light = FrameMath.luminance(color) > 140
        val edgePixels = if (light) dark else emptyList()
        val edge = if (light && coloured.isNotEmpty()) dark.size.toDouble() / coloured.size else 0.0
        // Where the dark pixels sit against the letters: evenly around (outline) or below (shadow).
        var drop = 0.0
        if (width > 0 && light && dark.size >= 4 && coloured.size >= 4) {
            val h = pixels.size / width
            var dy = 0.0; var dn = 0; var fy = 0.0; var fn = 0
            for (i in pixels.indices) {
                val p = pixels[i]
                if (FrameMath.distance(p, ring) <= 70) continue
                val y = (i / width).toDouble()
                if (FrameMath.luminance(p) < 55) { dy += y; dn++ } else { fy += y; fn++ }
            }
            if (dn > 0 && fn > 0 && h > 0) drop = (dy / dn - fy / fn) / h
        }
        val hasEdge = light && dark.size >= ink.size * 0.15
        val shadow = hasEdge && drop > 0.06
        return WordInk(
            color = color,
            outline = hasEdge && !shadow,
            heavy = ink.size >= pixels.size * 0.38,
            ink = main.size.toDouble() / pixels.size,
            edge = edge,
            drop = drop,
            shadow = shadow,
            edgeColor = if (edgePixels.isEmpty()) 0xFF000000.toInt() else average(edgePixels.toIntArray()),
        )
    }

    /**
     * Outline thickness (fraction of the letter size) whose dark-edge-to-fill
     * ratio is closest to [edge]; [measure] draws the word with an outline of
     * that thickness and returns its edge ratio.
     */
    fun strokeWidth(edge: Double, measure: (Double) -> Double?): Double? {
        if (edge <= 0) return null
        return STROKES.minByOrNull { s -> measure(s)?.let { kotlin.math.abs(it - edge) } ?: Double.MAX_VALUE }
    }

    val STROKES = listOf(0.04, 0.06, 0.08, 0.1, 0.12, 0.14, 0.17, 0.2, 0.24, 0.28)

    /** Shadow strength 0..1 from how much dark edge there is. */
    fun shadowStrength(edge: Double): Double = (edge * 2.5).coerceIn(0.2, 1.0)

    /** The same, but a plain wall behind the words isn't a box: a box stops, so further [out] the colour changes. */
    fun box(ring: IntArray, out: IntArray): Int? = box(ring)?.takeIf { c ->
        out.count { FrameMath.distance(it, c) < 30 } < out.size * 0.6
    }

    /** Whether the ring around a line is a solid box (plain colour, very even). */
    fun box(ring: IntArray): Int? {
        if (ring.isEmpty()) return null
        val mean = average(ring)
        val spread = ring.map { FrameMath.distance(it, mean) }.average()
        return if (spread < 14) mean else null
    }

    fun average(pixels: IntArray): Int {
        var r = 0L; var g = 0L; var b = 0L
        for (p in pixels) { r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF }
        val n = pixels.size.coerceAtLeast(1)
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    /** Rounds a colour to steps of 32 so near-identical colours count as one, snapping near-white and near-black. */
    fun quantise(c: Int): Int {
        val l = FrameMath.luminance(c)
        if (l > 225 && FrameMath.saturation((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF) < 0.12) return 0xFFFFFFFF.toInt()
        if (l < 35) return 0xFF000000.toInt()
        fun q(v: Int) = ((v / 32) * 32 + 16).coerceAtMost(255)
        return (0xFF shl 24) or (q((c shr 16) and 0xFF) shl 16) or (q((c shr 8) and 0xFF) shl 8) or q(c and 0xFF)
    }
}
