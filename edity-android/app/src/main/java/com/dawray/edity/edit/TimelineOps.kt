package com.dawray.edity.edit

import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.EditPlan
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

    fun starts(plan: EditPlan): List<Double> =
        plan.segments.runningFold(0.0) { acc, s -> acc + (s.out - s.`in`) }.dropLast(1)

    /** The clip playing at output time [t] (the last clip if [t] is past the end). */
    fun positionAt(plan: EditPlan, t: Double): Position {
        if (plan.segments.isEmpty()) return Position(0, 0.0)
        val starts = starts(plan)
        for (i in plan.segments.indices.reversed()) {
            if (t >= starts[i] - 1e-9) {
                val len = plan.segments[i].out - plan.segments[i].`in`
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
            sources = plan.sources + added,
            segments = plan.segments + added.map { Segment(it.id, 0.0, it.duration) },
        )
    }

    /** Cuts the clip under [t] in two. Does nothing too close to a clip's edge. */
    fun split(plan: EditPlan, t: Double): EditPlan {
        val (i, offset) = positionAt(plan, t)
        val seg = plan.segments.getOrNull(i) ?: return plan
        val len = seg.out - seg.`in`
        if (offset < MIN_LENGTH || len - offset < MIN_LENGTH) return plan
        val cut = seg.`in` + offset
        val parts = listOf(seg.copy(out = cut), seg.copy(`in` = cut))
        return plan.copy(segments = plan.segments.take(i) + parts + plan.segments.drop(i + 1))
    }

    /** Removes clip [i]. The last clip on the timeline can't be removed. */
    fun delete(plan: EditPlan, i: Int): EditPlan {
        if (plan.segments.size <= 1 || i !in plan.segments.indices) return plan
        return plan.copy(segments = plan.segments.filterIndexed { k, _ -> k != i })
    }

    /** Puts a copy of clip [i] right after it. */
    fun duplicate(plan: EditPlan, i: Int): EditPlan {
        val seg = plan.segments.getOrNull(i) ?: return plan
        return plan.copy(segments = plan.segments.take(i + 1) + seg + plan.segments.drop(i + 1))
    }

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
        if (b - a < MIN_LENGTH) {
            // Keep the edge that didn't move.
            if (a != seg.`in`) a = (b - MIN_LENGTH).coerceAtLeast(0.0) else b = (a + MIN_LENGTH).coerceAtMost(srcLen)
        }
        val list = plan.segments.toMutableList()
        list[i] = seg.copy(`in` = a, out = b)
        return plan.copy(segments = list)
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
    fun audioLanes(clips: List<AudioClip>): List<List<AudioClip>> {
        val lanes = mutableListOf<MutableList<AudioClip>>()
        for (c in clips.sortedBy { it.start }) {
            val lane = lanes.firstOrNull { it.last().end <= c.start + 1e-6 }
            if (lane != null) lane += c else lanes += mutableListOf(c)
        }
        return lanes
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
