package com.dawray.edity.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FontMatchTest {
    // A pretend renderer: Bebas is narrow, Archivo is wide and heavy, the rest in between.
    private val shapes = mapOf(
        "bebas" to FontShape(0.4, 1.0, 0.45),
        "archivo" to FontShape(0.9, 1.0, 0.6),
        "classic" to FontShape(0.65, 1.0, 0.4),
    )
    private fun measure(font: String, text: String) = shapes[font]?.let { it.copy(width = it.width * text.length) }

    @Test fun picksTheFontWithTheSameShape() {
        val narrow = listOf(WordSample("HELLO", 2.0 * 50, 50.0, 0.45), WordSample("WORLD", 2.0 * 50, 50.0, 0.44))
        assertEquals("bebas", FontMatch.best(narrow, ::measure))
        val wide = listOf(WordSample("HELLO", 4.5 * 50, 50.0, 0.6))
        assertEquals("archivo", FontMatch.best(wide, ::measure))
    }

    @Test fun tooShortWordsTellNothing() {
        assertNull(FontMatch.best(listOf(WordSample("A", 10.0, 50.0, 0.5), WordSample("12", 10.0, 50.0, 0.5)), ::measure))
    }

    @Test fun everyCandidateHasAName() {
        FontMatch.candidates.forEach { assert(FontMatch.names.containsKey(it)) }
    }

    @Test fun findsWeightAndTrueSize() {
        // Montserrat gets heavier with weight; words drawn at 96 px are 70 px tall.
        fun m(font: String, weight: Int, text: String): FontShape? =
            if (font != "montserrat") null else FontShape(0.6 * 70 * text.length, 70.0, 0.25 + (weight - 500) / 1000.0)
        val words = listOf(WordSample("HELLO", 0.6 * 35 * 5, 35.0, 0.6), WordSample("THERE", 0.6 * 35 * 5, 35.0, 0.6))
        val fit = FontMatch.fit(words, ::m, FontMatch.options(listOf("montserrat")))!!
        assertEquals(800, fit.weight)
        assertEquals(48.0, fit.em, 1e-6)
    }
}
