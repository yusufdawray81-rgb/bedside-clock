package com.dawray.edity.edit

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dawray.edity.ai.Gemini
import com.dawray.edity.data.ApiKey
import com.dawray.edity.data.EdiLines
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.presetById
import com.dawray.edity.extras.Extras
import com.dawray.edity.look.LookBuilder
import com.dawray.edity.render.FaceFinder
import com.dawray.edity.plan.CleanCut
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Word
import com.dawray.edity.transcribe.AudioDecoder
import com.dawray.edity.transcribe.ModelStore
import com.dawray.edity.transcribe.Transcriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The steps shown on the Editing screen, in order. */
enum class Step(val label: String) {
    Model("Getting my ears ready"),
    Merge("Lining up your clips"),
    Transcribe("Listening to every word"),
    Cut("Cutting pauses, ums and retakes"),
    Look("Adding captions, title and zooms"),
    Extras("Adding music, photos and sound effects"),
    Save("Saving the edit"),
}

sealed interface EditState {
    data object Idle : EditState
    data class Running(val step: Step, val detail: String, val progress: Float) : EditState
    data class Done(val projectId: String) : EditState
    data class Failed(val message: String) : EditState
}

/**
 * Runs the Phase 2 pipeline on the phone: merge -> transcribe -> clean cut -> save.
 * Lives in an activity-wide ViewModel so it keeps going if the screen rotates.
 */
class EditJob(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow<EditState>(EditState.Idle)
    val state: StateFlow<EditState> = _state
    private var job: Job? = null

    fun start(clips: List<String>, styleId: String) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _state.value = try {
                EditState.Done(withContext(Dispatchers.Default) { run(clips, styleId) })
            } catch (e: Exception) {
                EditState.Failed(e.message ?: "Something went wrong.")
            }
        }
    }

    fun reset() {
        if (job?.isActive != true) _state.value = EditState.Idle
    }

    private fun report(step: Step, progress: Float, detail: String = EdiLines.progressJoke(step.ordinal)) {
        _state.value = EditState.Running(step, detail, progress)
    }

    private fun run(clips: List<String>, styleId: String): String {
        val ctx = getApplication<Application>()
        val models = ModelStore(ctx)
        val needsDownload = !models.isReady
        if (needsDownload) {
            report(Step.Model, 0f, "First edit only: downloading my speech model (about 57 MB).")
            try {
                models.ensure { p -> report(Step.Model, p * 0.25f, "Downloading my speech model: ${(p * 100).toInt()}%") }
            } catch (e: Exception) {
                throw IllegalStateException(
                    "I need internet once to download my speech model. Connect to Wi-Fi and try again. (${e.message})",
                )
            }
        }
        val base = if (needsDownload) 0.25f else 0f

        report(Step.Merge, base)
        val sources = clips.mapIndexed { i, uri -> Source("c${i + 1}", uri, durationOf(Uri.parse(uri))) }

        val words = mutableListOf<Word>()
        val audio = mutableMapOf<String, FloatArray>()
        val transcriber = try {
            Transcriber(models.file.path)
        } catch (e: IllegalStateException) {
            models.delete()
            throw e
        }
        transcriber.use { whisper ->
            sources.forEachIndexed { i, source ->
                val share = (0.8f - base) / sources.size
                report(Step.Transcribe, base + share * i, "Listening to clip ${i + 1} of ${sources.size}…")
                val samples = AudioDecoder.decode(ctx, Uri.parse(source.uri))
                audio[source.id] = samples
                words += whisper.words(source.id, samples)
            }
        }

        report(Step.Cut, 0.8f)
        val cut = CleanCut.plan(styleId, sources, words)

        report(Step.Look, 0.82f, "Finding your face so nothing covers it…")
        val faces = sources.associate { it.id to FaceFinder.find(ctx, Uri.parse(it.uri), it.duration) }
        val key = SettingsStore(ctx).key(ApiKey.Gemini)
        val aiHook = if (key.isBlank()) null else {
            report(Step.Look, 0.84f, "Asking Gemini for a scroll-stopping title…")
            // Offline or rate-limited: fall back to the opening words.
            runCatching { Gemini(key).hookTitle(LookBuilder.transcript(cut)) }.getOrNull()
        }
        val style = presetById(styleId)
        val looked = LookBuilder.apply(cut, style, audio, faces, aiHook)

        val projects = Projects(ctx)
        val id = projects.newId()
        val dir = projects.dir(id)
        val plan = Extras(ctx, settings = SettingsStore(ctx), report = { p, line -> report(Step.Extras, p, line) })
            .add(looked, style, faces, dir, seed = id.toLong())
        report(Step.Save, 0.98f)
        return projects.save(plan, id)
    }

    private fun durationOf(uri: Uri): Double {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(getApplication(), uri)
            (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
        } finally {
            r.release()
        }
    }
}
