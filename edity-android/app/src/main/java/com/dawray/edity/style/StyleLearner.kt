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
        val withMusic = stats.filter { it.musicDb != null }
        val shot = median(stats.mapNotNull { it.shotLength }) ?: previous.shotLength
        val bpm = median(stats.mapNotNull { it.bpm })
        val profile = previous.copy(
            references = stats.size,
            caption = if (withCaptions.size * 2 >= stats.size) captionLook(withCaptions.map { it.caption!! }) else null,
            captionY = median(stats.mapNotNull { it.captionY }) ?: previous.captionY,
            shotLength = round(shot.coerceIn(0.6, 20.0)),
            zoomsPerMinute = round(median(stats.map { it.zoomsPerMinute }) ?: previous.zoomsPerMinute),
            zoomScale = round((median(stats.mapNotNull { it.zoomScale }) ?: previous.zoomScale).coerceIn(1.05, 1.3)),
            music = withMusic.size * 2 >= stats.size,
            musicDb = round((median(withMusic.mapNotNull { it.musicDb }) ?: previous.musicDb).coerceIn(-30.0, -3.0)),
            musicMood = when {
                bpm == null -> if (shot < 2.0) "energetic" else previous.musicMood
                bpm >= 125 -> "energetic"
                bpm < 95 -> "calm"
                else -> "upbeat"
            },
            grade = grade(
                median(stats.map { it.saturation })!!,
                median(stats.map { it.brightness })!!,
                median(stats.map { it.warmth })!!,
            ),
        )
        return profile.copy(feel = describe(profile))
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
            maxWords = median(looks.map { it.maxWords.toDouble() })!!.roundToInt().coerceIn(1, 6),
        )
    }

    /** A filter-free colour grade that leans the way the references do (kept gentle). */
    fun grade(saturation: Double, brightness: Double, warmth: Double): Grade {
        // Everyday phone video sits near saturation 0.35, brightness 0.5, warmth 0.05.
        fun gentle(x: Double) = round((x).coerceIn(-0.35, 0.35))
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
        val cuts = when (p.pace) {
            "fast" -> "Fast cuts"
            "calm" -> "Slow, calm cuts"
            else -> "Steady cuts"
        } + " about every ${fmt(p.shotLength)} s"
        val zooms = when {
            p.zoomsPerMinute < 0.5 -> "no zooms"
            p.zoomsPerMinute >= 12 -> "lots of punch-ins"
            else -> "a punch-in every ${fmt(60 / p.zoomsPerMinute)} s"
        }
        val captions = p.caption?.let { c ->
            val colour = colourName(c.text) + if (c.active != c.text) " and ${colourName(c.active)}" else ""
            "${if (c.uppercase) "loud " else ""}$colour captions"
        } ?: "no captions"
        val music = if (p.music) "${p.musicMood} music" else "no music"
        return "$cuts, $zooms, $captions, $music."
    }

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
            p = p.copy(zoomsPerMinute = round(towards(p.zoomsPerMinute, after.zooms.size / minutes)))
            val d = after.zooms.size - before.zooms.size
            notes += if (d < 0) "removed ${-d} zoom${if (d < -1) "s" else ""}" else "added $d zoom${if (d > 1) "s" else ""}"
        }
        if (after.overlays.size != before.overlays.size) {
            p = p.copy(photosPerMinute = round(towards(p.photosPerMinute, after.overlays.size / minutes)))
            notes += if (after.overlays.size < before.overlays.size) "removed stock photos" else "added stock photos"
        }

        // Cut tighter or looser.
        if (before.duration > 0 && after.duration < before.duration * 0.9) {
            p = p.copy(shotLength = round((p.shotLength * 0.9).coerceAtLeast(0.6)))
            notes += "cut ${((1 - after.duration / before.duration) * 100).roundToInt()}% more out"
        }

        // Colour.
        if (after.grade != before.grade) {
            p = p.copy(grade = after.grade)
            notes += if (after.grade.filter != before.grade.filter) "picked the ${after.grade.filter} filter" else "changed the colour"
        }

        // Music and title.
        if (before.music != null && after.music == null) {
            p = p.copy(music = false)
            notes += "took the music out"
        }
        if (before.hook != null && after.hook == null) notes += "removed the title"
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
