package com.dawray.edity.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanCutTest {
    /** Builds words from a script: each word 0.3 s long with a 0.1 s gap, "<pause N>" adds N seconds. */
    private fun script(src: String, text: String, start: Double = 0.5): List<Word> {
        var t = start
        val out = mutableListOf<Word>()
        for (token in text.split(" ").filter { it.isNotBlank() }) {
            if (token.startsWith("<pause")) {
                t += token.removePrefix("<pause").removeSuffix(">").toDouble()
                continue
            }
            out += Word(src, t, 0.3, token)
            t += 0.4
        }
        return out
    }

    private fun inside(plan: EditPlan, w: Word) =
        plan.segments.any { it.src == w.src && w.t >= it.`in` - 1e-6 && w.end <= it.out + 1e-6 }

    private fun overlapsKept(plan: EditPlan, w: Word) =
        plan.segments.any { it.src == w.src && w.t < it.out - 1e-6 && w.end > it.`in` + 1e-6 }

    @Test fun prdAcceptance_pausesUmsAndRetakeAllRemoved() {
        // 60 s raw clip: 3 long pauses, 2 "um"s and 1 retake (the first "My morning routine..." take).
        val words = script(
            "c1",
            """
            Hey guys, today I want to talk about my morning routine.
            <pause2.0>
            My morning routine starts at five.
            <pause1.5>
            My morning routine starts at six every single day.
            Um the first thing I do is drink water.
            <pause3.0>
            Then I uh go outside for a walk and get some sunlight.
            That is honestly the whole secret to feeling great.
            """.trimIndent().replace("\n", " "),
        )
        val source = Source("c1", "content://c1", 60.0)
        val plan = CleanCut.plan("dan-martell", listOf(source), words)

        // Both fillers are cut and left out of the video.
        val fillers = plan.words.filter { it.cut == "filler" }
        assertEquals(listOf("Um", "uh"), fillers.map { it.text })
        fillers.forEach { assertFalse("filler ${it.text} still plays", overlapsKept(plan, it)) }

        // The earlier take is cut; the later take is kept.
        val retake = plan.words.filter { it.cut == "retake" }
        assertEquals("My morning routine starts at five.", retake.joinToString(" ") { it.text })
        retake.forEach { assertFalse(overlapsKept(plan, it)) }
        val keptTake = plan.words.first { it.text == "six" }
        assertTrue(inside(plan, keptTake))

        // Every kept word plays, and no kept part holds a pause longer than 0.4 s.
        plan.words.filter { it.cut == null }.forEach { assertTrue("${it.text} missing", inside(plan, it)) }
        for (seg in plan.segments) {
            val inSeg = plan.words.filter { it.cut == null && it.t >= seg.`in` && it.end <= seg.out }
            inSeg.zipWithNext().forEach { (a, b) -> assertTrue(b.t - a.end <= 0.4 + 1e-9) }
        }

        // Leading and trailing silence is gone too: much shorter than the 60 s raw clip.
        assertTrue(plan.duration < 25.0)
    }

    @Test fun likeIsOnlyAFillerWhenSetOffByCommas() {
        val words = listOf(
            Word("c", 0.0, 0.3, "I"), Word("c", 0.4, 0.3, "like"), Word("c", 0.8, 0.3, "this."),
            Word("c", 1.2, 0.3, "It's"), Word("c", 1.6, 0.3, "like,"), Word("c", 2.0, 0.3, "huge."),
            Word("c", 2.4, 0.3, "So,"), Word("c", 2.8, 0.3, "like"), Word("c", 3.2, 0.3, "yeah."),
        )
        val marked = CleanCut.markFillers(words)
        assertEquals(listOf(null, null, null, null, "filler", null, null, "filler", null), marked.map { it.cut })
    }

    @Test fun shortRepeatsAreNotRetakes() {
        assertFalse(CleanCut.isRepeat(listOf("yeah"), listOf("yeah")))
        assertFalse(CleanCut.isRepeat(listOf("so", "good"), listOf("so", "good")))
        assertTrue(CleanCut.isRepeat(listOf("so", "the", "main"), listOf("so", "the", "main", "thing", "is", "focus")))
        assertFalse(CleanCut.isRepeat(listOf("i", "went", "to", "the", "gym"), listOf("then", "we", "ate", "lunch", "together")))
    }

    @Test fun retakeOutsideThirtySecondsIsKept() {
        val first = script("c1", "This is the most important point.", start = 1.0)
        val second = script("c1", "This is the most important point.", start = 40.0)
        val plan = CleanCut.plan("x", listOf(Source("c1", "u", 50.0)), first + second)
        assertTrue(plan.words.none { it.cut == "retake" })
    }

    @Test fun retakesWorkAcrossClips() {
        val a = script("c1", "Welcome back to the channel everyone.", start = 0.5)
        val b = script("c2", "Welcome back to the channel, everyone!", start = 0.5)
        val sources = listOf(Source("c1", "u1", 5.0), Source("c2", "u2", 5.0))
        val plan = CleanCut.plan("x", sources, a + b)
        assertTrue(plan.words.filter { it.src == "c1" }.all { it.cut == "retake" })
        assertTrue(plan.words.filter { it.src == "c2" }.all { it.cut == null })
        assertTrue(plan.segments.all { it.src == "c2" })
    }

    @Test fun clipWithNoSpeechIsKeptWhole() {
        val plan = CleanCut.plan("x", listOf(Source("c1", "u", 4.0)), emptyList())
        assertEquals(listOf(Segment("c1", 0.0, 4.0)), plan.segments)
    }

    @Test fun paddingNeverReachesIntoACutFiller() {
        val words = listOf(Word("c", 1.0, 0.3, "Hello"), Word("c", 1.32, 0.2, "um"), Word("c", 1.54, 0.3, "there."))
        val plan = CleanCut.plan("x", listOf(Source("c", "u", 3.0)), words)
        assertEquals(2, plan.segments.size)
        assertEquals(1.32, plan.segments[0].out, 1e-9)
        assertEquals(1.52, plan.segments[1].`in`, 1e-9)
    }

    @Test fun planSurvivesJsonRoundTrip() {
        val plan = CleanCut.plan("dan-martell", listOf(Source("c1", "content://x", 3.0)), script("c1", "Hello there friends."))
        assertEquals(plan, EditPlan.fromJson(plan.toJson()))
    }
}
