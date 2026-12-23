package com.dawray.edity.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Pauses come from the sound, not from speech-to-text's stretched word times. */
class SpeechTest {
    private val rate = 16_000

    /** Room noise with a voice-like tone in each of [voiced]. */
    private fun clip(seconds: Double, vararg voiced: Pair<Double, Double>): FloatArray {
        val r = Random(1)
        return FloatArray((seconds * rate).toInt()) { i ->
            val t = i.toDouble() / rate
            val on = voiced.any { t >= it.first && t < it.second }
            ((r.nextDouble() - 0.5) * 0.002 + if (on) 0.2 * sin(2 * PI * 180 * t) * (0.7 + 0.3 * sin(2 * PI * 5 * t)) else 0.0).toFloat()
        }
    }

    private fun w(t: Double, end: Double, text: String) = Word("c1", t, end - t, text)

    @Test fun findsVoiceAndIgnoresClicks() {
        val spans = Speech.spans(Speech.levels(clip(6.0, 0.5 to 2.0, 2.05 to 2.5, 3.0 to 3.03, 4.0 to 5.0), rate))
        assertEquals(2, spans.size)
        assertEquals(0.5, spans[0].start, 0.03)
        assertEquals(2.5, spans[0].end, 0.03)
        assertEquals(4.0, spans[1].start, 0.03)
    }

    @Test fun silentClipHasNoSpans() {
        assertTrue(Speech.spans(DoubleArray(300) { -120.0 }).all { it.length < 3.1 })
        assertTrue(Speech.spans(DoubleArray(0)).isEmpty())
    }

    /** "evening. [1.5 s of nothing] Spend": the model ran "evening" right up to "Spend". */
    @Test fun stretchedWordGoesBackToItsSound() {
        val spans = listOf(Speech.Span(0.5, 1.5), Speech.Span(3.0, 4.0))
        val out = Speech.align(listOf(w(0.5, 0.9, "and"), w(0.9, 3.0, "evening."), w(3.0, 3.4, "Spend"), w(3.4, 4.0, "one")), spans)
        assertEquals(1.5, out[1].end, 0.01)
        assertEquals(3.0, out[2].t, 0.01)
    }

    /** The silence was given to the word after it instead. */
    @Test fun wordStartedTooEarlyMovesToItsSound() {
        val spans = listOf(Speech.Span(0.5, 1.5), Speech.Span(3.0, 4.0))
        val out = Speech.align(listOf(w(0.5, 0.9, "and"), w(0.9, 1.4, "evening."), w(1.4, 3.4, "Spend"), w(3.4, 4.0, "one")), spans)
        assertEquals(1.5, out[1].end, 0.01)
        assertEquals(3.0, out[2].t, 0.01)
        assertTrue(out.zipWithNext().all { (a, b) -> a.end <= b.t + 1e-6 })
    }

    @Test fun planCutsTheRealPause() {
        val audio = clip(5.0, 0.5 to 1.5, 3.0 to 4.0)
        val words = listOf(w(0.5, 0.9, "and"), w(0.9, 3.0, "evening."), w(3.0, 3.4, "Spend"), w(3.4, 4.0, "time"))
        val src = listOf(Source("c1", "u", 5.0))
        val before = CleanCut.plan("x", src, words, CleanCut.pace(0.2))
        val after = CleanCut.plan("x", src, words, CleanCut.pace(0.2), mapOf("c1" to Speech.levels(audio, rate)))
        assertEquals(1, before.segments.size)
        assertEquals(2, after.segments.size)
        assertEquals(2.2, after.duration, 0.12)
    }

    @Test fun hearsVoiceWithNoWords() {
        val spans = listOf(Speech.Span(0.0, 1.0), Speech.Span(1.2, 4.0), Speech.Span(4.3, 6.0), Speech.Span(6.2, 7.0))
        val words = listOf(w(0.0, 0.5, "Make"), w(0.5, 1.0, "dhikr."), w(6.2, 6.5, "Spend"), w(6.5, 7.0, "one"))
        val regions = Relisten.regions(words, spans)
        assertEquals(listOf(Speech.Span(1.2, 6.0)), regions)
        val pieces = Relisten.pieces(regions[0], spans)
        assertEquals(2, pieces.size)
        val merged = Relisten.merge(words, pieces[0], listOf(w(1.2, 1.6, "Spend"), w(1.6, 2.0, "one"), w(2.0, 2.5, "to")))
        assertEquals(listOf("Make", "dhikr.", "Spend", "one", "to", "Spend", "one"), merged.map { it.text })
        assertEquals(words, Relisten.merge(words, pieces[0], listOf(w(1.2, 1.6, "Thank"), w(1.6, 2.0, "you."))))
    }

    @Test fun normalSpeechIsNotHeardTwice() {
        val spans = listOf(Speech.Span(0.0, 2.6))
        val words = "Here are the three non-negotiables for this year.".split(" ").mapIndexed { i, x -> w(i * 0.3, i * 0.3 + 0.3, x) }
        assertTrue(Relisten.regions(words, spans).isEmpty())
    }

    private fun say(text: String): List<Word> = text.split(" ").mapIndexed { i, x -> w(i * 0.3, i * 0.3 + 0.28, x) }
    private fun kept(ws: List<Word>) = ws.filter { it.cut == null }.joinToString(" ") { it.text }

    @Test fun falseStartIsCut() {
        val ws = say("and evening. Spend one hour a day to something for building something to something Spend 1 hour a day building something you love.")
        assertEquals("and evening. Spend 1 hour a day building something you love.", kept(CleanCut.markRestarts(ws)))
    }

    @Test fun linesThatOpenTheSameOnPurposeStay() {
        val text = "I want you to eat well. I want you to sleep early. I want you to train hard."
        assertEquals(text, kept(CleanCut.markRestarts(say(text))))
        val list = "Read three pages without fail every day. Pray on time without fail every day."
        assertEquals(list, kept(CleanCut.markStumbles(CleanCut.markRestarts(say(list)))))
    }

    @Test fun stumblesAreCut() {
        assertEquals("So we need to go very very far.", kept(CleanCut.markStumbles(say("So we need we need to to go very very far."))))
    }

    @Test fun tailOfAFumbledTakeGoesWithIt() {
        fun w(text: String, from: Double) = text.split(" ").mapIndexed { i, x -> Word("c1", from + i * 0.3, 0.25, x) }
        val src = listOf(Source("c1", "", 30.0))
        val words = w("Make dhikr in the evening.", 0.0) + w("Spend one hour a day to something.", 2.0) + w("Bur-building something to some-t-dry.", 4.5) +
            w("Spend one hour a day building something you care about.", 7.0)
        val kept = CleanCut.markRetakes(src, words, CleanCut.Settings()).filter { it.cut == null }.joinToString(" ") { it.text }
        assertEquals("Make dhikr in the evening. Spend one hour a day building something you care about.", kept)
        // Something new said between two goes at a line stays.
        val other = w("Spend one hour a day to something.", 2.0) + w("My brother taught me chess.", 4.5) + w("Spend one hour a day building something you care about.", 7.0)
        assertEquals(true, CleanCut.markRetakes(src, other, CleanCut.Settings()).any { it.text == "chess." && it.cut == null })
    }
}
