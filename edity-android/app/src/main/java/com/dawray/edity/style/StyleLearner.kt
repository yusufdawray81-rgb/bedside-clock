package com.dawray.edity.style

import com.dawray.edity.look.CaptionStyles
import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Grade
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns measurements of the reference videos into a style, and learns from
 * the owner's fixes. Not a retrained model: plain numbers that move towards
 * what the owner does, plus short notes the on-device model reads.
 */
object StyleLearner {
    /** How far one fix moves a number towards what the owner did. */
    const val FIX_WEIGHT = 0.35
    const val MAX_NOTES = 8

    /** A style from the references, keeping what was learned from fixes so far. */
    fun combine(stats: List<RefStats>, previous: StyleProfile = StyleProfile()): StyleProfile {
        if (stats.isEmpty()) return previous.copy(references = 0)
        val withCaptions = stats.filter { it.caption != null }
        val shots = stats.map { Structure.sectionShots(it.cuts, it.duration) }
        val shot = median(stats.mapNotNull { FrameMath.shotLength(it.cuts, it.duration) }) ?: previous.shotLength
        fun clampShot(x: Double?) = round((x ?: shot).coerceIn(0.6, 20.0))

        // Title and ending: used if at least half the videos have one.
        val titles = stats.mapNotNull { it.title }
        val endings = stats.mapNotNull { it.ending }
        val title = if (titles.isNotEmpty() && titles.size * 2 >= stats.size) TextStyle(
            look = captionLook(titles.map { it.look }),
            y = round(median(titles.map { it.y })!!),
            seconds = round(median(titles.map { it.to })!!.coerceIn(1.5, 6.0)),
            lowercase = titles.count { it.lowercase } * 2 > titles.size,
            withHook = titles.all { it.from < 0.7 && it.to < 6.0 },
        ) else null
        val ending = if (endings.isNotEmpty() && endings.size * 2 >= stats.size) {
            val words = endings.groupingBy { it.text.lowercase() }.eachCount().maxByOrNull { it.value }!!.key
            TextStyle(
                look = captionLook(endings.map { it.look }),
                y = round(median(endings.map { it.y })!!),
                seconds = round(median(stats.filter { it.ending != null }.map { it.duration - it.ending!!.from })!!.coerceIn(1.0, 6.0)),
                text = endings.first { it.text.lowercase() == words }.text,
            )
        } else null

        val profile = previous.copy(
            references = stats.size,
            caption = if (withCaptions.size * 2 >= stats.size) captionLook(withCaptions.map { it.caption!! }) else null,
            captionY = median(stats.mapNotNull { it.captionY }) ?: previous.captionY,
            shotLength = clampShot(shot),
            introShot = clampShot(median(shots.map { it.first })),
            middleShot = clampShot(median(shots.map { it.second })),
            outroShot = clampShot(median(shots.map { it.third })),
            zoomsPerMinute = round(median(stats.map { it.zoomsPerMinute }) ?: previous.zoomsPerMinute),
            zoomScale = round((median(stats.mapNotNull { it.zoomScale }) ?: previous.zoomScale).coerceIn(1.05, 1.3)),
            title = title,
            ending = ending,
            pictures = pictures(stats),
            framing = framing(stats),
            pause = median(stats.mapNotNull { it.pause }) ,
            builtIn = false,
            transitions = transitions(stats),
            popups = popups(stats),
            sfx = sfx(stats),
            looks = looks(stats),
            grade = grade(
                median(stats.map { it.saturation })!!,
                median(stats.map { it.brightness })!!,
                median(stats.map { it.warmth })!!,
            ),
        )
        val withMood = profile.copy(mood = mood(profile, median(stats.map { it.brightness })!!, median(stats.map { it.saturation })!!))
        return withMood.copy(
            feel = describe(withMood),
            captionPreset = withMood.caption?.let { com.dawray.edity.presets.PresetLibrary.nearestCaption(it).id },
        )
    }

    /**
     * Closer and wider shots, copied from the reference nearest the usual pace:
     * its own order of shot sizes, not an average of several videos. Null when
     * the references hold one size (then punch-ins are used, if they have any).
     */
    fun framing(stats: List<RefStats>): com.dawray.edity.look.FramingStyle? {
        val moving = stats.filter { s -> s.framing?.let { f -> f.size >= 3 && f.count { it >= 1.06 } * 5 >= f.size } == true }
        if (moving.isEmpty() || moving.size * 2 < stats.size) return null
        fun shot(s: RefStats) = s.duration / (s.cuts.size + 1)
        val usual = median(moving.map(::shot))!!
        val pick = moving.minByOrNull { abs(shot(it) - usual) }!!
        val scales = pick.framing!!.map { if (it < 1.04) 1.0 else round(it.coerceAtMost(1.35)) }
        return com.dawray.edity.look.FramingStyle(scales = scales, shot = round(shot(pick).coerceIn(0.8, 12.0)), pushOpening = pick.zooms.any { it < 1.5 })
    }

    /** How pictures are used across the references. */
    fun pictures(stats: List<RefStats>): PictureStyle {
        val events = stats.flatMap { it.pictures }
        if (events.isEmpty()) return PictureStyle(perMinute = 0.0)
        val cards = events.filter { !it.full }
        val inIntro = stats.sumOf { s -> s.pictures.count { it.t < Structure.introLength(s.duration) } }
        return PictureStyle(
            perMinute = round(median(stats.map { it.pictures.size / (it.duration / 60.0).coerceAtLeast(0.1) })!!.coerceIn(0.0, 40.0)),
            full = events.count { it.full } * 2 > events.size,
            box = if (cards.isEmpty()) null else (0 until 4).map { k -> round(median(cards.map { it.box[k] })!!) },
            seconds = round(median(events.map { it.d })!!.coerceIn(0.6, 6.0)),
            inIntro = inIntro >= events.size * 0.2,
            labels = events.flatMap { it.labels }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key },
            cluster = median(stats.filter { it.pictures.isNotEmpty() }.map { it.cluster.toDouble() })!!.roundToInt().coerceIn(1, 3),
        )
    }

    /** How the references go from shot to shot: the share of cuts that use each transition. */
    fun transitions(stats: List<RefStats>): TransitionStyle {
        val seen = stats.flatMap { it.transitions }
        if (seen.isEmpty()) return TransitionStyle()
        val fancy = seen.filter { it.kind != "cut" }
        return TransitionStyle(
            // Kinds as the preset library names them, so each can be drawn.
            share = fancy.groupingBy { com.dawray.edity.presets.PresetLibrary.nearestTransition(it.kind).id }.eachCount()
                .filterKeys { it != "cut" }.mapValues { round(it.value.toDouble() / seen.size) },
            seconds = round((median(fancy.map { it.d }) ?: 0.3).coerceIn(0.15, 0.8)),
        )
    }

    /** Film looks (vignette, letterbox) that most references have. */
    fun looks(stats: List<RefStats>): List<String> =
        stats.flatMap { it.looks }.groupingBy { it }.eachCount().filter { it.value * 2 > stats.size }.keys.sorted()

    /** Key words popping up mid-video: how often, how they look, where. */
    fun popups(stats: List<RefStats>): PopupStyle {
        val events = stats.flatMap { it.popups }
        if (events.isEmpty()) return PopupStyle()
        val perMinute = median(stats.map { it.popups.size / (it.duration / 60.0).coerceAtLeast(0.1) })!!
        return PopupStyle(
            perMinute = round(perMinute.coerceIn(0.0, 20.0)),
            look = captionLook(events.map { it.look }),
            y = round(median(events.map { it.y })!!),
            seconds = round(median(events.map { it.d })!!.coerceIn(0.5, 4.0)),
        )
    }

    /**
     * Sound effects: for each kind of moment, the share that gets one and the
     * sound used most. Only from references whose sound could be read.
     */
    fun sfx(stats: List<RefStats>): SfxStyle {
        val heard = stats.filter { it.heard }
        if (heard.isEmpty()) return SfxStyle()
        val counts = mutableMapOf<String, Int>()
        heard.forEach { s ->
            val fancy = s.transitions.filter { it.kind != "cut" }.map { it.t }.toSet()
            counts.merge("cut", s.cuts.count { it !in fancy }, Int::plus)
            counts.merge("transition", fancy.size, Int::plus)
            counts.merge("zoom", s.zooms.size, Int::plus)
            counts.merge("picture", s.pictures.size, Int::plus)
            counts.merge("popup", s.popups.size, Int::plus)
        }
        val events = heard.flatMap { it.sfx }
        val rate = counts.filter { it.value >= 2 }.mapValues { (on, n) -> round((events.count { it.on == on }.toDouble() / n).coerceIn(0.0, 1.0)) }
        val sound = events.groupBy { it.on }.mapValues { (_, es) -> es.groupingBy { it.sound }.eachCount().maxByOrNull { it.value }!!.key }
        return SfxStyle(learned = true, rate = rate, sound = sound)
    }

    /** The overall feel in a word or two, from pace, zooms and colour. */
    fun mood(p: StyleProfile, brightness: Double, saturation: Double): String = when {
        p.pace == "fast" && (p.zoomsPerMinute >= 8 || saturation > 0.4) -> "energetic"
        p.pace == "fast" -> "punchy"
        brightness < 0.38 -> "moody"
        p.pace == "calm" && saturation < 0.3 -> "calm and clean"
        p.pace == "calm" -> "relaxed"
        saturation > 0.45 -> "bright and lively"
        else -> "steady and clear"
    }

    /** The caption look most references share: the most common colours, median size and word count. */
    fun captionLook(looks: List<CaptionLook>): CaptionLook {
        fun <T> mode(values: List<T>): T = values.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
        return CaptionLook(
            text = mode(looks.map { it.text }),
            active = mode(looks.map { it.active }),
            outline = looks.count { it.outline } * 2 >= looks.size,
            box = mode(looks.map { it.box }),
            uppercase = looks.count { it.uppercase } * 2 > looks.size,
            size = round(median(looks.map { it.size })!!),
            font = mode(looks.map { it.font }),
            maxWords = median(looks.map { it.maxWords.toDouble() })!!.roundToInt().coerceIn(1, 8),
            weight = median(looks.map { it.weight.toDouble() })!!.roundToInt(),
            stroke = round(median(looks.map { it.stroke })!!),
            strokeColor = mode(looks.map { it.strokeColor }),
            shadow = round(median(looks.map { it.shadow })!!),
            lines = mode(looks.map { it.lines }),
            animation = mode(looks.map { it.animation }),
            highlight = mode(looks.map { it.highlight }),
            activeBox = mode(looks.map { it.activeBox }),
            letterSpacing = round(median(looks.map { it.letterSpacing })!!),
            dim = mode(looks.map { it.dim }),
            phrases = looks.count { it.phrases } * 2 > looks.size,
            keepStops = looks.count { it.keepStops } * 2 > looks.size,
        )
    }

    /** A filter-free colour grade that leans the way the references do (kept gentle). */
    fun grade(saturation: Double, brightness: Double, warmth: Double): Grade {
        // Everyday phone video sits near saturation 0.35, brightness 0.5, warmth 0.05. A video
        // filmed in a dark room is dark because of the room, not the edit, so only lean a little:
        // copying that in full would turn the owner's next video muddy.
        fun gentle(x: Double) = round((x * 0.4).coerceIn(-0.12, 0.12))
        return when {
            saturation < 0.06 -> Grade(filter = "mono")
            else -> Grade(
                saturation = gentle((saturation - 0.35) * 1.5),
                brightness = gentle((brightness - 0.5) * 0.8),
                warmth = gentle((warmth - 0.05) * 2.0),
            )
        }
    }

    /** One friendly line about the style, used until the on-device model writes a better one. */
    fun describe(p: StyleProfile): String {
        val parts = mutableListOf<String>()
        parts += (p.mood.ifBlank { "Your style" }).replaceFirstChar { it.uppercase() } +
            ": cuts about every ${fmt(p.shotLength)} s" + if (p.introShot < p.middleShot * 0.75) " (faster at the start)" else ""
        parts += when {
            p.zoomsPerMinute < 0.5 -> "no zooms"
            p.zoomsPerMinute >= 12 -> "lots of punch-ins"
            else -> "a punch-in every ${fmt(60 / p.zoomsPerMinute)} s"
        }
        parts += p.caption?.let { c ->
            val colour = colourName(c.text) + if (c.active != c.text) " and ${colourName(c.active)}" else ""
            "${if (c.uppercase) "capital " else ""}$colour captions in ${fontName(c.font)} ${FontMatch.weightName(c.weight)}" +
                (if (c.outline && c.stroke > 0) " with an outline" else if (c.shadow > 0.15) " with a shadow" else "") +
                (if (c.animation == "word") ", one word at a time" else "")
        } ?: "no captions"
        parts += when {
            p.pictures.perMinute < 0.5 -> "no pictures"
            p.pictures.full -> "full-screen pictures"
            else -> "picture cards"
        }
        p.transitions.share.maxByOrNull { it.value }?.takeIf { it.value >= 0.1 }?.let { parts += "${it.key.replace('_', ' ')} transitions" }
        if (p.popups.perMinute >= 0.5) parts += "key words pop up"
        p.looks.forEach { parts += it.replace('_', ' ') }
        if (p.sfx.learned) parts += if (p.sfx.rate.values.any { it >= 0.3 }) "sound effects on ${p.sfx.rate.filter { it.value >= 0.3 }.keys.joinToString(" and ") { it + "s" }}" else "hardly any sound effects"
        if (p.title != null) parts += "opens with a title"
        p.ending?.let { parts += "ends with \"${it.text}\"" }
        return parts.joinToString(", ") + "."
    }

    fun fontName(id: String) = FontMatch.names[id] ?: id

    /**
     * Learns from the owner's fixes: [before] is the AI's edit (or the last
     * version learned from), [after] is what the owner exported.
     */
    fun learnFromFix(profile: StyleProfile, before: EditPlan, after: EditPlan): StyleProfile {
        var p = profile
        val notes = mutableListOf<String>()

        // Captions.
        val bc = before.captions
        val ac = after.captions
        if (bc != null && ac == null) notes += "turned captions off"
        if (ac != null) {
            val look = ac.look ?: CaptionStyles.toLook(CaptionStyles.byId(ac.preset))
            val beforeLook = bc?.let { it.look ?: CaptionStyles.toLook(CaptionStyles.byId(it.preset)) }
            if (look != beforeLook) {
                p = p.copy(caption = look)
                notes += "changed the caption look"
            }
            if (bc != null && abs(ac.y - bc.y) > 0.03) {
                p = p.copy(captionY = round(ac.y))
                notes += if (ac.y < bc.y) "moved captions up" else "moved captions down"
            }
        }

        // Zooms and photos: move the rate towards what was kept.
        val minutes = (after.duration / 60.0).coerceAtLeast(0.1)
        if (after.zooms.size != before.zooms.size) {
            // Took most of the closer shots out: hold each framing for longer next time.
            p.framing?.let { f -> p = p.copy(framing = f.copy(shot = round((f.shot * if (after.zooms.size < before.zooms.size) 1.3 else 0.85).coerceIn(0.8, 8.0)))) }
            p = p.copy(zoomsPerMinute = round(towards(p.zoomsPerMinute, after.zooms.size / minutes)))
            val d = after.zooms.size - before.zooms.size
            notes += if (d < 0) "removed ${-d} zoom${if (d < -1) "s" else ""}" else "added $d zoom${if (d > 1) "s" else ""}"
        }
        if (after.overlays.size != before.overlays.size) {
            notes += if (after.overlays.size < before.overlays.size) "removed stock photos" else "added stock photos"
            p = p.copy(pictures = p.pictures.copy(perMinute = round(towards(p.pictures.perMinute, after.overlays.size / minutes))))
        }

        // Transitions and pop-up words the owner took out (or added).
        if (after.transitions.size != before.transitions.size && before.transitions.isNotEmpty()) {
            val keep = after.transitions.size.toDouble() / before.transitions.size
            p = p.copy(transitions = p.transitions.copy(share = p.transitions.share.mapValues { round(towards(it.value, it.value * keep)) }))
            notes += if (keep < 1) "removed transitions" else "added transitions"
        }
        val popsBefore = before.layers.count { it.id.startsWith("popup") }
        val popsAfter = after.layers.count { it.id.startsWith("popup") }
        if (popsBefore > 0 && popsAfter != popsBefore) {
            p = p.copy(popups = p.popups.copy(perMinute = round(towards(p.popups.perMinute, popsAfter / minutes))))
            notes += if (popsAfter < popsBefore) "removed pop-up words" else "added pop-up words"
        }

        // Cut tighter or looser.
        if (before.duration > 0 && after.duration < before.duration * 0.9) {
            p = p.copy(
                shotLength = round((p.shotLength * 0.9).coerceAtLeast(0.6)),
                middleShot = round((p.middleShot * 0.9).coerceAtLeast(0.6)),
            )
            notes += "cut ${((1 - after.duration / before.duration) * 100).roundToInt()}% more out"
        }

        // Colour.
        if (after.grade != before.grade) {
            p = p.copy(grade = after.grade)
            notes += if (after.grade.filter != before.grade.filter) "picked the ${after.grade.filter} filter" else "changed the colour"
        }

        // Title.
        if (before.hook != null && after.hook == null) {
            p = p.copy(title = null)
            notes += "removed the title"
        }
        else if (before.hook != null && after.hook != null && before.hook.text != after.hook.text) notes += "rewrote the title as \"${after.hook.text}\""

        if (notes.isEmpty()) return profile
        val updated = p.copy(fixes = p.fixes + 1, notes = (p.notes + notes).takeLast(MAX_NOTES))
        return updated.copy(feel = if (profile.feel == describe(profile) || profile.feel.isBlank()) describe(updated) else updated.feel)
    }

    fun colourName(hex: String): String {
        val c = CaptionStyles.color(hex, 0xFFFFFFFF.toInt())
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        return when {
            max < 60 -> "black"
            min > 200 -> "white"
            max - min < 30 -> "grey"
            r > 180 && g > 130 && b < 110 -> if (g > 200) "yellow" else "gold"
            r >= g && r >= b -> if (b > 150) "pink" else if (g > 100) "orange" else "red"
            g >= r && g >= b -> "green"
            else -> if (r > 120) "purple" else "blue"
        }
    }

    private fun towards(old: Double, target: Double) = old + (target - old) * FIX_WEIGHT

    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    private fun fmt(x: Double) = if (x >= 10) x.roundToInt().toString() else "%.1f".format(x)

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
