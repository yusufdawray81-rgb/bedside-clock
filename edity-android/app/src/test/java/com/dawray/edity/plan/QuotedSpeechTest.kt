package com.dawray.edity.plan

import com.dawray.edity.extras.Clusters
import com.dawray.edity.look.Timeline
import com.dawray.edity.look.TitleWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The big speech model sometimes puts quote marks round every line, or leaves out the full stops. */
class QuotedSpeechTest {
    private val lines = listOf(
        "Here are the three habits that changed my whole year.",
        "Spend one hour every morning reading.",
        "Spend one hour every morning reading a good book.",
        "Write down your goals before you go to sleep.",
        "And go for a long walk outside in the sun.",
    )

    private fun heard(mark: (String) -> String): List<Word> {
        var t = 1.5
        return lines.flatMap { line ->
            mark(line).split(" ").map { w -> Word("a", t, 0.25, w).also { t += 0.28 } }.also { t += 1.6 }
        }
    }

    private fun check(words: List<Word>) {
        val end = words.last().end + 1.5
        val plan = CleanCut.plan("mine", listOf(Source("a", "u", end)), Tidy.words(words), CleanCut.pace(0.12))
        val kept = plan.words.filter { it.cut == null }.joinToString(" ") { it.text }
        assertFalse(kept, kept.contains('"'))
        assertTrue(kept, kept.contains("my whole year"))
        assertEquals(kept, 1, Regex("(?i)spend one hour").findAll(kept).count())
        val said = Timeline(plan).words()
        assertEquals("the habits that changed my whole year", TitleWriter.write(said)!!.first)
        val groups = Clusters.plan(said, Timeline(plan).duration, TitleWriter.hookEnd(said, 60.0), 3)
        assertTrue("$groups", groups.size >= 2)
    }

    @Test fun plain() = check(heard { it })

    @Test fun quoted() = check(heard { "\"$it\"" })

    @Test fun noFullStops() = check(heard { it.trimEnd('.') })
}
