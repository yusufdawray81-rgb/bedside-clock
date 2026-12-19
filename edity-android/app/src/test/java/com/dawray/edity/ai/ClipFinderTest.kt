package com.dawray.edity.ai

import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipFinderTest {
    /** Lays sentences out one after another at [wps] words per second. */
    private fun speak(sentences: List<String>, start: Double = 0.0, wps: Double = 2.5, gap: Double = 0.3): List<Word> {
        var t = start
        val out = mutableListOf<Word>()
        for (s in sentences) {
            for (w in s.split(" ")) {
                out += Word("c1", t, 1.0 / wps * 0.8, w)
                t += 1.0 / wps
            }
            t += gap
        }
        return out
    }

    @Test fun picksTheClipWithTheHook() {
        val filler = List(12) { "and then we kind of went over there and talked about it for a while." }
        val hook = listOf("Here's the biggest mistake most people make with money?") +
            List(8) { "You spend before you save, so you never get ahead at all." } + listOf("Save first, spend what's left!")
        val words = speak(filler) + speak(hook, start = 200.0, wps = 3.0)
        val clips = ClipFinder.find(listOf(Source("c1", "u", 400.0)), words, count = 1)
        assertEquals(1, clips.size)
        val c = clips.first()
        assertTrue(c.opening, c.opening.startsWith("Here's"))
        assertTrue(c.length in 20.0..60.0)
    }

    @Test fun clipsDoNotOverlap() {
        val words = speak(List(60) { "You can do this in 3 simple steps, starting today!" })
        val clips = ClipFinder.find(listOf(Source("c1", "u", 400.0)), words, count = 3)
        assertEquals(3, clips.size)
        for (a in clips) for (b in clips) if (a !== b) assertTrue(a.to <= b.from || b.to <= a.from)
    }

    @Test fun startingMidThoughtScoresLower() {
        val body = List(10) { "You need to save money every single month." }
        val good = ClipFinder.score("c1", speak(listOf("Why do most people stay broke?") + body).let { listOf(it) })
        val bad = ClipFinder.score("c1", speak(listOf("And that is why people stay broke.") + body).let { listOf(it) })
        assertTrue(good.score > bad.score)
    }

    @Test fun tooShortVideosGiveNoClips() {
        assertTrue(ClipFinder.find(listOf(Source("c1", "u", 5.0)), speak(listOf("Hi there.")), 3).isEmpty())
    }
}
