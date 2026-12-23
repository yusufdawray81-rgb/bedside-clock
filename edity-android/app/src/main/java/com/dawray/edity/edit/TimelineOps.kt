package com.dawray.edity.edit

import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Layer
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.Source

/** Where a moment of the finished video falls: which clip on the timeline, and how far into it. */
data class Position(val index: Int, val offset: Double)

/**
 * Every change the timeline can make, as plain functions from one plan to the
 * next. The editor keeps each result in its undo history. Times in seconds.
 */
object TimelineOps {
    /** Shortest a clip can be trimmed to. */
    const val MIN_LENGTH = 0.2
    const val MIN_SPEED = 0.25
    const val MAX_SPEED = 4.0

    fun starts(plan: EditPlan): List<Double> =
        plan.segments.runningFold(0.0) { acc, s -> acc + s.length }.dropLast(1)

    /** The clip playing at output time [t] (the last clip if [t] is past the end). */
    fun positionAt(plan: EditPlan, t: Double): Position {
        if (plan.segments.isEmpty()) return Position(0, 0.0)
        val starts = starts(plan)
        for (i in plan.segments.indices.reversed()) {
            if (t >= starts[i] - 1e-9) {
                val len = plan.segments[i].length
                return Position(i, (t - starts[i]).coerceIn(0.0, len))
            }
        }
        return Position(0, 0.0)
    }

    fun timeOf(plan: EditPlan, position: Position): Double =
        (starts(plan).getOrNull(position.index) ?: 0.0) + position.offset

    /** Adds whole clips to the end of the timeline. */
    fun addSources(plan: EditPlan, sources: List<Source>): EditPlan {
        val used = plan.sources.map { it.id }.toMutableSet()
        var n = plan.sources.size
        val added = sources.map { s ->
            var id: String
            do { id = "c${++n}" } while (id in used)
            used += id
            s.copy(id = id)
        }
        return plan.copy(
            // Auto-reframe is set up for one wide clip; new clips may be shaped differently.
            reframe = null,
            sources = plan.sources + added,
            segments = plan.segments + added.map { Segment(it.id, 0.0, it.duration) },
        )
    }

    /** Cuts the clip under [t] in two. Does nothing too close to a clip's edge. */
    fun split(plan: EditPlan, t: Double): EditPlan {
        val (i, offset) = positionAt(plan, t)
        val seg = plan.segments.getOrNull(i) ?: return plan
        val len = seg.length
        if (offset < MIN_LENGTH || len - offset < MIN_LENGTH) return plan
        val cut = seg.`in` + offset * seg.speed
        val parts = listOf(seg.copy(out = cut), seg.copy(`in` = cut))
        return plan.copy(segments = plan.segments.take(i) + parts + plan.segments.drop(i + 1))
    }

    /** Removes clip [i]. The last clip on the timeline can't be removed. */
    fun delete(plan: EditPlan, i: Int): EditPlan {
        if (plan.segments.size <= 1 || i !in plan.segments.indices) return plan
        val start = starts(plan)[i]
        val len = plan.segments[i].length
        return ripple(plan.copy(segments = plan.segments.filterIndexed { k, _ -> k != i }), start + len, -len)
    }

    /** Puts a copy of clip [i] right after it. */
    fun duplicate(plan: EditPlan, i: Int): EditPlan {
        val seg = plan.segments.getOrNull(i) ?: return plan
        val end = starts(plan)[i] + seg.length
        return ripple(plan.copy(segments = plan.segments.take(i + 1) + seg + plan.segments.drop(i + 1)), end, seg.length)
    }

    /**
     * Keeps things placed on the finished video's timeline (text, stickers,
     * photos, zooms, the title) with the footage they belong to: everything
     * from [at] on moves by [delta]. Things that started in a removed part move
     * to where it was. Sounds on the audio track stay put, like music does.
     */
    fun ripple(plan: EditPlan, at: Double, delta: Double): EditPlan {
        if (delta == 0.0) return plan
        val gone = if (delta < 0) at + delta else at
        fun shift(t: Double): Double = when {
            t >= at - 1e-9 -> t + delta
            delta < 0 && t > gone -> gone
            else -> t
        }
        return plan.copy(
            layers = plan.layers.map { l ->
                val s = shift(l.start)
                l.copy(start = s, end = maxOf(s + MIN_LENGTH, shift(l.end)))
            },
            overlays = plan.overlays.map { o ->
                val s = shift(o.t)
                o.copy(t = s, d = if (o.look == "cluster") (shift(o.t + o.d) - s).coerceAtLeast(MIN_LENGTH) else o.d)
            },
            sfx = plan.sfx.map { it.copy(t = shift(it.t)) },
            // A framing that spans the change grows or shrinks with its shot, so there's never a gap back to wide.
            zooms = plan.zooms.map { z ->
                val s = shift(z.t)
                z.copy(t = s, d = if (z.ease == com.dawray.edity.look.Zooms.EASE) z.d else (shift(z.t + z.d) - s).coerceAtLeast(0.0))
            }.filter { it.d > 0.02 },
            transitions = plan.transitions.map { it.copy(t = shift(it.t)) },
            hook = plan.hook?.let { h -> h.copy(start = shift(h.start), end = maxOf(shift(h.start) + MIN_LENGTH, shift(h.end))) },
        )
    }

    /** Where output moment [p] falls in its own file, in seconds: what the player seeks to. */
    fun sourceTime(plan: EditPlan, p: Position): Double =
        plan.segments.getOrNull(p.index)?.let { p.offset * it.speed } ?: 0.0

    /**
     * Plays clip [i] [speed] times as fast. Text, photos, zooms and the title that sit on the
     * clip stay on the same moment of it, and what comes after moves along.
     */
    fun speed(plan: EditPlan, i: Int, speed: Double): EditPlan {
        val seg = plan.segments.getOrNull(i) ?: return plan
        val v = speed.coerceIn(MIN_SPEED, MAX_SPEED).coerceAtMost((seg.out - seg.`in`) / MIN_LENGTH)
        if (v <= 0 || kotlin.math.abs(v - seg.speed) < 1e-6) return plan
        val next = seg.copy(speed = v)
        val from = starts(plan)[i]
        val to = from + seg.length
        fun at(t: Double) = when {
            t <= from -> t
            t < to -> from + (t - from) * next.length / seg.length
            else -> t + next.length - seg.length
        }
        return plan.copy(
            segments = plan.segments.mapIndexed { k, s -> if (k == i) next else s },
            layers = plan.layers.map { l -> at(l.start).let { s -> l.copy(start = s, end = maxOf(s + MIN_LENGTH, at(l.end))) } },
            overlays = plan.overlays.map { o -> at(o.t).let { s -> o.copy(t = s, d = if (o.look == "cluster") (at(o.t + o.d) - s).coerceAtLeast(MIN_LENGTH) else o.d) } },
            sfx = plan.sfx.map { it.copy(t = at(it.t)) },
            zooms = plan.zooms.map { z -> at(z.t).let { s -> z.copy(t = s, d = if (z.ease == com.dawray.edity.look.Zooms.EASE) z.d else at(z.t + z.d) - s) } },
            transitions = plan.transitions.map { it.copy(t = at(it.t)) },
            hook = plan.hook?.let { h -> h.copy(start = at(h.start), end = maxOf(at(h.start) + MIN_LENGTH, at(h.end))) },
        )
    }

    /** Every clip at one speed. */
    fun speedAll(plan: EditPlan, speed: Double): EditPlan =
        plan.segments.indices.fold(plan) { p, i -> speed(p, i, speed) }

    /** Moves clip [from] to slot [to]. */
    fun move(plan: EditPlan, from: Int, to: Int): EditPlan {
        if (from !in plan.segments.indices) return plan
        val target = to.coerceIn(0, plan.segments.lastIndex)
        if (target == from) return plan
        val list = plan.segments.toMutableList()
        val seg = list.removeAt(from)
        list.add(target, seg)
        return plan.copy(segments = list)
    }

    /** Sets clip [i]'s start and end in its source, kept inside the source and at least [MIN_LENGTH] long. */
    fun trim(plan: EditPlan, i: Int, newIn: Double, newOut: Double): EditPlan {
        val seg = plan.segments.getOrNull(i) ?: return plan
        val srcLen = plan.sources.firstOrNull { it.id == seg.src }?.duration ?: seg.out
        var a = newIn.coerceIn(0.0, srcLen)
        var b = newOut.coerceIn(0.0, srcLen)
        val least = MIN_LENGTH * seg.speed
        if (b - a < least) {
            // Keep the edge that didn't move.
            if (a != seg.`in`) a = (b - least).coerceAtLeast(0.0) else b = (a + least).coerceAtMost(srcLen)
        }
        val list = plan.segments.toMutableList()
        list[i] = seg.copy(`in` = a, out = b)
        val oldEnd = starts(plan)[i] + seg.length
        return ripple(plan.copy(segments = list), oldEnd, list[i].length - seg.length)
    }

    /**
     * How close clip [i] is framed: 1.0 is the whole picture. Replaces the zooms inside
     * that clip, and leaves the ones in other clips as they are.
     */
    fun frame(plan: EditPlan, i: Int, scale: Double): EditPlan {
        val seg = plan.segments.getOrNull(i) ?: return plan
        val from = starts(plan)[i]
        val to = from + seg.length
        // Hold on to the same point (the eyes) the other zooms do.
        val like = plan.zooms.minByOrNull { kotlin.math.abs(it.t - from) }
        val kept = plan.zooms.flatMap { z ->
            val end = z.t + z.d
            if (end <= from + 1e-6 || z.t >= to - 1e-6) listOf(z)
            else listOfNotNull(
                z.copy(d = from - z.t).takeIf { it.d > 0.05 },
                z.copy(t = to, d = end - to).takeIf { it.d > 0.05 },
            )
        }
        val mine = if (scale < 1.01) emptyList() else listOf(
            com.dawray.edity.plan.Zoom(t = from, d = to - from, scale = scale, cx = like?.cx ?: 0.5, cy = like?.cy ?: 0.35, ease = com.dawray.edity.look.Zooms.CUT),
        )
        return plan.copy(zooms = (kept + mine).sortedBy { it.t })
    }

    /** How close clip [i] is framed now, at its middle. */
    fun framing(plan: EditPlan, i: Int): Double {
        val seg = plan.segments.getOrNull(i) ?: return 1.0
        return com.dawray.edity.look.Zooms.at(plan.zooms, starts(plan)[i] + seg.length / 2).first
    }

    // ---- Audio track ----

    fun addAudio(plan: EditPlan, clip: AudioClip): EditPlan = plan.copy(audioClips = plan.audioClips + clip)

    fun deleteAudio(plan: EditPlan, id: String): EditPlan =
        plan.copy(audioClips = plan.audioClips.filterNot { it.id == id })

    private fun updateAudio(plan: EditPlan, id: String, change: (AudioClip) -> AudioClip): EditPlan =
        plan.copy(audioClips = plan.audioClips.map { if (it.id == id) change(it) else it })

    /** Slides a sound along the timeline; it can't start before 0. */
    fun moveAudio(plan: EditPlan, id: String, start: Double): EditPlan =
        updateAudio(plan, id) { it.copy(start = start.coerceAtLeast(0.0)) }

    /**
     * Trims a sound. Moving the left edge also moves where it starts on the
     * timeline, so the part that stays doesn't shift.
     */
    fun trimAudio(plan: EditPlan, id: String, newIn: Double, newOut: Double): EditPlan = updateAudio(plan, id) { c ->
        var a = newIn.coerceIn(0.0, c.fileDuration)
        var b = newOut.coerceIn(0.0, c.fileDuration)
        if (b - a < MIN_LENGTH) {
            if (a != c.`in`) a = (b - MIN_LENGTH).coerceAtLeast(0.0) else b = (a + MIN_LENGTH).coerceAtMost(c.fileDuration)
        }
        val start = (c.start + (a - c.`in`)).coerceAtLeast(0.0)
        c.copy(`in` = a, out = b, start = start)
    }

    fun audioVolume(plan: EditPlan, id: String, volume: Double): EditPlan =
        updateAudio(plan, id) { it.copy(volume = volume.coerceIn(0.0, 2.0)) }

    /** Cuts the sound [id] in two at output time [t]. */
    fun splitAudio(plan: EditPlan, id: String, t: Double, newId: String): EditPlan {
        val c = plan.audioClips.firstOrNull { it.id == id } ?: return plan
        val offset = t - c.start
        if (offset < MIN_LENGTH || c.length - offset < MIN_LENGTH) return plan
        val cut = c.`in` + offset
        val left = c.copy(out = cut)
        val right = c.copy(id = newId, `in` = cut, start = t)
        return plan.copy(audioClips = plan.audioClips.flatMap { if (it.id == id) listOf(left, right) else listOf(it) })
    }

    /** Rows for drawing the audio track: sounds that overlap go on separate rows. */
    fun audioLanes(clips: List<AudioClip>): List<List<AudioClip>> = lanes(clips, { it.start }, { it.end })

    /** Rows for drawing the layers track. */
    fun layerLanes(layers: List<Layer>): List<List<Layer>> = lanes(layers, { it.start }, { it.end })

    fun <T> lanes(items: List<T>, start: (T) -> Double, end: (T) -> Double): List<List<T>> {
        val lanes = mutableListOf<MutableList<T>>()
        for (c in items.sortedBy(start)) {
            val lane = lanes.firstOrNull { end(it.last()) <= start(c) + 1e-6 }
            if (lane != null) lane += c else lanes += mutableListOf(c)
        }
        return lanes
    }

    // ---- Layers: text, stickers, photos, doodles ----

    fun addLayer(plan: EditPlan, layer: Layer): EditPlan = plan.copy(layers = plan.layers + layer)

    fun updateLayer(plan: EditPlan, id: String, change: (Layer) -> Layer): EditPlan =
        plan.copy(layers = plan.layers.map { if (it.id == id) change(it) else it })

    fun deleteLayer(plan: EditPlan, id: String): EditPlan = plan.copy(layers = plan.layers.filterNot { it.id == id })

    fun duplicateLayer(plan: EditPlan, id: String, newId: String): EditPlan {
        val l = plan.layers.firstOrNull { it.id == id } ?: return plan
        return plan.copy(layers = plan.layers + l.copy(id = newId, x = (l.x + 0.04).coerceAtMost(0.95), y = (l.y + 0.04).coerceAtMost(0.95)))
    }

    /** Slides a layer along the timeline, keeping its length. */
    fun moveLayer(plan: EditPlan, id: String, start: Double): EditPlan = updateLayer(plan, id) { l ->
        val s = start.coerceAtLeast(0.0)
        l.copy(start = s, end = s + l.length)
    }

    /** Sets when a layer shows, at least [MIN_LENGTH] long and never before 0. */
    fun timeLayer(plan: EditPlan, id: String, start: Double, end: Double): EditPlan = updateLayer(plan, id) { l ->
        var a = start.coerceAtLeast(0.0)
        var b = end
        if (b - a < MIN_LENGTH) {
            if (a != l.start) a = b - MIN_LENGTH else b = a + MIN_LENGTH
        }
        l.copy(start = a.coerceAtLeast(0.0), end = b)
    }
}

/** Undo and redo for the editor: every committed plan, newest last. */
class History<T>(initial: T, private val limit: Int = 60) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    var current: T = initial
        private set

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun push(next: T) {
        if (next == current) return
        past.addLast(current)
        if (past.size > limit) past.removeFirst()
        future.clear()
        current = next
    }

    fun undo(): T {
        if (past.isEmpty()) return current
        future.addLast(current)
        current = past.removeLast()
        return current
    }

    fun redo(): T {
        if (future.isEmpty()) return current
        past.addLast(current)
        current = future.removeLast()
        return current
    }
}

/** Changes to the title an AI edit wrote at the start. */
object TitleOps {
    fun time(plan: EditPlan, start: Double, end: Double): EditPlan {
        val h = plan.hook ?: return plan
        var a = start.coerceAtLeast(0.0)
        var b = end.coerceAtMost(maxOf(plan.duration, h.end))
        if (b - a < 0.4) if (a != h.start) a = (b - 0.4).coerceAtLeast(0.0) else b = a + 0.4
        return plan.copy(hook = h.copy(start = a, end = b))
    }

    fun move(plan: EditPlan, start: Double): EditPlan {
        val h = plan.hook ?: return plan
        val len = h.end - h.start
        val a = start.coerceIn(0.0, (plan.duration - len).coerceAtLeast(0.0))
        return plan.copy(hook = h.copy(start = a, end = a + len))
    }

    /** Moves the title up or down and makes it bigger or smaller. */
    fun place(plan: EditPlan, dy: Double, zoom: Double): EditPlan {
        val h = plan.hook ?: return plan
        return plan.copy(hook = h.copy(top = (h.top + dy).coerceIn(0.03, 0.85), look = h.look?.let { it.copy(size = (it.size * zoom).coerceIn(0.035, 0.11)) }))
    }
}
