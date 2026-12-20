package com.dawray.edity.presets

import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.SfxCue
import com.dawray.edity.plan.Transition
import kotlin.math.abs

/**
 * How the AI editor (and the "Edi picks" buttons) choose from the preset
 * library. Pure rules, so it's fast, offline and the same every time.
 *
 * [energy] is 0 for a calm edit and 1 for a hype edit.
 */
object AutoPresets {
    /** Kinds that suit an energy level, most fitting first. */
    fun transitionKinds(energy: Double): List<String> = when {
        energy >= 0.75 -> listOf("zoom_in", "whip_left", "shake", "flash", "whip_right", "glitch")
        energy >= 0.45 -> listOf("zoom_in", "flash", "whip_left", "zoom_out", "whip_right")
        else -> listOf("dip_black", "zoom_out", "blur_zoom")
    }

    /**
     * A transition on the real cuts between shots (not between every kept
     * part of one take, which would look jumpy). Calm edits get fewer.
     * Keeps any transitions already planned (for example learned ones).
     */
    fun transitions(plan: EditPlan, energy: Double, kinds: List<String> = transitionKinds(energy)): List<Transition> {
        if (plan.transitions.isNotEmpty() || kinds.isEmpty()) return plan.transitions
        val cuts = shotCuts(plan)
        val gap = when {
            energy >= 0.75 -> 2.5
            energy >= 0.45 -> 5.0
            else -> 12.0
        }
        val out = mutableListOf<Transition>()
        var last = -1e9
        for (t in cuts) {
            if (t - last < gap) continue
            val kind = kinds[out.size % kinds.size]
            out += Transition(round(t), kind, PresetLibrary.transition(kind).d)
            last = t
        }
        return out
    }

    /** Output times where a different source, or a jump of more than 2 s in the same source, starts. */
    fun shotCuts(plan: EditPlan): List<Double> {
        val cuts = mutableListOf<Double>()
        var t = 0.0
        plan.segments.forEachIndexed { i, s ->
            if (i > 0) {
                val prev = plan.segments[i - 1]
                if (prev.src != s.src || abs(s.`in` - prev.out) > 2.0) cuts += t
            }
            t += s.out - s.`in`
        }
        return cuts
    }

    /** The same transition on every cut between shots (the Transitions sheet's "All cuts"). */
    fun onEveryCut(plan: EditPlan, kind: String): List<Transition> {
        val d = PresetLibrary.transition(kind).d
        val cuts = shotCuts(plan).ifEmpty { allCuts(plan) }
        return if (kind == "cut") emptyList() else cuts.map { Transition(round(it), kind, d) }
    }

    /** Every join between kept parts. */
    fun allCuts(plan: EditPlan): List<Double> {
        var t = 0.0
        return plan.segments.dropLast(1).map { s -> t += s.out - s.`in`; t }
    }

    /** Puts a transition at [t], replacing one that's already within half a second. */
    fun addAt(plan: EditPlan, t: Double, kind: String): List<Transition> {
        val rest = plan.transitions.filter { abs(it.t - t) > 0.5 }
        if (kind == "cut") return rest
        return (rest + Transition(round(t), kind, PresetLibrary.transition(kind).d)).sortedBy { it.t }
    }

    /** The sound each transition plays, just before its cut. */
    fun transitionSounds(transitions: List<Transition>): List<SfxCue> = transitions.mapNotNull { tr ->
        PresetLibrary.transition(tr.kind).takeIf { it.id == tr.kind }?.sound?.let { SfxCue(it, round((tr.t - 0.12).coerceAtLeast(0.0))) }
    }

    /**
     * Sets the plan's transitions and keeps their sounds in step: the old
     * transitions' sounds come out, the new ones' go in (unless a sound is already there).
     */
    fun withTransitions(plan: EditPlan, next: List<Transition>): EditPlan {
        val old = transitionSounds(plan.transitions).toSet()
        val kept = plan.sfx.filter { it !in old }
        val added = transitionSounds(next).filter { cue -> kept.none { abs(it.t - cue.t) < 0.25 } }
        return plan.copy(transitions = next, sfx = (kept + added).sortedBy { it.t })
    }

    /** Film looks for an energy level: hype edits stay clean, calm ones get a soft film feel. */
    fun looks(energy: Double): List<String> = when {
        energy >= 0.75 -> emptyList()
        energy >= 0.45 -> listOf("vignette")
        else -> listOf("vignette", "grain")
    }

    /** Turns a style's pace (seconds between zooms) into energy: 2.5 s is hype, 8 s is calm. */
    fun energyFromPace(zoomEvery: Double): Double = ((8.0 - zoomEvery) / 5.5).coerceIn(0.0, 1.0)

    /** Applies transitions (and nothing else) for the AI editor. Looks stay the owner's choice unless asked. */
    fun apply(plan: EditPlan, energy: Double): EditPlan = plan.copy(transitions = transitions(plan, energy))

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
