package com.dawray.edity.style

import kotlin.math.abs
import kotlin.math.ln

/** One word read in a video: its box (pixels) and how much of the box is ink. */
data class WordSample(val text: String, val width: Double, val height: Double, val ink: Double)

/** The same word drawn in one of Edity's fonts: tight box and ink share. */
data class FontShape(val width: Double, val height: Double, val ink: Double)

/**
 * Finds which of Edity's fonts a video's captions use, by drawing the very
 * words that were read in each font and comparing their shape (how wide for
 * their height, how heavy) with the real thing.
 */
object FontMatch {
    /** Caption fonts to choose from (ids from the Text tool). */
    val candidates = listOf("classic", "montserrat", "poppins", "bebas", "anton", "archivo", "clean", "serif")

    val names = mapOf(
        "classic" to "Nunito", "montserrat" to "Montserrat", "poppins" to "Poppins", "bebas" to "Bebas Neue",
        "anton" to "Anton", "archivo" to "Archivo Black", "clean" to "a clean sans", "serif" to "a serif font",
        "mono" to "a typewriter font", "hand" to "handwriting",
    )

    fun score(obs: WordSample, f: FontShape): Double {
        if (obs.height <= 0 || f.height <= 0 || f.width <= 0) return Double.MAX_VALUE
        val shape = abs(ln((obs.width / obs.height) / (f.width / f.height)))
        return shape * 2 + abs(obs.ink - f.ink) * 3
    }

    /** The best-fitting font for these words; [measure] draws a word in a font. */
    fun best(samples: List<WordSample>, measure: (font: String, text: String) -> FontShape?): String? {
        val usable = samples.filter { s -> s.text.count { it.isLetter() } >= 3 && s.width > 0 && s.height > 0 }
        if (usable.isEmpty()) return null
        return candidates.minByOrNull { font ->
            usable.sumOf { s -> measure(font, s.text)?.let { score(s, it) } ?: 10.0 }
        }
    }
}
