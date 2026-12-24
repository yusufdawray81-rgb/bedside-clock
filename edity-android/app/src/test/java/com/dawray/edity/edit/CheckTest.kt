package com.dawray.edity.edit

import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Overlay
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckTest {
    /** "Read a book um read a good book. Then sleep." with the first try and the um cut. */
    private val plan: EditPlan = run {
        val text = "Read a book um read a good book. Then sleep.".split(" ")
        val cut = listOf("retake", "retake", "retake", "filler")
        EditPlan(
            sources = listOf(Source("a", "x", 6.0)),
            segments = listOf(Segment("a", 2.0, 5.0)),
            words = text.mapIndexed { i, t -> Word("a", i * 0.5, 0.4, t, cut = cut.getOrNull(i)) },
            overlays = listOf(Overlay(url = "u", file = "p.jpg", t = 1.55, d = 0.8, box = listOf(0.2, 0.5, 0.2, 0.2), look = "cluster")),
        )
    }

    private fun EditPlan.text() = Check.read(this).map { line ->
        line.joinToString(" ") { when (it) { is Check.Said -> it.text; is Check.Gone -> "[${it.text}]"; is Check.Pictures -> "<${it.group.members.size}>" } }
    }

    @Test fun readsInOrderWithCutsAndPhotosInPlace() {
        assertEquals(listOf("[Read a book] [um] read a good book. <1>", "Then sleep."), plan.text())
    }

    @Test fun aWordCanGoAndComeBack() {
        val good = Check.read(plan).flatten().filterIsInstance<Check.Said>().first { it.text == "good" }
        val less = Check.cut(plan, good)
        assertTrue(less.duration < plan.duration)
        assertEquals("[Read a book] [um] read a [good] book.", less.text().first().substringBefore(" <"))
        val gone = Check.read(less).flatten().filterIsInstance<Check.Gone>().first { it.text == "good" }
        val back = Check.restore(less, gone)
        assertTrue(back.text().first().contains("read a good book."))
        assertEquals(plan.duration, back.duration, 0.15)
    }

    @Test fun flagsRepeatsPausesAndClippedWords() {
        fun looks(p: EditPlan) = Check.read(p).flatten().filterIsInstance<Check.Said>().filter { it.look != null }.map { it.text }
        assertEquals(emptyList<String>(), looks(plan))
        val whole = plan.copy(segments = listOf(Segment("a", 0.0, 5.0)), words = "read a book then read a book now".split(" ").mapIndexed { i, t -> Word("a", i * 0.5, 0.4, t) })
        assertEquals(listOf("read", "a", "book"), looks(whole))
        val clipped = plan.copy(segments = listOf(Segment("a", 2.0, 4.7)))
        assertEquals(listOf("sleep."), looks(clipped))
        val gap = plan.copy(words = plan.words.mapIndexed { i, w -> if (i == 9) w.copy(t = 5.4) else w }, segments = listOf(Segment("a", 2.0, 6.0)))
        assertEquals(listOf("Then"), looks(gap))
    }

    @Test fun followsTheVoice() {
        val read = Check.read(plan)
        assertEquals("a", Check.wordAt(read, 0.6)?.text)
        assertEquals("sleep.", Check.wordAt(read, 2.9)?.text)
        assertNull(Check.wordAt(read, -1.0))
    }

    @Test fun aVideoWithNoWordsIsJustItsPhotos() {
        assertEquals(listOf("<1>"), plan.copy(words = emptyList()).text())
        assertEquals(emptyList<String>(), plan.copy(words = emptyList(), overlays = emptyList()).text())
    }
}
