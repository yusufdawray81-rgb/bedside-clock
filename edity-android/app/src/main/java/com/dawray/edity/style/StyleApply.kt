package com.dawray.edity.style

import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.Captions
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Layer
import com.dawray.edity.plan.Transition
import com.dawray.edity.look.Captions as CaptionGroups
import com.dawray.edity.look.TimedWord
import kotlin.math.roundToInt

/**
 * Puts the learned style on an AI edit: captions, title, how often it cuts in
 * each part, the closing line and the colour. Pictures are placed in Extras.
 */
object StyleApply {
    fun apply(plan: EditPlan, profile: StyleProfile, eyes: Pair<Double, Double>?): EditPlan {
        val timeline = Timeline(plan)
        val duration = timeline.duration

        // Opening: the learned title look, or no title if the owner's videos don't use one.
        val hook = profile.title?.let { t ->
            plan.hook?.copy(
                look = t.look,
                end = minOf(t.seconds, duration),
                top = (t.y - 0.05).coerceIn(0.08, 0.8),
            )
        }

        // Cut pace part by part: punch-ins as learned, plus jump-zoom cuts where the clip runs long.
        val zooms = if (profile.zoomsPerMinute < 0.5) emptyList() else plan.zooms
        val cutZooms = Structure.zoomCuts(
            words = timeline.words(),
            realCuts = timeline.segmentStarts.drop(1),
            duration = duration,
            shots = Triple(profile.introShot, profile.middleShot, profile.outroShot),
            existing = zooms,
            scale = minOf(profile.zoomScale, 1.15),
            anchor = eyes ?: (0.5 to 0.4),
        )

        // Ending: the closing line the owner's videos end on.
        val ending = profile.ending?.takeIf { it.text.isNotBlank() && duration > it.seconds + 2 }?.let { e ->
            Layer(
                id = "ending",
                kind = Layer.TEXT,
                start = duration - e.seconds,
                end = duration,
                x = 0.5,
                y = e.y.coerceIn(0.1, 0.9),
                scale = e.look.size,
                text = if (e.look.uppercase) e.text.uppercase() else e.text,
                font = e.look.font,
                color = e.look.text,
                bg = when {
                    e.look.box != null -> "box"
                    e.look.outline -> "outline"
                    else -> "shadow"
                },
            )
        }

        val words = timeline.words()
        val popups = popups(words, profile.popups, duration, hook?.end ?: 0.0, ending?.start ?: duration, profile.captionY)
        val transitions = transitions(timeline.segmentStarts.drop(1), profile.transitions)

        return plan.copy(
            captions = Captions(look = profile.caption, y = profile.captionY.coerceIn(0.15, 0.88)),
            hook = hook,
            zooms = (zooms + cutZooms).sortedBy { it.t },
            layers = plan.layers + popups + listOfNotNull(ending),
            grade = profile.grade,
            transitions = transitions,
            looks = (plan.looks + profile.looks).distinct(),
        )
    }

    /**
     * Transitions on the edit's cuts, in the same share as the references
     * use them, spread evenly (every third cut for a third, and so on).
     */
    fun transitions(cuts: List<Double>, style: TransitionStyle): List<Transition> {
        if (style.share.isEmpty() || cuts.isEmpty()) return emptyList()
        val kinds = style.share.filter { it.value > 0.02 }.entries.sortedByDescending { it.value }
        val owed = DoubleArray(kinds.size)
        val out = mutableListOf<Transition>()
        for (c in cuts) {
            kinds.forEachIndexed { i, k -> owed[i] += k.value }
            val i = owed.indices.maxByOrNull { owed[it] } ?: continue
            if (owed[i] >= 1.0 - 1e-9) {
                owed[i] -= 1.0
                out += Transition(round(c), kinds[i].key, style.seconds)
            }
        }
        return out
    }

    /**
     * Key words popping up as text, as often as in the references: the
     * loudest words, spread out, kept clear of the title, the closing line
     * and each other.
     */
    fun popups(words: List<TimedWord>, style: PopupStyle, duration: Double, from: Double, to: Double, captionY: Double): List<Layer> {
        val look = style.look ?: return emptyList()
        val want = (style.perMinute * duration / 60.0).roundToInt()
        if (want <= 0) return emptyList()
        val gap = (60.0 / style.perMinute * 0.5).coerceAtLeast(style.seconds + 0.5)
        val picked = mutableListOf<TimedWord>()
        val candidates = words.filter { w ->
            w.start >= from + 0.3 && w.start + style.seconds <= to &&
                CaptionGroups.cleanWord(w.text).count { it.isLetterOrDigit() } >= 3 && w.text.lowercase().trim(',', '.', '!', '?') !in SMALL
        }
        // Emphasised words first, then the longest words.
        for (w in candidates.sortedWith(compareByDescending<TimedWord> { it.emphasis }.thenByDescending { it.text.length })) {
            if (picked.size >= want) break
            if (picked.none { kotlin.math.abs(it.start - w.start) < gap }) picked += w
        }
        // Not where the captions are.
        val y = if (kotlin.math.abs(style.y - captionY) < 0.1) (if (captionY > 0.5) captionY - 0.2 else captionY + 0.2) else style.y
        return picked.sortedBy { it.start }.mapIndexed { i, w ->
            val text = CaptionGroups.cleanWord(w.text).trimEnd('?', '!')
            Layer(
                id = "popup-${i + 1}",
                kind = Layer.TEXT,
                start = round(w.start),
                end = round(minOf(w.start + style.seconds, duration)),
                x = 0.5,
                y = y.coerceIn(0.1, 0.9),
                scale = look.size * 1.25,
                text = if (look.uppercase) text.uppercase() else text,
                font = look.font,
                color = if (look.highlight == "color") look.active else look.text,
                bg = when {
                    look.box != null -> "box"
                    look.outline -> "outline"
                    else -> "shadow"
                },
            )
        }
    }

    private val SMALL = setOf("the", "and", "but", "you", "that", "this", "with", "for", "are", "was", "have", "just", "like", "what", "they", "them", "then", "there", "your", "it's", "i'm", "don't")

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
