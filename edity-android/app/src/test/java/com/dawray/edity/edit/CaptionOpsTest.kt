package com.dawray.edity.edit

import com.dawray.edity.look.TimedWord
import com.dawray.edity.extras.PhotoTopics
import com.dawray.edity.extras.StockPhotos
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Hook
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionOpsTest {
    private val plan = EditPlan(
        sources = listOf(Source("a", "u", 10.0)),
        segments = listOf(Segment("a", 0.0, 10.0)),
        words = listOf(Word("a", 1.0, 0.5, "read"), Word("a", 1.5, 0.5, "free"), Word("a", 2.0, 1.0, "pages")),
        hook = Hook("three things", 0.0, 2.0),
    )

    @Test fun sameNumberOfWordsKeepsTheTiming() {
        val next = CaptionOps.retype(plan, listOf(0, 1, 2), " read three pages ")
        assertEquals(listOf("read", "three", "pages"), next.words.map { it.text })
        assertEquals(plan.words.map { it.t }, next.words.map { it.t })
    }

    @Test fun moreOrFewerWordsShareTheSameTime() {
        val next = CaptionOps.retype(plan, listOf(1, 2), "only three pages")
        assertEquals(listOf("read", "only", "three", "pages"), next.words.map { it.text })
        assertEquals(1.5, next.words[1].t, 1e-6)
        assertEquals(3.0, next.words.last().end, 1e-6)
        assertTrue(next.words.zipWithNext().all { (a, b) -> b.t >= a.end - 1e-6 })
        assertEquals(plan, CaptionOps.retype(plan, listOf(0), "  "))
    }

    @Test fun titleStaysInsideTheVideo() {
        assertEquals(8.0, TitleOps.move(plan, 50.0).hook!!.start, 1e-6)
        assertEquals(0.4, TitleOps.time(plan, 0.0, 0.1).hook!!.end, 1e-6)
        assertEquals(0.85, TitleOps.place(plan, 5.0, 1.0).hook!!.top, 1e-6)
    }

    @Test fun faithBeatsThingsAndThingsBeatTimes() {
        fun best(s: String) = PhotoTopics.best(s.split(" ").mapIndexed { i, w -> TimedWord(w, i * 0.3, i * 0.3 + 0.25, false, i) })?.second?.id
        assertEquals("quran", best("read a page of Quran every morning on your phone."))
        assertEquals("book", best("I read good books every morning"))
        assertEquals("sunrise", best("every single morning"))
        assertNull(best("um so yeah"))
    }

    @Test fun busyLibraryIsNotAnEmptyOne() {
        assertTrue(StockPhotos.busy("{\"error\":{\"code\":\"cirrussearch-too-busy-error\",\"info\":\"x\"}}"))
        assertTrue(StockPhotos.busy("{\"servedby\":\"x\",\"error\":{\"code\":\"maxlag\"}}"))
        assertTrue(!StockPhotos.busy("{\"batchcomplete\":true,\"query\":{\"pages\":[{\"title\":\"error\"}]}}"))
    }

    @Test fun picturesThatDontShowItAreLeftOut() {
        fun photo(title: String, w: Int = 1600) = StockPhotos.Photo(title, "u", "t", "", "CC0", "p", 1.0, "Openverse", title = title, width = w)
        assertEquals(0.0, StockPhotos.suits(photo("A cow in a field"), "prayer rug"), 1e-6)
        assertTrue(StockPhotos.suits(photo("Map of the mosque interior"), "mosque interior") < StockPhotos.suits(photo("Mosque interior"), "mosque interior"))
        assertEquals("Prayer rug", StockPhotos.rank(listOf(photo("Rug"), photo("Prayer rug")), "prayer rug").first().title)
    }
}
