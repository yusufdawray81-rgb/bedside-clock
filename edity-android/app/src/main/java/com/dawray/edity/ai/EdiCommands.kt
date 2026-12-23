package com.dawray.edity.ai

import com.dawray.edity.look.ColorGrade

/** Something the owner can ask Edi to do in the editor, in their own words. */
data class EdiCommand(val id: String, val value: String = "")

/**
 * The jobs Edi can do when asked. A request is understood by simple word
 * rules first; the on-device model is only asked when the rules don't match.
 */
object EdiCommands {
    data class Kind(val id: String, val says: String, val keywords: List<List<String>>)

    val all = listOf(
        Kind("captions_on", "Adding captions", listOf(listOf("add", "caption"), listOf("caption", "on"), listOf("subtitle"))),
        Kind("captions_off", "Captions off", listOf(listOf("caption", "off"), listOf("remove", "caption"), listOf("no", "caption"), listOf("hide", "caption"))),
        Kind("captions_bigger", "Bigger captions", listOf(listOf("caption", "bigger"), listOf("caption", "larger"), listOf("bigger", "text"), listOf("caption", "big"))),
        Kind("captions_smaller", "Smaller captions", listOf(listOf("caption", "smaller"), listOf("caption", "small"), listOf("smaller", "text"))),
        Kind("captions_up", "Captions moved up", listOf(listOf("caption", "up"), listOf("caption", "higher"), listOf("caption", "top"))),
        Kind("captions_down", "Captions moved down", listOf(listOf("caption", "down"), listOf("caption", "lower"), listOf("caption", "bottom"))),
        Kind("my_style", "Your style, applied", listOf(listOf("my", "style"), listOf("my", "look"))),
        Kind("remove_pauses", "Removing pauses", listOf(listOf("pause"), listOf("silence"), listOf("dead", "air"), listOf("gap"), listOf("gaps"))),
        Kind("clean_sound", "Cleaning your sound", listOf(listOf("clean", "sound"), listOf("clean", "audio"), listOf("noise"), listOf("hiss"), listOf("echo"))),
        Kind("title", "New title", listOf(listOf("title"), listOf("hook"))),
        Kind("filter", "New filter", listOf(listOf("filter"))),
        Kind("brighter", "Brighter", listOf(listOf("brighter"), listOf("too", "dark"), listOf("lighter"))),
        Kind("darker", "Darker", listOf(listOf("darker"), listOf("too", "bright"))),
        Kind("louder", "Louder", listOf(listOf("louder"), listOf("volume", "up"), listOf("can't", "hear"), listOf("too", "quiet"))),
        Kind("quieter", "Quieter", listOf(listOf("quieter"), listOf("volume", "down"), listOf("too", "loud"))),
        Kind("fewer_zooms", "Fewer zooms", listOf(listOf("less", "zoom"), listOf("fewer", "zoom"), listOf("too", "many", "zoom"))),
        Kind("script", "Here's your script", listOf(listOf("script"), listOf("transcript"), listOf("cut", "word"), listOf("delete", "word"), listOf("remove", "word"))),
        Kind("remove_ums", "Cutting the ums", listOf(listOf("ums"), listOf("umm"), listOf("filler"), listOf("remove", "um"), listOf("cut", "um"), listOf("uhs"))),
        Kind("no_zooms", "No zooms", listOf(listOf("no", "zoom"), listOf("remove", "zoom"))),
        Kind("photos", "Finding photos", listOf(listOf("photo"), listOf("photos"), listOf("picture"), listOf("image"), listOf("stock"), listOf("b", "roll"), listOf("broll"))),
        Kind("no_photos", "Photos off", listOf(listOf("no", "photo"), listOf("remove", "photo"), listOf("delete", "photo"), listOf("no", "picture"), listOf("remove", "picture"), listOf("remove", "image"))),
        Kind("faster", "Faster", listOf(listOf("faster"), listOf("speed", "up"), listOf("too", "slow"), listOf("quicker"))),
        Kind("slower", "Slower", listOf(listOf("slower"), listOf("slow", "down"), listOf("too", "fast"))),
        // The free preset library: transitions, film looks and caption styles.
        Kind("transitions", "Transitions added", listOf(listOf("transition"), listOf("transitions"))),
        Kind("no_transitions", "Transitions off", listOf(listOf("no", "transition"), listOf("remove", "transition"), listOf("transitions", "off"))),
        Kind("look", "Film look on", listOf(listOf("grain"), listOf("light", "leak"), listOf("vhs"), listOf("vignette"), listOf("film", "look"), listOf("vintage"), listOf("cinema", "bars"), listOf("letterbox"), listOf("dust"))),
        Kind("no_looks", "Looks off", listOf(listOf("no", "grain"), listOf("remove", "look"), listOf("no", "look"), listOf("looks", "off"), listOf("remove", "grain"))),
        Kind("caption_style", "New caption style", listOf(listOf("caption", "style")) + com.dawray.edity.presets.PresetLibrary.captions.map { listOf("caption", it.name.split(" ").first().lowercase()) }),
    )

    fun kind(id: String): Kind? = all.firstOrNull { it.id == id }

    private fun words(name: String) = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() && it != "and" }

    /** Understands common requests without the model. Null if unsure. */
    fun byRules(request: String): EdiCommand? {
        val text = request.lowercase().replace(Regex("[^a-z0-9' ]"), " ")
        val tokens = text.split(" ").filter { it.isNotBlank() }
        fun has(word: String) = tokens.any { it == word || (word.length >= 4 && it.startsWith(word)) }
        // Longer matches win ("captions off" before "captions").
        val match = all.flatMap { k -> k.keywords.map { k to it } }
            .filter { (_, words) -> words.all(::has) }
            .maxByOrNull { (_, words) -> words.size }
            ?.first ?: return null
        return when (match.id) {
            "filter" -> ColorGrade.filters.firstOrNull { f -> tokens.any { it == f.id } || words(f.name).all(::has) || words(f.id).all(::has) }
                ?.let { EdiCommand("filter", it.id) }
            "transitions" -> EdiCommand(
                "transitions",
                com.dawray.edity.presets.PresetLibrary.transitions.firstOrNull { t -> t.id != "cut" && words(t.name).all(::has) }?.id.orEmpty(),
            )
            "look" -> EdiCommand(
                "look",
                com.dawray.edity.presets.PresetLibrary.looks.firstOrNull { l -> words(l.name).all(::has) || words(l.id).all(::has) }?.id
                    ?: if (has("leak")) "light_leak" else if (has("bars") || has("letterbox")) "letterbox" else "grain",
            )
            "caption_style" -> com.dawray.edity.presets.PresetLibrary.captions
                .firstOrNull { p -> words(p.name).all(::has) }
                ?.let { EdiCommand("caption_style", it.id) }
            "title" -> {
                val quoted = Regex("[\"\u201C](.+?)[\"\u201D]").find(request)?.groupValues?.get(1)
                    ?: Regex("(?i)(?:title|hook)\\s*(?:to|:|saying|that says)\\s*(.+)").find(request)?.groupValues?.get(1)
                EdiCommand("title", quoted?.trim().orEmpty())
            }
            else -> EdiCommand(match.id)
        }
    }

    /** A plain way to ask for each job, shown when Edi isn't sure what you meant. */
    fun phrase(kind: Kind): String = when (kind.id) {
        "filter" -> "warm filter"
        "title" -> "new title"
        "transitions" -> "add transitions"
        "look" -> "add film grain"
        "caption_style" -> "comic captions"
        else -> kind.keywords.first().joinToString(" ")
    }

    /**
     * When a request isn't clear, Edi asks instead of guessing: the jobs that
     * share the most words with it (up to 3). Common jobs if nothing matches.
     */
    fun suggest(request: String): List<Kind> {
        val tokens = request.lowercase().replace(Regex("[^a-z0-9' ]"), " ").split(" ").filter { it.length >= 3 }
        fun hit(word: String) = tokens.any { it == word || it.startsWith(word) || word.startsWith(it) }
        val scored = all.map { k -> k to k.keywords.flatten().distinct().count(::hit) }.filter { it.second > 0 }
        val picked = scored.sortedByDescending { it.second }.map { it.first }.take(3)
        return picked.ifEmpty { listOf("remove_ums", "captions_bigger", "remove_pauses").mapNotNull(::kind) }
    }

    /** Reads the model's JSON answer. Null if it isn't a command Edi knows. */
    fun fromModel(answer: String): EdiCommand? {
        val id = Regex("\"command\"\\s*:\\s*\"([a-z_]+)\"").find(answer)?.groupValues?.get(1) ?: return null
        if (kind(id) == null) return null
        val value = Regex("\"value\"\\s*:\\s*\"([^\"]{0,80})\"").find(answer)?.groupValues?.get(1).orEmpty()
        if (id == "filter" && ColorGrade.filters.none { it.id == value }) return null
        if (id == "look" && com.dawray.edity.presets.PresetLibrary.lookById(value) == null) return null
        if (id == "caption_style" && com.dawray.edity.presets.PresetLibrary.caption(value) == null) return null
        if (id == "transitions" && value.isNotEmpty() && com.dawray.edity.presets.PresetLibrary.transitions.none { it.id == value }) return EdiCommand(id)
        return EdiCommand(id, value)
    }
}

/** Commands that only change the plan (no audio work), applied instantly. */
object EdiActions {
    private fun speed(plan: com.dawray.edity.plan.EditPlan, by: Double) = plan.segments.indices.fold(plan) { p, i ->
        com.dawray.edity.edit.TimelineOps.speed(p, i, Math.round(p.segments[i].speed * by * 20) / 20.0)
    }

    /** The new plan, or null if this command needs a slower job (or can't apply). */
    fun apply(plan: com.dawray.edity.plan.EditPlan, cmd: EdiCommand, profile: com.dawray.edity.style.StyleProfile?): com.dawray.edity.plan.EditPlan? {
        val caps = plan.captions
        fun look() = caps?.look ?: com.dawray.edity.look.CaptionStyles.toLook(com.dawray.edity.look.CaptionStyles.byId(caps?.preset))
        fun grade(f: (com.dawray.edity.plan.Grade) -> com.dawray.edity.plan.Grade) = plan.copy(grade = f(plan.grade))
        return when (cmd.id) {
            "captions_off" -> if (caps == null) null else plan.copy(captions = null)
            "captions_bigger" -> caps?.let { plan.copy(captions = it.copy(look = look().let { l -> l.copy(size = (l.size * 1.15).coerceAtMost(0.11)) })) }
            "captions_smaller" -> caps?.let { plan.copy(captions = it.copy(look = look().let { l -> l.copy(size = (l.size / 1.15).coerceAtLeast(0.035)) })) }
            "captions_up" -> caps?.let { plan.copy(captions = it.copy(y = (it.y - 0.08).coerceAtLeast(0.15))) }
            "captions_down" -> caps?.let { plan.copy(captions = it.copy(y = (it.y + 0.08).coerceAtMost(0.88))) }
            "my_style" -> profile?.takeIf { it.learned }?.let { p ->
                plan.copy(
                    captions = caps?.copy(look = p.caption ?: caps.look, y = p.captionY),
                    grade = p.grade,
                )
            }
            "title" -> com.dawray.edity.look.HookText.tidy(cmd.value)?.let { text ->
                plan.copy(hook = (plan.hook ?: com.dawray.edity.plan.Hook(text, end = minOf(3.0, plan.duration))).copy(text = text, source = "edi"))
            }
            "filter" -> grade { it.copy(filter = cmd.value, intensity = 1.0) }
            "brighter" -> grade { it.copy(brightness = (it.brightness + 0.12).coerceAtMost(1.0)) }
            "darker" -> grade { it.copy(brightness = (it.brightness - 0.12).coerceAtLeast(-1.0)) }
            "louder" -> plan.copy(videoVolume = (plan.videoVolume + 0.25).coerceAtMost(2.0))
            "quieter" -> plan.copy(videoVolume = (plan.videoVolume - 0.25).coerceAtLeast(0.0))
            "fewer_zooms" -> if (plan.zooms.isEmpty()) null else plan.copy(zooms = plan.zooms.filterIndexed { i, _ -> i % 2 == 0 })
            "no_photos" -> if (plan.overlays.isEmpty()) null else with(com.dawray.edity.edit.PhotoOps) {
                groups(plan).map { plan.overlays[it.first] }.fold(plan) { p, o -> removeGroup(p, p.overlays.indexOf(o)) }
            }
            // A nudge, on top of whatever speed each clip already has.
            "faster" -> speed(plan, 1.1)
            "slower" -> speed(plan, 1 / 1.1)
            "no_zooms" -> if (plan.zooms.isEmpty()) null else plan.copy(zooms = emptyList())
            "transitions" -> {
                val auto = com.dawray.edity.presets.AutoPresets
                val next = if (cmd.value.isBlank()) {
                    auto.transitions(plan.copy(transitions = emptyList()), auto.energyFromPace(com.dawray.edity.data.presetById(plan.styleId).zoomEvery))
                } else {
                    auto.onEveryCut(plan, cmd.value)
                }
                if (next.isEmpty()) null else auto.withTransitions(plan, next)
            }
            "no_transitions" -> if (plan.transitions.isEmpty()) null else com.dawray.edity.presets.AutoPresets.withTransitions(plan, emptyList())
            "look" -> if (cmd.value in plan.looks) null else plan.copy(looks = plan.looks + cmd.value)
            "no_looks" -> if (plan.looks.isEmpty()) null else plan.copy(looks = emptyList())
            "caption_style" -> com.dawray.edity.presets.PresetLibrary.caption(cmd.value)?.let { p ->
                plan.copy(captions = (caps ?: com.dawray.edity.plan.Captions()).copy(preset = p.id, look = p.look))
            }
            else -> null
        }
    }
}
