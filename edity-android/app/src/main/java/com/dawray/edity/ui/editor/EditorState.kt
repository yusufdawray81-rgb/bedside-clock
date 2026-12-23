package com.dawray.edity.ui.editor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dawray.edity.edit.BedRenderer
import com.dawray.edity.edit.History
import com.dawray.edity.edit.Projects
import com.dawray.edity.plan.EditPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What's selected on the timeline. */
sealed interface Selection {
    data class Clip(val index: Int) : Selection
    data class Sound(val id: String) : Selection
    data class Layer(val id: String) : Selection
    /** The big title at the top. */
    data object Title : Selection
    /** A photo in plan.overlays (its whole group moves and trims together). */
    data class Photo(val index: Int) : Selection
    /** The caption that starts with this word of plan.words. */
    data class Caption(val word: Int) : Selection
    /** A sound cue in plan.sfx (a whoosh on a cut, a ding on a word). */
    data class Cue(val index: Int) : Selection
    data object Music : Selection
}

/**
 * The editor's state: the plan being edited, undo history, the selection and
 * the sound mix. Every committed change is saved straight away.
 */
class EditorState(
    private val context: Context,
    val projectId: String,
    initial: EditPlan,
    private val scope: CoroutineScope,
) {
    private val projects = Projects(context)
    val dir = projects.dir(projectId)
    private val history = History(initial)
    private val bedRenderer = BedRenderer(context)
    private val saveLock = Mutex()
    private var bedJob: Job? = null

    /** The plan on screen, including a drag that hasn't been let go yet. */
    var plan by mutableStateOf(initial)
        private set

    /** The last plan that went into the undo history (what the player plays). */
    var committed by mutableStateOf(initial)
        private set

    var selection by mutableStateOf<Selection?>(null)

    /** Where the playhead is, in seconds of the finished video. */
    var time by mutableDoubleStateOf(0.0)

    /** The sound mix file in the project folder (music and the audio track), or null. */
    var bed by mutableStateOf(initial.bed)
        private set
    var mixing by mutableStateOf(false)
        private set

    private var version by mutableIntStateOf(0)
    val canUndo: Boolean get() { version; return history.canUndo }
    val canRedo: Boolean get() { version; return history.canRedo }

    /** Shows a change while a finger is still dragging. */
    fun preview(next: EditPlan) {
        plan = next
    }

    /** Keeps a change: undo history, save, and a new sound mix if the sound changed. */
    fun commit(next: EditPlan) {
        val before = committed
        history.push(next)
        apply(next, before)
    }

    /** Puts back the last committed plan (a drag that ended up where it started). */
    fun cancelPreview() {
        plan = committed
    }

    fun undo() = apply(history.undo(), committed)

    fun redo() = apply(history.redo(), committed)

    private fun apply(next: EditPlan, before: EditPlan) {
        plan = next
        committed = next
        version++
        // A selection that no longer exists is dropped.
        when (val s = selection) {
            is Selection.Clip -> if (s.index !in next.segments.indices) selection = null
            is Selection.Sound -> if (next.audioClips.none { it.id == s.id }) selection = null
            is Selection.Layer -> if (next.layers.none { it.id == s.id }) selection = null
            Selection.Title -> if (next.hook == null) selection = null
            is Selection.Photo -> if (s.index !in next.overlays.indices || next.overlays.size != before.overlays.size) selection = null
            is Selection.Caption -> if (next.captions == null || next.words.getOrNull(s.word)?.cut != null || next.words.size != before.words.size) selection = null
            is Selection.Cue -> if (s.index !in next.sfx.indices || next.sfx.size != before.sfx.size) selection = null
            Selection.Music -> if (next.music == null) selection = null
            null -> {}
        }
        time = time.coerceIn(0.0, next.duration)
        if (soundChanged(before, next)) remix()
        save()
    }

    private fun soundChanged(a: EditPlan, b: EditPlan) =
        a.segments != b.segments || a.audioClips != b.audioClips || a.music != b.music || a.sfx != b.sfx

    private fun remix() {
        bedJob?.cancel()
        mixing = true
        bedJob = scope.launch {
            delay(250) // let quick taps settle into one mix
            val target = committed
            val mixed = withContext(Dispatchers.Default) { runCatching { bedRenderer.render(target, dir) }.getOrNull() }
            if (mixed != null && committed === target) {
                bed = mixed.bed
                mixing = false
                save()
            } else if (committed === target) {
                mixing = false
            }
        }
    }

    fun save() {
        scope.launch(Dispatchers.IO) {
            saveLock.withLock { projects.save(committed.copy(bed = bed), projectId) }
        }
    }

    /** The plan exactly as export should see it. */
    fun planForExport(): EditPlan = committed.copy(bed = bed)

    fun markExported() = projects.markExported(projectId)

    fun rename(name: String) {
        val next = committed.copy(name = name.trim())
        history.push(next)
        apply(next, committed)
    }

    fun newSoundId(): String = "a${System.currentTimeMillis()}"

    fun newLayerId(): String = "l${System.currentTimeMillis()}"

    /** What Edi is saying right now (a short reaction), or null. */
    var ediLine by mutableStateOf<String?>(null)
        private set
    private var ediJob: Job? = null

    /** Edi reacts for a few seconds. */
    fun edi(line: String, seconds: Long = 3) {
        ediLine = line
        ediJob?.cancel()
        ediJob = scope.launch {
            delay(seconds * 1000)
            ediLine = null
        }
    }

    /** A slow job (captions, pauses…) in progress: what it's doing and how far. */
    var busy by mutableStateOf<Pair<String, Float>?>(null)

    /** Runs [work] off the main thread with a progress card, then commits its result. */
    fun runJob(title: String, onError: (String) -> Unit, work: ((Float, String) -> Unit) -> EditPlan, then: (EditPlan) -> Unit = {}) {
        if (busy != null) return
        busy = title to 0f
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { work { p, line -> busy = line to p } }
            }
            busy = null
            result.onSuccess { next ->
                commit(next)
                then(next)
            }.onFailure { onError(it.message ?: "Something went wrong.") }
        }
    }
}
