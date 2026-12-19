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
)

/** The pixels of one word: what's ink, what colour it is. */
data class WordInk(val color: Int, val outline: Boolean, val heavy: Boolean, val ink: Double = 0.0)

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
            said.isEmpty() || said.distinct().size * 2 >= said.size
        }.maxByOrNull { (_, ls) -> ls.map { it.frame }.distinct().size } ?: return null
        val frames = best.map { it.frame }.distinct().size
        if (frames < 3 || frames < framesRead * 0.25) return null

        val look = look(best)
        val y = StyleLearner.median(best.map { it.centerY })!!.coerceIn(0.12, 0.88)
        return look to Math.round(y * 1000) / 1000.0
    }

    /** The shared look of a group of lines: most common colours, median size and word count, most common font. */
    fun look(lines: List<TextLine>): CaptionLook {
        fun <T> mode(values: List<T>): T = values.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
        val text = mode(lines.map { quantise(it.text) })
        val accents = lines.mapNotNull { it.accent?.let(::quantise) }.filter { FrameMath.distance(it, text) > 90 }
        // Only a highlight colour that clearly shows up in the video, never a guess.
        val accent = if (accents.size >= lines.size * 0.4) mode(accents) else text
        val boxes = lines.mapNotNull { it.box?.let(::quantise) }
        return CaptionLook(
            text = CaptionStyles.hex(text),
            active = CaptionStyles.hex(accent),
            outline = lines.count { it.outline } * 2 >= lines.size,
            box = if (boxes.size * 2 >= lines.size) CaptionStyles.hex(mode(boxes)) else null,
            uppercase = lines.count { it.uppercase } * 2 > lines.size,
            // ML Kit's line box is about 0.8 of the font size.
            size = ((StyleLearner.median(lines.map { it.height })!! / 0.8)).coerceIn(0.035, 0.11).let { Math.round(it * 1000) / 1000.0 },
            font = mode(lines.map { it.font }),
            maxWords = StyleLearner.median(lines.map { it.words.toDouble() })!!.roundToInt().coerceIn(1, 6),
        )
    }

    /**
     * Reads one word's colours from its pixels. [ring] is the colour just
     * around the line (the background). Ink is anything clearly different.
     */
    fun word(pixels: IntArray, ring: Int): WordInk? {
        val ink = pixels.filter { FrameMath.distance(it, ring) > 70 }
        if (ink.size < 6) return null
        val dark = ink.filter { FrameMath.luminance(it) < 55 }
        val coloured = ink.filter { FrameMath.luminance(it) >= 55 }
        val main = if (coloured.size >= dark.size * 0.4) coloured else dark
        val color = main.groupingBy { quantise(it) }.eachCount().maxByOrNull { it.value }!!.key
        val outline = FrameMath.luminance(color) > 140 && dark.size >= ink.size * 0.15
        return WordInk(color, outline, heavy = ink.size >= pixels.size * 0.38, ink = ink.size.toDouble() / pixels.size)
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
