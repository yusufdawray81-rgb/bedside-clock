package com.dawray.edity.plan

import org.junit.Assert.assertTrue
import org.junit.Test

class EdiTipsTest {
    @Test fun suggestsTitleAndCaptionsFirst() {
        val plan = EditPlan(sources = listOf(Source("a", "u", 90.0)), segments = listOf(Segment("a", 0.0, 90.0)))
        val tips = EdiTips.tips(plan)
        assertTrue(tips[0].contains("title"))
        assertTrue(tips.any { it.contains("Captions") })
        assertTrue(tips.any { it.contains("under a minute") })
    }

    @Test fun offersWebPhotosWhenThereAreNone() {
        val plan = EditPlan(sources = listOf(Source("a", "u", 9.0)), segments = listOf(Segment("a", 0.0, 9.0)), words = listOf(Word("a", 0.0, 0.4, "Hello")))
        assertTrue(EdiTips.tips(plan).any { it.contains("Tap Photos") })
    }

    @Test fun praisesAFinishedEdit() {
        val plan = EditPlan(
            sources = listOf(Source("a", "u", 10.0)),
            segments = listOf(Segment("a", 0.0, 4.0), Segment("a", 5.0, 9.0)),
            captions = Captions(),
            audio = AudioFx(),
            layers = listOf(Layer("t", Layer.TEXT, 0.0, 2.0, text = "Hi")),
            audioClips = listOf(AudioClip("m", "u", "song", 0.0, 0.0, 8.0, 8.0)),
        )
        assertTrue(EdiTips.tips(plan).single().startsWith("Looking good"))
    }
}
