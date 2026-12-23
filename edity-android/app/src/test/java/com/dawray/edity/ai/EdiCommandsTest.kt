package com.dawray.edity.ai

import com.dawray.edity.plan.Captions
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Overlay
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EdiCommandsTest {
    @Test fun rulesUnderstandCommonRequests() {
        assertEquals("captions_bigger", EdiCommands.byRules("Make the captions bigger please")?.id)
        assertEquals("captions_off", EdiCommands.byRules("turn captions off")?.id)
        assertEquals("captions_on", EdiCommands.byRules("add captions")?.id)
        assertEquals("remove_pauses", EdiCommands.byRules("cut the pauses")?.id)
        assertEquals(EdiCommand("filter", "warm"), EdiCommands.byRules("use the warm filter"))
        assertEquals(EdiCommand("title", "Best coffee in town"), EdiCommands.byRules("change the title to Best coffee in town"))
        assertEquals("louder", EdiCommands.byRules("make it louder")?.id)
        assertEquals("photos", EdiCommands.byRules("find some photos for this")?.id)
        assertEquals("no_photos", EdiCommands.byRules("remove the photos")?.id)
        assertEquals("faster", EdiCommands.byRules("speed it up a bit")?.id)
        assertEquals("slower", EdiCommands.byRules("it's too fast")?.id)
        assertNull(EdiCommands.byRules("what's the weather"))
    }

    @Test fun modelAnswersAreChecked() {
        assertEquals(EdiCommand("captions_up"), EdiCommands.fromModel("""Sure! {"command": "captions_up"}"""))
        assertEquals(EdiCommand("filter", "film"), EdiCommands.fromModel("""{"command":"filter","value":"film"}"""))
        assertNull(EdiCommands.fromModel("""{"command":"filter","value":"sepia"}"""))
        assertNull(EdiCommands.fromModel("""{"command":"delete_everything"}"""))
        assertNull(EdiCommands.fromModel("I can't help"))
    }

    private val plan = EditPlan(sources = listOf(Source("c1", "a", 10.0)), segments = listOf(Segment("c1", 0.0, 10.0)), captions = Captions())

    @Test fun actionsChangeThePlan() {
        val bigger = EdiActions.apply(plan, EdiCommand("captions_bigger"), null)!!
        assertTrue(bigger.captions!!.look!!.size > 0.075)
        assertEquals(0.58, EdiActions.apply(plan, EdiCommand("captions_up"), null)!!.captions!!.y, 1e-9)
        assertNull(EdiActions.apply(plan, EdiCommand("no_zooms"), null))
        assertEquals("Hello there my friends", EdiActions.apply(plan, EdiCommand("title", "hello there my friends"), null)!!.hook!!.text)
        assertNull(EdiActions.apply(plan, EdiCommand("my_style"), null))
        assertEquals(1.1, EdiActions.apply(plan, EdiCommand("faster"), null)!!.segments[0].speed, 1e-9)
        assertEquals(0.9, EdiActions.apply(plan, EdiCommand("slower"), null)!!.segments[0].speed, 1e-9)
        val photo = Overlay(url = "u", file = "f", t = 1.0, d = 2.0, box = listOf(0.1, 0.5, 0.2, 0.2), look = "cluster")
        assertEquals(emptyList<Overlay>(), EdiActions.apply(plan.copy(overlays = listOf(photo, photo.copy(t = 5.0))), EdiCommand("no_photos"), null)!!.overlays)
    }
}
