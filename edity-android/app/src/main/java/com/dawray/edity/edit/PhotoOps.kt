package com.dawray.edity.edit

import com.dawray.edity.look.Layout
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Overlay
import com.dawray.edity.plan.SfxCue
import kotlin.math.abs

/** Photos that show together: [members] are their places in plan.overlays, in the order they pop in. */
data class PhotoGroup(val members: List<Int>, val start: Double, val end: Double) {
    val length: Double get() = end - start
    val first: Int get() = members.first()
}

/** A picture that's ready to go in: already saved in the project folder. */
data class NewPhoto(val file: String, val url: String, val credit: String = "", val creditUrl: String = "", val query: String = "")

/**
 * Changes to the photos an AI edit put in (or you did): move, trim, swap, add
 * and remove them. A photo's pop sound always goes with it.
 */
object PhotoOps {
    /** Shortest a photo may show. */
    const val MIN_SHOW = 0.3
    private const val SAME = 0.03

    /** Photos side by side that leave at the same moment are one group. */
    fun groups(plan: EditPlan): List<PhotoGroup> {
        val out = mutableListOf<MutableList<Int>>()
        for (i in plan.overlays.indices.sortedBy { plan.overlays[it].t }) {
            val o = plan.overlays[i]
            val g = out.lastOrNull()?.takeIf { g ->
                val p = plan.overlays[g.last()]
                o.look == CLUSTER && p.look == CLUSTER && abs(end(o) - end(p)) < SAME && o.t < end(p)
            }
            if (g != null) g += i else out += mutableListOf(i)
        }
        return out.map { g -> PhotoGroup(g, plan.overlays[g.first()].t, g.maxOf { end(plan.overlays[it]) }) }
    }

    /** The group photo [i] is in. */
    fun groupOf(plan: EditPlan, i: Int): PhotoGroup? = groups(plan).firstOrNull { i in it.members }

    /** Slides a group along the timeline, kept inside the video. */
    fun move(plan: EditPlan, i: Int, start: Double): EditPlan {
        val g = groupOf(plan, i) ?: return plan
        val delta = start.coerceIn(0.0, (plan.duration - g.length).coerceAtLeast(0.0)) - g.start
        return change(plan, g.members) { it.copy(t = r(it.t + delta)) }
    }

    /** Sets when a group comes and goes. The photos keep their rhythm; ones that no longer fit pop in sooner. */
    fun time(plan: EditPlan, i: Int, start: Double, end: Double): EditPlan {
        val g = groupOf(plan, i) ?: return plan
        var a = start.coerceAtLeast(0.0)
        var b = end.coerceAtMost(maxOf(plan.duration, g.end))
        if (b - a < MIN_SHOW) if (a != g.start) a = (b - MIN_SHOW).coerceAtLeast(0.0) else b = a + MIN_SHOW
        val was = (g.end - g.start).coerceAtLeast(0.01)
        return change(plan, g.members) { o ->
            // Trimming the start squeezes the pop-ins; trimming the end only moves the goodbye.
            val t = if (a != g.start) a + (o.t - g.start) * (b - a) / was else minOf(o.t, b - MIN_SHOW * 0.7).coerceAtLeast(a)
            o.copy(t = r(t), d = r(b - t))
        }
    }

    /** Moves a group on the picture by ([dx], [dy]) and makes it [zoom] times bigger about its middle. */
    fun place(plan: EditPlan, i: Int, dx: Double, dy: Double, zoom: Double = 1.0): EditPlan {
        val g = groupOf(plan, i) ?: return plan
        val b = g.members.map { plan.overlays[it].box }
        if (b.any { it.size < 4 } || g.members.any { plan.overlays[it].full }) return plan
        val left = b.minOf { it[0] }
        val top = b.minOf { it[1] }
        val w = b.maxOf { it[0] + it[2] } - left
        val h = b.maxOf { it[1] + it[3] } - top
        val z = zoom.coerceIn(0.4 * 0.2 / w, 0.98 / w).coerceAtMost(0.9 / h)
        // Never lost off the edge: the middle stays on the picture.
        val cx = (left + w / 2 + dx).coerceIn(0.05, 0.95)
        val cy = (top + h / 2 + dy).coerceIn(0.05, 0.95)
        val list = plan.overlays.toMutableList()
        g.members.forEach { k ->
            val o = list[k]
            list[k] = o.copy(
                box = listOf(cx + (o.box[0] - left - w / 2) * z, cy + (o.box[1] - top - h / 2) * z, o.box[2] * z, o.box[3] * z).map(::r),
            )
        }
        return plan.copy(overlays = list)
    }

    /** Puts another picture where photo [i] is, same place and time. */
    fun swap(plan: EditPlan, i: Int, photo: NewPhoto): EditPlan {
        if (i !in plan.overlays.indices) return plan
        val list = plan.overlays.toMutableList()
        list[i] = list[i].copy(file = photo.file, url = photo.url, credit = photo.credit, creditUrl = photo.creditUrl, query = photo.query.ifBlank { list[i].query })
        return plan.copy(overlays = list)
    }

    /** Takes one photo out; the others in its group close up around the middle. */
    fun remove(plan: EditPlan, i: Int): EditPlan {
        val g = groupOf(plan, i) ?: return plan
        val gone = plan.overlays[i]
        val rest = g.members - i
        var next = plan
        if (rest.isNotEmpty() && gone.look == CLUSTER) {
            val middle = g.members.map { plan.overlays[it].box }.let { b -> (b.minOf { it[0] } + b.maxOf { it[0] + it[2] }) / 2 }
            val w = rest.sumOf { plan.overlays[it].box[2] }
            var x = middle - w / 2
            val list = plan.overlays.toMutableList()
            rest.forEach { k -> list[k] = list[k].let { o -> o.copy(box = listOf(r(x), o.box[1], o.box[2], o.box[3])) }; x += list[k].box[2] }
            next = next.copy(overlays = list)
        }
        return next.copy(overlays = next.overlays.filterIndexed { k, _ -> k != i }, sfx = next.sfx.filterNot { isPopOf(it, gone) })
    }

    /** Takes a whole group out. */
    fun removeGroup(plan: EditPlan, i: Int): EditPlan {
        val g = groupOf(plan, i) ?: return plan
        val gone = g.members.map { plan.overlays[it] }
        return plan.copy(
            overlays = plan.overlays.filterIndexed { k, _ -> k !in g.members },
            sfx = plan.sfx.filterNot { c -> gone.any { isPopOf(c, it) } },
        )
    }

    /** Adds [photos] as one group at [at], popping in one after another with a soft pop each. */
    fun add(plan: EditPlan, photos: List<NewPhoto>, at: Double, seconds: Double = 2.0): EditPlan {
        if (photos.isEmpty()) return plan
        val shown = photos.take(3)
        val start = at.coerceIn(0.0, (plan.duration - 0.5).coerceAtLeast(0.0))
        // Not on top of the next group.
        val next = groups(plan).map { it.start }.filter { it > start + 0.5 }.minOrNull() ?: plan.duration
        val end = minOf(start + seconds, next, plan.duration).coerceAtLeast(start + 0.5)
        val step = minOf(0.4, (end - start) / (shown.size + 1))
        return addTimed(plan, shown, shown.indices.map { start + step * it }, end, null)
    }

    /** Adds [photos] as one group, each popping in at its time in [at], all gone at [end]. [face] is what to stay clear of. */
    fun addTimed(plan: EditPlan, photos: List<NewPhoto>, at: List<Double>, end: Double, face: com.dawray.edity.look.Box?): EditPlan {
        val boxes = boxes(plan, photos.size, face)
        val added = photos.mapIndexed { k, p ->
            val t = at[k]
            Overlay(
                url = p.url, file = p.file, t = r(t), d = r(end - t), box = boxes[k], credit = p.credit, creditUrl = p.creditUrl,
                tilt = com.dawray.edity.extras.Clusters.tilt(k), look = CLUSTER, query = p.query,
            )
        }
        return plan.copy(
            overlays = (plan.overlays + added).sortedBy { it.t },
            sfx = (plan.sfx + added.map { SfxCue(com.dawray.edity.audio.Sfx.POP, it.t) }).sortedBy { it.t },
        )
    }

    /** Where a new group goes: in line with the groups already there, or just above the captions. */
    private fun boxes(plan: EditPlan, count: Int, face: com.dawray.edity.look.Box?): List<List<Double>> {
        val like = plan.overlays.firstOrNull { it.look == CLUSTER && it.box.size == 4 }?.box
        val made = if (like == null) com.dawray.edity.extras.Clusters.boxes(count, plan.captions?.y ?: 0.745, face) else null
        if (made != null) return made.map { b -> listOf(b.left, b.top, b.width, b.height).map(::r) }
        val h = like?.get(3) ?: 0.16
        val y = like?.get(1) ?: 0.42
        val w = minOf(like?.get(2) ?: 0.21, (Layout.SAFE.width - 0.04) / count)
        return (0 until count).map { k -> listOf(0.5 - w * count / 2 + w * k, y, w, h).map(::r) }
    }

    private fun change(plan: EditPlan, members: List<Int>, how: (Overlay) -> Overlay): EditPlan {
        val list = plan.overlays.toMutableList()
        val sfx = plan.sfx.toMutableList()
        members.forEach { k ->
            val before = list[k]
            list[k] = how(before)
            val c = sfx.indexOfFirst { isPopOf(it, before) }
            if (c >= 0) sfx[c] = sfx[c].copy(t = list[k].t)
        }
        return plan.copy(overlays = list, sfx = sfx)
    }

    private fun isPopOf(c: SfxCue, o: Overlay) = c.file == com.dawray.edity.audio.Sfx.POP && abs(c.t - o.t) < SAME

    private fun end(o: Overlay) = o.t + o.d
    private fun r(x: Double) = Math.round(x * 1000) / 1000.0
    private const val CLUSTER = "cluster"
}
