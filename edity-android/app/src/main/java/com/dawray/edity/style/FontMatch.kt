package com.dawray.edity.style

import kotlin.math.abs
import kotlin.math.ln

/** One word read in a video: its box (pixels) and how much of the box is ink (the letters' fill). */
data class WordSample(val text: String, val width: Double, val height: Double, val ink: Double)

/** The same word drawn in one of Edity's fonts: tight box and ink share, drawn at [MEASURE_SIZE] px. */
data class FontShape(val width: Double, val height: Double, val ink: Double)

/** A font and weight that a video's text matched, and the letter size it was drawn at (pixels). */
data class FontFit(val font: String, val weight: Int, val em: Double)

/**
 * Finds which of Edity's fonts (and how bold) a video's captions use, by
 * drawing the very words that were read in each font and comparing their
 * shape (how wide for their height, how heavy) with the real thing. The
 * matched drawing also tells the true letter size: a lowercase word with
 * tall and hanging letters has a taller box than a capitals word at the same size.
 */
object FontMatch {
    /** Size words are drawn at for comparing. */
    const val MEASURE_SIZE = 96.0

    /**
     * Caption fonts to choose from: every font in the free preset library
     * (ids from the Text tool). Variable fonts are tried at several weights.
     */
    val candidates: List<String> get() = com.dawray.edity.presets.PresetLibrary.fonts.map { it.id }

    /** Fonts that can be drawn at any weight. */
    val variable = setOf("montserrat", "inter")
    val weights = listOf(500, 600, 700, 800, 900)

    /** Every font and weight tried, as (font, weight). Fixed fonts have one weight. */
    fun options(fonts: List<String> = candidates): List<Pair<String, Int>> =
        fonts.flatMap { f -> if (f in variable) weights.map { f to it } else listOf(f to fixedWeight(f)) }

    /** The weight a fixed font is drawn at, for describing it. */
    fun fixedWeight(font: String) = when (font) {
        "bebas", "clean", "serif", "mono", "hand", "oswald" -> 700
        "poppins", "playfair" -> 800
        "bangers", "luckiest", "lilita", "titan", "bungee", "righteous", "marker", "pacifico", "caveat", "tinos" -> 400
        else -> 900
    }

    val names = mapOf(
        "classic" to "Nunito", "montserrat" to "Montserrat", "poppins" to "Poppins", "bebas" to "Bebas Neue",
        "anton" to "Anton", "archivo" to "Archivo Black", "clean" to "a clean sans", "serif" to "a serif font",
        "mono" to "a typewriter font", "hand" to "handwriting", "inter" to "Inter", "tinos" to "a Times-like serif",
    ) + com.dawray.edity.presets.PresetLibrary.fonts.filter { it.id !in setOf("classic", "clean", "serif", "mono", "hand") }.associate { it.id to it.name }

    fun weightName(weight: Int) = when {
        weight >= 900 -> "black"
        weight >= 800 -> "extra bold"
        weight >= 700 -> "bold"
        weight >= 600 -> "semi-bold"
        else -> "medium"
    }

    fun score(obs: WordSample, f: FontShape): Double {
        if (obs.height <= 0 || f.height <= 0 || f.width <= 0) return Double.MAX_VALUE
        val shape = abs(ln((obs.width / obs.height) / (f.width / f.height)))
        return shape * 2 + abs(obs.ink - f.ink) * 3
    }

    private fun usable(samples: List<WordSample>) = samples.filter { s -> s.text.count { it.isLetter() } >= 3 && s.width > 0 && s.height > 0 }

    /** The best-fitting font for these words; [measure] draws a word in a font. */
    fun best(samples: List<WordSample>, measure: (font: String, text: String) -> FontShape?): String? =
        fit(samples, { f, _, t -> measure(f, t) }, candidates.map { it to fixedWeight(it) })?.font

    /**
     * The best font and weight for these words, and their letter size in
     * pixels. [measure] draws a word in a font at a weight, at [MEASURE_SIZE].
     */
    fun fit(
        samples: List<WordSample>,
        measure: (font: String, weight: Int, text: String) -> FontShape?,
        options: List<Pair<String, Int>> = options(),
    ): FontFit? {
        val words = usable(samples)
        if (words.isEmpty()) return null
        val (font, weight) = options.minByOrNull { (font, weight) ->
            words.sumOf { s -> measure(font, weight, s.text)?.let { score(s, it) } ?: 10.0 }
        } ?: return null
        // Letter size: how tall the real word is against the same word drawn at a known size.
        val ems = words.mapNotNull { s -> measure(font, weight, s.text)?.takeIf { it.height > 0 }?.let { s.height / it.height * MEASURE_SIZE } }
        val em = StyleLearner.median(ems) ?: return null
        return FontFit(font, weight, em)
    }
}
