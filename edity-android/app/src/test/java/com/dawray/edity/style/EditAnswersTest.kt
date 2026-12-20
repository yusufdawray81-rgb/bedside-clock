package com.dawray.edity.style

import com.dawray.edity.data.StylePreset
import com.dawray.edity.plan.CaptionLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditAnswersTest {
    private val style = StyleProfile(
        references = 2,
        caption = CaptionLook(size = 0.07),
        middleShot = 3.0,
        zoomsPerMinute = 6.0,
        transitions = TransitionStyle(mapOf("whip_left" to 0.2)),
        sfx = SfxStyle(true, mapOf("cut" to 0.5)),
        pictures = PictureStyle(perMinute = 2.0),
    )

    @Test fun likeMyStyleChangesNothing() {
        assertEquals(style, EditAnswers().apply(style))
        assertEquals(0.4, EditAnswers().silence(0.4), 1e-9)
    }

    @Test fun moreEnergyCutsFasterWithMoreZoomsAndSounds() {
        val p = EditAnswers(energy = 1).apply(style)
        assertTrue(p.middleShot < 3.0)
        assertTrue(p.zoomsPerMinute > 6.0)
        assertTrue(p.sfx.rate["cut"]!! > 0.5)
        assertTrue(p.transitions.share["whip_left"]!! > 0.2)
        val calm = EditAnswers(energy = -1).apply(style)
        assertTrue(calm.middleShot > 3.0 && calm.zoomsPerMinute < 6.0)
    }

    @Test fun otherAnswers() {
        assertTrue(EditAnswers(length = 1).silence(0.4) < 0.4)
        assertEquals(0.081, EditAnswers(captions = 1).apply(style).caption!!.size, 1e-3)
        assertEquals(4.0 * 0.8, EditAnswers(extras = 1).apply(style).pictures.perMinute, 1e-9)
        assertNull(EditAnswers(title = -1).apply(style).title)
        assertTrue(EditAnswers(energy = 1).apply(StylePreset("x", "x", "x", zoomEvery = 4.0)).zoomEvery < 4.0)
    }

    @Test fun everyQuestionMapsToAField() {
        EditAnswers.questions.forEach { q ->
            assertEquals(3, q.answers.size)
            assertEquals(1, EditAnswers().with(q.field, 1).get(q.field))
        }
    }
}
