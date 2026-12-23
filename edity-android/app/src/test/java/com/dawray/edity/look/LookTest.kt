package com.dawray.edity.look

import com.dawray.edity.plan.CleanCut
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private fun plan(segments: List<Segment>, words: List<Word>) =
        EditPlan(styleId = "x", sources = listOf(Source("a", "u", 20.0), Source("b", "u", 20.0)), segments = segments, words = words)

    @Test fun timelineMapsSourceTimeAcrossCuts() {
        val p = plan(listOf(Segment("a", 1.0, 3.0), Segment("a", 5.0, 6.0), Segment("b", 0.5, 2.5)), emptyList())
        val tl = Timeline(p)
        assertEquals(listOf(0.0, 2.0, 3.0), tl.segmentStarts)
        assertEquals(0.5, tl.toOutput("a", 1.5)!!, 1e-9)
        assertEquals(2.5, tl.toOutput("a", 5.5)!!, 1e-9)
        assertEquals(3.5, tl.toOutput("b", 1.0)!!, 1e-9)
        assertNull(tl.toOutput("a", 4.0)) // cut
    }

    @Test fun cutWordsNeverGetCaptions() {
        val words = listOf(Word("a", 1.0, 0.3, "Hello"), Word("a", 1.4, 0.2, "um", cut = "filler"), Word("a", 1.7, 0.3, "world."))
        val p = plan(listOf(Segment("a", 0.9, 1.4), Segment("a", 1.6, 2.1)), words)
        val groups = Captions.groups(Timeline(p).words())
        assertEquals(listOf("Hello world"), groups.map { it.text })
    }

    @Test fun captionGroupsAreShortAndBreakAtSentences() {
        val texts = "So today I am going to show you. Why this works".split(" ")
        val words = texts.mapIndexed { i, t -> TimedWord(t, i * 0.4, i * 0.4 + 0.3, false, i) }
        val groups = Captions.groups(words)
        groups.forEach {
            assertTrue(it.words.size <= Captions.MAX_WORDS)
            assertTrue(it.text.length <= Captions.MAX_CHARS)
        }
        assertTrue(groups.any { it.text.endsWith("you") })
        // Groups never overlap in time, so only one caption shows at once.
        groups.zipWithNext().forEach { (a, b) -> assertTrue(a.end <= b.start + 1e-9) }
        val g = Captions.at(groups, 0.45)!!
        assertEquals("today", g.words[g.activeIndex(0.45)].text)
    }

    @Test fun captionsAndHookStayInSafeZoneAndOffTheFace() {
        val faces = listOf(
            emptyList(),
            listOf(Box(0.3, 0.25, 0.7, 0.5)), // typical talking head
            listOf(Box(0.25, 0.45, 0.75, 0.75)), // face low in frame
            listOf(Box(0.3, 0.1, 0.7, 0.35)), // face near the top
        )
        for (f in faces) {
            val p = Layout.place(f)
            val caption = Layout.captionBox(p.captionY)
            val hook = Layout.hookBox(p.hookTop)
            assertTrue("caption out of safe zone for $f", caption.inside(Layout.SAFE))
            assertTrue("hook out of safe zone for $f", hook.inside(Layout.SAFE))
            f.forEach { face ->
                assertFalse("caption on face $face", caption.overlaps(face))
                assertFalse("hook on face $face", hook.overlaps(face))
            }
            assertFalse(caption.overlaps(hook))
        }
    }

    @Test fun landscapeFaceMapsIntoPortraitCrop() {
        // 1920x1080 source cropped to 1080x1920: only the middle 31.6% of the width survives.
        val face = Layout.toOutput(Box(0.45, 0.3, 0.55, 0.5), 1920, 1080, 1080, 1920)
        assertEquals(0.5, face.centerX, 1e-6)
        assertEquals(0.3, face.top, 1e-6)
        assertTrue(face.width > 0.3)
    }

    @Test fun zoomsUseEmphasisWordsWithSpacingAndPrdScale() {
        val words = (0 until 30).map { i -> TimedWord("w$i", i * 0.5, i * 0.5 + 0.4, emphasis = i % 3 == 0, index = i) }
        val zooms = Zooms.plan(words, scale = 1.5, minGap = 3.0, videoEnd = 15.0, skipBefore = 3.0, anchor = { 0.5 to 0.35 })
        assertTrue(zooms.isNotEmpty())
        zooms.forEach { assertEquals(1.3, it.scale, 1e-9); assertTrue(it.t >= 3.0); assertEquals(0.35, it.cy, 1e-9) }
        zooms.zipWithNext().forEach { (a, b) -> assertTrue(b.t - (a.t + a.d) >= 3.0 - 1e-9) }
        // Eased: starts at 1.0, reaches full scale, and is back to 1.0 after.
        val z = zooms.first()
        assertEquals(1.0, Zooms.at(zooms, z.t).first, 1e-9)
        assertEquals(1.3, Zooms.at(zooms, z.t + 0.6).first, 1e-9)
        assertEquals(1.0, Zooms.at(zooms, z.t + z.d + 0.01).first, 1e-9)
        assertTrue(Zooms.at(zooms, z.t + 0.1).first in 1.0..1.3)
    }

    @Test fun emphasisPicksLoudWordsNumbersAndExclamations() {
        val texts = listOf("I", "made", "this", "MONEY", "in", "just", "30", "days", "wow!", "okay")
        val db = listOf(-20.0, -20.0, -20.0, -12.0, -20.0, -20.0, -20.0, -20.0, -20.0, -20.0)
        val picked = Emphasis.pick(texts, db)
        assertEquals(listOf("MONEY", "30", "wow!"), texts.filterIndexed { i, _ -> picked[i] })
    }

    @Test fun hookFallbackIsThreeToEightWords() {
        fun w(text: String) = text.split(" ").mapIndexed { i, t -> TimedWord(t, i * 0.4, i * 0.4 + 0.3, false, i) }
        assertNull(HookText.tidy("Way too long a title for a tiny little video hook"))
        assertEquals("Stop scrolling and do this", HookText.tidy("\"stop scrolling and do this.\""))
    }

    @Test fun fullPlanStillRoundTripsWithPhase3Fields() {
        val base = CleanCut.plan("x", listOf(Source("a", "u", 3.0)), listOf(Word("a", 0.5, 0.3, "Hello"), Word("a", 0.9, 0.3, "there"), Word("a", 1.3, 0.3, "friends.")))
        val p = base.copy(
            hook = com.dawray.edity.plan.Hook("Hello there friends"),
            captions = com.dawray.edity.plan.Captions(y = 0.7),
            zooms = listOf(com.dawray.edity.plan.Zoom(0.5, 1.0, 1.2)),
            audio = com.dawray.edity.plan.AudioFx(measuredLufs = -22.0, gainDb = 8.0),
        )
        assertEquals(p, EditPlan.fromJson(p.toJson()))
        // Phase 2 plans (without the new fields) still load.
        assertEquals(base, EditPlan.fromJson(base.toJson()))
    }
}

class TitleClipTest {
    private fun title(said: String) = TitleWriter.write(said.split(" ").mapIndexed { i, w -> TimedWord(w, i * 0.3, i * 0.3 + 0.25, false, i) })!!.first

    @Test fun titlesAreNeverHalfAThought() {
        assertEquals("the habits that changed my whole year", title("Here are the three habits that changed my whole year."))
        assertEquals("i quit my phone for 7 days", title("I quit my phone for 7 days."))
        assertEquals("i quit my phone", title("I quit my phone for seven days and then everything about my life changed."))
    }
}

class LookBuilderTest {
    @Test fun buildsAFullLookOffline() {
        val rate = LookBuilder.SAMPLE_RATE
        val texts = "I quit my phone for 7 days. Here is what HAPPENED to my focus and my sleep after that week.".split(" ")
        val words = texts.mapIndexed { i, t -> Word("a", 0.5 + i * 0.4, 0.3, t) }
        // Quiet speech, with "HAPPENED" said louder.
        val audio = FloatArray(rate * 12) { i ->
            val t = i.toDouble() / rate
            val loud = words.first { it.text == "HAPPENED" }.let { t >= it.t && t < it.end }
            (if (loud) 0.3 else 0.05).toFloat() * kotlin.math.sin(2 * Math.PI * 220 * t).toFloat()
        }
        val base = CleanCut.plan("dan-martell", listOf(Source("a", "u", 12.0)), words)
        val face = FaceInfo(Box(0.3, 0.25, 0.7, 0.5), eyeX = 0.5, eyeY = 0.33, frameW = 1080, frameH = 1920)
        val plan = LookBuilder.apply(base, com.dawray.edity.data.presetById("dan-martell"), mapOf("a" to audio), mapOf("a" to face), aiHook = null)

        assertEquals("I quit my phone for 7 days", plan.hook!!.text)
        assertEquals("transcript", plan.hook!!.source)
        assertTrue(plan.words.first { it.text == "HAPPENED" }.emphasis)
        assertTrue(plan.words.first { it.text == "7" }.emphasis)
        val z = plan.zooms.single() // "7" is inside the hook's 3 s, so only HAPPENED zooms
        assertEquals(0.33, z.cy, 1e-6)
        assertEquals(1.2, z.scale, 1e-9)
        val caption = Layout.captionBox(plan.captions!!.y)
        assertTrue(caption.inside(Layout.SAFE))
        assertFalse(caption.overlaps(face.box))
        assertEquals(-14.0 - plan.audio!!.measuredLufs!!, plan.audio!!.gainDb, 1e-9)
    }

    @Test fun usesModelHookWhenValid() {
        val words = "Hello there everyone welcome back to the channel".split(" ").mapIndexed { i, t -> Word("a", 0.5 + i * 0.4, 0.3, t) }
        val base = CleanCut.plan("x", listOf(Source("a", "u", 6.0)), words)
        val style = com.dawray.edity.data.presetById("x")
        assertEquals("edi", LookBuilder.apply(base, style, emptyMap(), emptyMap(), "The channel nobody talks about").hook!!.source)
        // An over-long AI title falls back to the transcript.
        assertEquals("transcript", LookBuilder.apply(base, style, emptyMap(), emptyMap(), "one two three four five six seven eight nine ten").hook!!.source)
    }
}
