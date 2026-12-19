package com.dawray.edity.style

import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.Captions
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Layer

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

        return plan.copy(
            captions = Captions(look = profile.caption, y = profile.captionY.coerceIn(0.15, 0.88)),
            hook = hook,
            zooms = (zooms + cutZooms).sortedBy { it.t },
            layers = plan.layers + listOfNotNull(ending),
            grade = profile.grade,
        )
    }
}
