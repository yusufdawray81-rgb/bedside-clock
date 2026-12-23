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
        assertEquals(0.08, look.size, 1e-3)
        assertEquals(0.705, y, 0.01)
    }

    @Test fun rareTextIsNotCaptions() {
        assertNull(CaptionReader.summarise(listOf(line(1, 0.7), line(2, 0.7)), framesRead = 30))
    }

    @Test fun phrasesThatStayUpAreCaptionsButALogoIsNot() {
        val said = listOf("three words here", "one more hour", "read a book", "before you sleep", "go for walks")
        val lines = (0 until 20).flatMap { i ->
            listOf(line(i, 0.745, null).copy(content = said[i / 4]), line(i, 0.1, null).copy(content = "@name"))
        }
        assertEquals(0.745, CaptionReader.summarise(lines, framesRead = 20)!!.second, 1e-6)
        assertNull(CaptionReader.summarise(lines.filter { it.content == "@name" }, framesRead = 20))
    }

    @Test fun aPlainWallIsNotACaptionBox() {
        val wall = IntArray(60) { 0xFF907050.toInt() }
        val mixed = IntArray(60) { if (it % 3 == 0) 0xFF907050.toInt() else 0xFF203040.toInt() }
        assertNull(CaptionReader.box(wall, wall))
        assertEquals(0xFF907050.toInt(), CaptionReader.box(wall, mixed))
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

    @Test fun outlineSitsAroundShadowHangsBelow() {
        // 10 x 10 word: white fill in rows 3..6, black ring around it (outline).
        val w = 10
        val outline = IntArray(100) { i ->
            val x = i % w; val y = i / w
            when { y in 3..6 && x in 2..7 -> white; y in 2..7 && x in 1..8 -> black; else -> sky }
        }
        val o = CaptionReader.word(outline, sky, w)!!
        assertTrue(o.outline)
        assertTrue(!o.shadow)
        // Same fill, dark only below it (a drop shadow).
        val shadow = IntArray(100) { i ->
            val x = i % w; val y = i / w
            when { y in 3..6 && x in 2..7 -> white; y in 7..9 && x in 3..8 -> black; else -> sky }
        }
        val s = CaptionReader.word(shadow, sky, w)!!
        assertTrue(s.shadow)
        assertTrue(!s.outline)
    }

    @Test fun picksTheOutlineThicknessThatMatches() {
        // Pretend: edge ratio grows with thickness.
        assertEquals(0.12, CaptionReader.strokeWidth(0.6) { it * 5 }!!, 1e-9)
        assertNull(CaptionReader.strokeWidth(0.0) { it })
    }

    @Test fun twoLineCaptionsAreOneCaption() {
        val a = line(1, 0.70).copy(height = 0.06, words = 2, content = "this is", centerX = 0.5)
        val b = line(1, 0.76).copy(height = 0.06, words = 2, content = "my style", centerX = 0.5)
        val far = line(1, 0.2).copy(content = "title")
        val stacked = CaptionReader.stack(listOf(a, b, far), aspect = 9.0 / 16)
        assertEquals(2, stacked.size)
        val cap = stacked.first { it.rows == 2 }
        assertEquals(4, cap.words)
        assertEquals(0.73, cap.centerY, 1e-9)
    }

    @Test fun readsWordByWordCaptions() {
        val words = listOf("so", "so today", "so today we", "learn", "learn how", "learn how to", "edit", "edit fast")
        val lines = words.mapIndexed { i, t -> line(i, 0.7).copy(time = i / 3.0, content = t) }
        assertEquals("word", CaptionReader.animation(lines))
    }

    @Test fun capturedMidPopMeansPop() {
        // Each caption seen 3 frames; the first frame of each is smaller.
        val lines = (0 until 24).map { i ->
            val first = i % 3 == 0
            line(i, 0.7).copy(time = i / 3.0, content = "caption ${i / 3}", height = if (first) 0.05 else 0.06)
        }
        assertEquals("pop", CaptionReader.animation(lines))
        val still = lines.map { it.copy(height = 0.06) }
        assertEquals("none", CaptionReader.animation(still))
    }

    @Test fun learnsBoxBehindTheSaidWord() {
        val green = 0xFF22CC55.toInt()
        val lines = (1..8).map { line(it, 0.7, null).copy(wordBox = green) }
        val look = CaptionReader.look(lines)
        assertEquals("box", look.highlight)
        assertEquals(CaptionReader.quantise(green), com.dawray.edity.look.CaptionStyles.color(look.activeBox!!, 0))
    }

    @Test fun noYellowUnlessSeen() {
        val lines = (1..8).map { line(it, 0.7, null) }
        val look = CaptionReader.look(lines)
        assertEquals("#FFFFFF", look.active)
        assertEquals("none", look.highlight)
    }
}
