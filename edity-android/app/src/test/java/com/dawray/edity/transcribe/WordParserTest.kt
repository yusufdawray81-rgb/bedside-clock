package com.dawray.edity.transcribe

import org.junit.Assert.assertEquals
import org.junit.Test

class WordParserTest {
    @Test fun parsesWordsAndGluesSplitPieces() {
        val raw = "0\t300\t Hello\n300\t500\t don\n500\t650\t't\n700\t900\t [BLANK_AUDIO]\n900\t1200\t go.\n"
        val words = WordParser.parse("c1", raw)
        assertEquals(listOf("Hello", "don't", "go."), words.map { it.text })
        assertEquals(0.3, words[1].t, 1e-9)
        assertEquals(0.35, words[1].d, 1e-9)
        assertEquals("c1", words[2].src)
    }

    @Test fun ignoresBrokenLines() {
        assertEquals(emptyList<Any>(), WordParser.parse("c1", "garbage\n\n1\tx\t hi\n"))
    }
}
