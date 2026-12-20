package com.dawray.edity.presets

import com.dawray.edity.ai.EdiActions
import com.dawray.edity.ai.EdiCommand
import com.dawray.edity.ai.EdiCommands
import com.dawray.edity.audio.Sfx
import com.dawray.edity.look.ColorGrade
import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Grade
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Transition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PresetLibraryTest {
    private fun plan(vararg segs: Segment) = EditPlan(
        sources = listOf(Source("a", "content://a", 60.0), Source("b", "content://b", 60.0)),
        segments = segs.toList(),
    )

    @Test fun idsAreUnique() {
        listOf(PresetLibrary.sfx.map { it.id }, PresetLibrary.transitions.map { it.id }, PresetLibrary.looks.map { it.id },
            PresetLibrary.fonts.map { it.id }, PresetLibrary.captions.map { it.id }, ColorGrade.filters.map { it.id })
            .forEach { assertEquals(it.size, it.toSet().size) }
    }

    @Test fun everySoundRendersShortAndInRange() {
        for (fx in PresetLibrary.sfx) {
            val pcm = Sfx.render(fx.id, 48_000)
            assertTrue(fx.id, pcm.isNotEmpty() && pcm.size <= 48_000 * 2)
            assertTrue(fx.id, pcm.all { it in -1f..1f && !it.isNaN() })
            assertTrue("${fx.id} is silent", pcm.maxOf { abs(it) } > 0.05f)
        }
    }

    @Test fun everySoundGroupIsListed() {
        assertTrue(PresetLibrary.sfx.all { it.group in PresetLibrary.sfxGroups })
        assertTrue(PresetLibrary.transitions.all { it.sound == null || PresetLibrary.sfxById(it.sound!!) != null })
    }

    @Test fun captionPresetsNeverDefaultToYellow() {
        fun yellowish(hex: String): Boolean {
            val v = hex.removePrefix("#").toInt(16)
            val r = v shr 16 and 255; val g = v shr 8 and 255; val b = v and 255
            return r > 180 && g > 160 && b < 120
        }
        for (p in PresetLibrary.captions) {
            assertFalse(p.id, yellowish(p.look.text) || yellowish(p.look.active))
            assertNotNull(p.id, PresetLibrary.font(p.look.font))
        }
        assertEquals("#FFFFFF", PresetLibrary.captions.first().look.text)
    }

    @Test fun nearestCaptionFindsItself() {
        for (p in PresetLibrary.captions) assertEquals(p.id, PresetLibrary.nearestCaption(p.look).id)
        assertEquals("one_word", PresetLibrary.nearestCaption(CaptionLook(uppercase = true, size = 0.105, font = "anton", maxWords = 1, highlight = "none")).id)
    }

    @Test fun nearestFilterFindsItself() {
        for (f in ColorGrade.filters) assertEquals(f.id, PresetLibrary.nearestFilter(Grade(filter = f.id)).id)
    }

    @Test fun nearestTransitionAlwaysValid() {
        assertEquals("dissolve", PresetLibrary.nearestTransition("cross dissolve").id)
        assertEquals("whip_right", PresetLibrary.nearestTransition("Whip-Right").id)
        assertEquals("flash", PresetLibrary.nearestTransition("white flash").id)
        assertEquals("cut", PresetLibrary.nearestTransition("???").id)
    }

    @Test fun transitionIsIdentityAwayFromItsCut() {
        val trs = listOf(Transition(5.0, "zoom_in", 0.4), Transition(9.0, "flash", 0.3))
        assertTrue(TransitionMath.at(trs, 4.0).isIdentity)
        assertTrue(TransitionMath.at(trs, 5.3).isIdentity)
        assertTrue(TransitionMath.at(trs, 5.0).scale > 1.3)
        assertTrue(TransitionMath.at(trs, 9.0).washAlpha > 0.9)
        for (t in PresetLibrary.transitions) {
            val f = TransitionMath.at(listOf(Transition(1.0, t.id, t.d)), 1.0 - t.d / 2 + 1e-6)
            assertTrue(t.id, abs(f.scale - 1) < 0.01 && f.washAlpha < 0.01 && abs(f.rotation) < 1 && abs(f.dx) < 0.01)
        }
    }

    @Test fun whipNeverShowsTheEdge() {
        for (i in 0..100) {
            val f = TransitionMath.at(listOf(Transition(1.0, "whip_left", 0.3)), 0.85 + i * 0.003)
            assertTrue(abs(f.dx) <= (f.scale - 1) / 2 + 1e-9)
        }
    }

    @Test fun autoTransitionsGoOnShotCutsOnly() {
        // a 0-10, a 10.5-20 (same take, small jump), b 0-10 (new shot at 19.5), a 40-50 (jump at 29.5).
        val p = plan(Segment("a", 0.0, 10.0), Segment("a", 10.5, 20.0), Segment("b", 0.0, 10.0), Segment("a", 40.0, 50.0))
        assertEquals(listOf(19.5, 29.5), AutoPresets.shotCuts(p))
        val hype = AutoPresets.transitions(p, 1.0)
        assertEquals(listOf(19.5, 29.5), hype.map { it.t })
        val calm = AutoPresets.transitions(p, 0.0)
        assertEquals(1, calm.size)
        assertTrue(calm.all { it.kind in AutoPresets.transitionKinds(0.0) })
    }

    @Test fun learnedTransitionsAreKept() {
        val p = plan(Segment("a", 0.0, 10.0), Segment("b", 0.0, 10.0)).copy(transitions = listOf(Transition(10.0, "dissolve", 0.4)))
        assertEquals(p.transitions, AutoPresets.apply(p, 1.0).transitions)
    }

    @Test fun transitionSoundsFollowTheTransitions() {
        val p = plan(Segment("a", 0.0, 10.0), Segment("b", 0.0, 10.0))
        val on = AutoPresets.withTransitions(p, AutoPresets.onEveryCut(p, "zoom_in"))
        assertEquals(listOf("whoosh"), on.sfx.map { it.file })
        val swapped = AutoPresets.withTransitions(on, AutoPresets.onEveryCut(on, "shake"))
        assertEquals(listOf("punch"), swapped.sfx.map { it.file })
        val off = AutoPresets.withTransitions(swapped, emptyList())
        assertTrue(off.sfx.isEmpty() && off.transitions.isEmpty())
    }

    @Test fun ediUnderstandsPresetRequests() {
        assertEquals(EdiCommand("transitions", ""), EdiCommands.byRules("add some transitions"))
        assertEquals(EdiCommand("transitions", "glitch"), EdiCommands.byRules("glitch transitions please"))
        assertEquals("no_transitions", EdiCommands.byRules("remove the transitions")?.id)
        assertEquals(EdiCommand("look", "light_leak"), EdiCommands.byRules("add a light leak"))
        assertEquals(EdiCommand("look", "grain"), EdiCommands.byRules("make it look vintage"))
        assertEquals("no_looks", EdiCommands.byRules("no grain")?.id)
        assertEquals(EdiCommand("caption_style", "comic"), EdiCommands.byRules("comic captions"))
        assertEquals(EdiCommand("filter", "teal_orange"), EdiCommands.byRules("teal and orange filter"))
    }

    @Test fun ediActionsApplyPresets() {
        val p = plan(Segment("a", 0.0, 10.0), Segment("b", 0.0, 10.0))
        val t = EdiActions.apply(p, EdiCommand("transitions", "flash"), null)!!
        assertEquals("flash", t.transitions.single().kind)
        val l = EdiActions.apply(p, EdiCommand("look", "vhs"), null)!!
        assertEquals(listOf("vhs"), l.looks)
        val c = EdiActions.apply(p, EdiCommand("caption_style", "podcast"), null)!!
        assertEquals(PresetLibrary.caption("podcast")!!.look, c.captions!!.look)
    }

    @Test fun planWithPresetsRoundTrips() {
        val p = plan(Segment("a", 0.0, 10.0)).copy(looks = listOf("grain"), transitions = listOf(Transition(1.0, "spin")))
        assertEquals(p, EditPlan.fromJson(p.toJson()))
    }

    @Test fun filterTintStaysInRange() {
        for (f in ColorGrade.filters) {
            val c = ColorGrade.apply(Grade(filter = f.id), 0.5, 0.5, 0.5)
            assertTrue(f.id, c.all { it in 0.0..1.0 })
        }
        // Teal & orange: skin (orange) gets warmer, shadows get bluer.
        val skin = ColorGrade.apply(Grade(filter = "teal_orange"), 0.8, 0.55, 0.4)
        assertTrue(skin[0] > 0.8 && skin[2] < 0.4)
        val shadow = ColorGrade.apply(Grade(filter = "teal_orange"), 0.1, 0.1, 0.1)
        assertTrue(shadow[2] > shadow[0])
    }
}
