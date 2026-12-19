package com.dawray.edity.ai

import com.dawray.edity.style.StyleProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptsTest {
    @Test fun hookAnswerIsTidied() {
        assertEquals("Three habits that changed everything", Prompts.readHook("\n\"Three habits that changed everything.\"\n"))
        assertEquals("Stop wasting your mornings", Prompts.readHook("Title: **Stop wasting your mornings**"))
        assertNull(Prompts.readHook("Hi"))
    }

    @Test fun photoPicksAreRead() {
        val picks = Prompts.readPhotos("""Here: [{"word": "coffee", "search": "cup of coffee"}, {"word":"gym","search":"gym workout"}]""")
        assertEquals(listOf("coffee" to "cup of coffee", "gym" to "gym workout"), picks)
        assertTrue(Prompts.readPhotos("no idea").isEmpty())
    }

    @Test fun feelMustBeASentence() {
        assertEquals("Fast and punchy with bold yellow captions", Prompts.readFeel("\"Fast and punchy with bold yellow captions\""))
        assertNull(Prompts.readFeel("ok"))
    }

    @Test fun promptsIncludeStyleAndFixes() {
        val p = StyleProfile(references = 2, feel = "Fast cuts.", notes = listOf("removed 2 zooms"))
        val prompt = Prompts.hook("hello world", p)
        assertTrue(prompt.contains("Fast cuts."))
        assertTrue(prompt.contains("removed 2 zooms"))
        assertTrue(Prompts.hook("x".repeat(5000), null).length < 2400)
    }
}
