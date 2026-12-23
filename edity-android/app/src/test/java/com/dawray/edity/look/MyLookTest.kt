package com.dawray.edity.look

import com.dawray.edity.extras.Clusters
import com.dawray.edity.plan.Tidy
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The owner's look: how captions break, what the title says, where photos go, how shots are framed. */
class MyLookTest {
    private fun say(text: String, from: Double = 0.0, each: Double = 0.3): List<TimedWord> {
        var t = from
        return text.split(" ").mapIndexed { i, w -> TimedWord(w, t, t + each - 0.02, false, i).also { t += each + if (w.last() in ".?!") 0.1 else 0.0 } }
    }

    @Test fun captionsBreakWhereAPersonWould() {
        val script = "Here are the three non-negotiables for 2027. Pray your five times daily salah on time without fail. " +
            "Read at least three pages of Quran without fail every day. Make dhikr in the morning and evening. " +
            "Spend one hour a day building something that you're actually passionate about. Follow me for more tips and tricks."
        val got = Captions.phrases(say(script)).map { it.text }
        println(got.joinToString(" / "))
        assertTrue(got.all { it.split(" ").size <= 3 })
        // Never left hanging on "of", "your" or "in" at the end of a line.
        assertTrue(got.none { it.substringAfterLast(' ').lowercase() in setOf("of", "your", "in", "and", "for", "a") })
        for (line in listOf("for 2027.", "without fail.", "of Quran", "every day.", "in the morning", "and evening.", "Follow me", "and tricks.")) assertTrue("$line in $got", line in got)
    }

    @Test fun titleComesFromTheHook() {
        assertEquals("the habits that changed my whole year", TitleWriter.write(say("Here are the three habits that changed my whole year and you should start with the first one."))?.first)
        fun title(s: String, ai: String? = null) = TitleWriter.write(say(s), ai)?.first
        assertEquals("the 2027 non-negotiables", title("Here are the three non-negotiables for 2027. Pray your five."))
        assertEquals("how to wake up early", title("So today I'm going to show you how to wake up early. First, sleep."))
        assertEquals("how to make money online", title("If you want to make money online, listen to this."))
        assertEquals("the habits that changed my life", title("These are the five habits that changed my life."))
        assertEquals("stop scrolling in the morning", title("Stop scrolling in the morning. It ruins you."))
    }

    @Test fun titleIgnoresBadSuggestions() {
        val words = say("I tried this for thirty days and my grades went up. Wow.")
        assertEquals("my grades went up", TitleWriter.write(words, "My Grades Went Up")?.first)
        // Nothing to do with what was said, a count, or an age.
        assertFalse(TitleWriter.write(words, "Unlock your potential")!!.first.contains("potential"))
        assertNull(TitleWriter.check("five grades tips", setOf("grades")))
        assertNull(TitleWriter.check("grades of a 17 year old", setOf("grades", "17")))
    }

    @Test fun titleLeavesWithTheHook() {
        assertEquals(2.2, TitleWriter.hookEnd(say("Here are the three non-negotiables for 2027. Pray your five."), 20.0), 0.01)
        assertEquals(4.5, TitleWriter.hookEnd(say("Here is a very long opening sentence that keeps going and going on. Next.", each = 0.5), 20.0), 0.01)
    }

    @Test fun numbersBecomeDigits() {
        fun w(s: String) = s.split(" ").mapIndexed { i, x -> Word("c1", i * 0.3, 0.25, x) }
        assertEquals("for 2027.", Tidy.words(w("for twenty twenty-seven.")).joinToString(" ") { it.text })
        assertEquals("three pages of Quran", Tidy.words(w("three pages of koran")).joinToString(" ") { it.text })
        assertEquals("make dhikr, bro", Tidy.words(w("make zikr, bro")).joinToString(" ") { it.text })
        assertEquals("ask Dawud", Tidy.words(w("ask dawood"), listOf("dawood=Dawud")).joinToString(" ") { it.text })
    }

    @Test fun photosMatchEachSentenceButNotTheHookOrGoodbye() {
        val words = say(
            "Here are the three non-negotiables for 2027. Pray your five times daily salah on time without fail. Read at least three pages of Quran every day. " +
                "Make dhikr in the morning and evening. Spend one hour a day building something. Follow me for more tips and tricks.",
        )
        val plan = Clusters.plan(words, words.last().end + 0.2, TitleWriter.hookEnd(words, 60.0))
        assertEquals(listOf("mosque interior", "open quran", "prayer beads", "desk workspace"), plan.map { it.queries.first() })
        assertTrue(plan.all { it.at.size in 2..3 && it.at.zipWithNext().all { (a, b) -> b - a >= 0.3 } && it.at.last() < it.end - 0.3 })
        assertTrue(plan.take(3).all { it.sacred })
        assertFalse(plan.last().sacred)
    }

    @Test fun photosSitBetweenChinAndCaptions() {
        val face = Box(0.33, 0.2, 0.7, 0.52)
        val boxes = Clusters.boxes(3, 0.745, face)!!
        assertTrue(boxes.all { it.inside(Layout.SAFE) && it.top >= face.bottom && it.bottom <= 0.745 - 0.04 })
        assertEquals(0.5, (boxes.first().left + boxes.last().right) / 2, 0.001)
        assertNull(Clusters.boxes(3, 0.745, Box(0.1, 0.1, 0.9, 0.7)))
    }

    @Test fun framingChangesOnCutsAndNeverSitsStillForLong() {
        val style = FramingStyle(listOf(1.0, 1.17, 1.0, 1.15), 1.35, true)
        val phrases = (0..40).map { it * 0.45 }
        val shots = Framing.shots(listOf(3.3, 3.5, 6.0, 9.0), phrases, 17.6, style.shot)
        assertTrue(3.3 in shots && 6.0 in shots && 3.5 !in shots)
        assertTrue((shots + 17.6).zipWithNext().all { (a, b) -> b - a in 0.69..2.6 })
        val zooms = Framing.plan(style, listOf(3.3, 6.0, 9.0), phrases, 17.6, 3.3, 0.5 to 0.33)
        assertEquals(Zooms.PUSH, zooms.first().ease)
        assertNotNull(zooms.firstOrNull { it.scale == 1.17 && it.ease == Zooms.CUT })
        assertTrue(zooms.all { it.cy == 0.33 })
    }
}
