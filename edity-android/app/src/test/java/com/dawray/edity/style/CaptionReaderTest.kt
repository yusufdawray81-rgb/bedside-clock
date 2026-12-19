package com.dawray.edity.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionReaderTest {
    private val white = 0xFFFFFFFF.toInt()
    private val yellow = 0xFFFFE14D.toInt()
    private val black = 0xFF000000.toInt()
    private val sky = 0xFF6A8CB0.toInt()

    private fun line(frame: Int, y: Double, accent: Int? = yellow) =
        TextLine(frame, y, 0.06, 2, uppercase = true, text = white, accent = accent, outline = true, box = null, font = "classic")

    @Test fun recurringLinesAreTheCaptions() {
        val lines = (1..8).map { line(it, 0.7 + (it % 2) * 0.01) } + listOf(line(3, 0.1, null))
        val (look, y) = CaptionReader.summarise(lines, framesRead = 10)!!
        assertEquals("#FFFFFF", look.text)
        assertTrue(look.active != look.text)
        assertTrue(look.uppercase)
        assertTrue(look.outline)
        assertEquals(2, look.maxWords)
        assertEquals("classic", look.font)
        assertEquals(0.075, look.size, 1e-3)
        assertEquals(0.705, y, 0.01)
    }

    @Test fun rareTextIsNotCaptions() {
        assertNull(CaptionReader.summarise(listOf(line(1, 0.7), line(2, 0.7)), framesRead = 30))
    }

    @Test fun readsWhiteWordWithBlackOutline() {
        val pixels = IntArray(100) { i -> when { i < 40 -> white; i < 55 -> black; else -> sky } }
        val ink = CaptionReader.word(pixels, sky)
        assertNotNull(ink)
        assertEquals(white, ink!!.color)
        assertTrue(ink.outline)
        assertTrue(ink.heavy)
    }

    @Test fun findsASolidBox() {
        assertEquals(black, CaptionReader.box(IntArray(40) { black }))
        assertNull(CaptionReader.box(IntArray(40) { if (it % 2 == 0) black else white }))
    }
}
