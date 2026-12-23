package com.dawray.edity.plan

/** Edi's tips for the timeline: plain rules about what usually makes a short better. */
object EdiTips {
    fun tips(plan: EditPlan): List<String> = buildList {
        val d = plan.duration
        val titleEarly = plan.hook != null || plan.layers.any { it.kind == Layer.TEXT && it.start < 2.0 }
        if (!titleEarly) add("Put a short title in the first 2 seconds. It's what stops the scroll.")
        if (plan.captions == null) add("Most people watch with the sound off. Captions keep them watching.")
        if (d > 60) add("This runs ${d.toInt()} s. Shorts do best under a minute, so look for a part to cut.")
        if (plan.audio == null) add("Tap \u201CClean up my sound\u201D and I'll even out your voice and lower the hiss.")
        if (plan.segments.size == 1 && d > 15) add("One long shot can drag. Split it where you change topic and cut the slow bits.")
        if (plan.words.isNotEmpty() && plan.overlays.isEmpty()) add("No photos in this one yet. Tap Photos and I'll find real ones on the web that match what you say.")
        if (isEmpty()) add("Looking good. Hit Next when you're happy.")
    }
}
