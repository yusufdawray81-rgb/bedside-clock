package com.dawray.edity.edit

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.dawray.edity.audio.VoiceCleaner
import com.dawray.edity.data.EdiLines
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.presetById
import com.dawray.edity.ai.Brain
import com.dawray.edity.ai.ClipFinder
import com.dawray.edity.ai.Prompts
import com.dawray.edity.extras.PhotoPick
import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.Captions
import com.dawray.edity.style.StyleApply
import com.dawray.edity.style.StyleProfile
import com.dawray.edity.style.StyleStore
import com.dawray.edity.extras.Extras
import com.dawray.edity.look.LookBuilder
import com.dawray.edity.look.Layout
import com.dawray.edity.plan.Reframe
import com.dawray.edity.render.FaceFinder
import com.dawray.edity.plan.CleanCut
import com.dawray.edity.plan.Kind
import com.dawray.edity.plan.MontageCut
import com.dawray.edity.plan.VideoKind
import com.dawray.edity.extras.TrackInfo
import com.dawray.edity.plan.Source
import com.dawray.edity.plan.Speech
import com.dawray.edity.plan.Tidy
import com.dawray.edity.plan.Word
import com.dawray.edity.transcribe.AudioDecoder
import com.dawray.edity.transcribe.ModelStore
import com.dawray.edity.transcribe.Transcriber
import kotlinx.coroutines.CoroutineScope
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The steps shown on the Editing screen, in order. */
enum class Step(val label: String) {
    Model("Getting my ears ready"),
    Style("Studying your reference videos"),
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
    /** [count] is how many projects were made (clip finding makes several). */
    data class Done(val projectId: String, val count: Int = 1) : EditState
    data class Failed(val message: String) : EditState
}

/**
 * Runs the Phase 2 pipeline on the phone: merge -> transcribe -> clean cut -> save.
 * The work belongs to the app, not the screen, and [KeepGoing] holds the phone awake
 * for it, so an edit carries on while you use other apps.
 */
class EditJob(app: Application) : AndroidViewModel(app) {
    val state: StateFlow<EditState> = _state

    /** The owner's answers to the quick questions, for the edit that's running. */
    private var answers = com.dawray.edity.style.EditAnswers()

    /** [kind] null works out whether it's talking to camera, a voiceover or a montage. */
    fun start(clips: List<String>, styleId: String, kind: Kind? = null, answers: com.dawray.edity.style.EditAnswers = com.dawray.edity.style.EditAnswers()) {
        if (job?.isActive == true) return
        this.answers = answers
        launch { EditState.Done(run(clips, styleId, kind)) }
    }

    fun reset() {
        if (job?.isActive != true) _state.value = EditState.Idle
    }

    private fun report(step: Step, progress: Float, detail: String = EdiLines.progressJoke(step.ordinal)) {
        // Stopped: the next step is where it ends.
        if (job?.isActive == false) throw kotlinx.coroutines.CancellationException("Stopped")
        _state.value = EditState.Running(step, detail, progress)
        KeepGoing.update(getApplication(), progress, detail)
    }

    private companion object {
        /** Shared by the whole app, so closing the screen or the activity doesn't end an edit. */
        val _state = MutableStateFlow<EditState>(EditState.Idle)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var job: Job? = null
    }

    /** Gives up on the edit that's running. */
    fun stop() {
        runCatching { com.dawray.edity.transcribe.WhisperLib.stop(true) }
        job?.cancel()
        _state.value = EditState.Idle
        KeepGoing.stop(getApplication())
    }

    private fun launch(work: suspend () -> EditState) {
        val app = getApplication<Application>()
        val before = job
        _state.value = EditState.Running(Step.entries.first(), EdiLines.progressJoke(0), 0f)
        KeepGoing.start(app, "Editing your video")
        job = scope.launch {
            // One you just stopped may need a moment to let go of the speech model.
            before?.join()
            val end = try {
                com.dawray.edity.transcribe.WhisperLib.stop(false)
                withContext(Dispatchers.Default) { work() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                EditState.Failed(e.message ?: "Something went wrong.")
            }
            if (!isActive) return@launch
            _state.value = end
            KeepGoing.finish(app, if (end is EditState.Failed) "That edit didn't work" else "Your edit is ready", if (end is EditState.Failed) end.message else "Tap to have a look.")
        }
    }

    /** Finds the best [count] short clips in one long video and edits each one in your style. */
    fun startClips(video: String, count: Int = 3, answers: com.dawray.edity.style.EditAnswers = com.dawray.edity.style.EditAnswers()) {
        if (job?.isActive == true) return
        this.answers = answers
        launch { runClips(video, count) }
    }

    /** What every edit needs first: the speech model, your style, and every word heard. */
    private class Prepared(
        val sources: List<Source>,
        val words: List<Word>,
        val audio: Map<String, FloatArray>,
        /** How loud each 10 ms of each source is, for cutting exactly where the voice stops. */
        val levels: Map<String, DoubleArray>,
        val profile: StyleProfile?,
        val styles: StyleStore,
        val brain: Brain,
    ) {
        /** Where the face is in each source, found once and shared by every clip. */
        var faces: Map<String, com.dawray.edity.look.FaceInfo?>? = null
        /** Each clip's voice with the noise taken out, made once and shared the same way. */
        var voices: Map<String, VoiceCleaner.Cleaned>? = null
        /** The project folder the cleaned sound was written to. */
        var voicesIn: File? = null
    }

    /**
     * Takes the noise out from behind the voice in every clip with talking.
     * Clips over ten minutes keep the lighter clean-up, which needs no waiting.
     */
    private fun voicesOf(prep: Prepared, dir: File, quiet: Boolean, at: Float): Map<String, VoiceCleaner.Cleaned> =
        prep.voices ?: run {
            val spoken = prep.words.mapTo(HashSet()) { it.src }
            val cleaner = VoiceCleaner(getApplication())
            prep.sources.filter { it.id in spoken && it.duration <= 600 }.mapNotNull { s ->
                cleaner.clean(s, dir) { p -> if (!quiet) report(Step.Look, at, "Taking the noise out of your voice: ${(p * 100).toInt()}%") }?.let { s.id to it }
            }.toMap()
        }.also { prep.voices = it; prep.voicesIn = dir }

    private fun prepare(clips: List<String>, transcribeTo: Float): Prepared {
        val ctx = getApplication<Application>()
        val models = ModelStore(ctx)
        val needsDownload = !models.isReady
        if (needsDownload) {
            report(Step.Model, 0f, "Downloading my speech model (${models.sizeLabel}, only once).")
            try {
                models.ensure { p -> report(Step.Model, p * 0.25f, "Downloading my speech model: ${(p * 100).toInt()}%") }
            } catch (e: Exception) {
                throw IllegalStateException(
                    "I need internet once to download my speech model. Connect to Wi-Fi and try again. (${e.message})",
                )
            }
        }
        var base = if (needsDownload) 0.25f else 0f

        // Your style: study any new reference videos first.
        val styles = StyleStore(ctx)
        val learnedNow = if (styles.needsLearning()) {
            val from = base
            base += 0.2f
            runCatching { styles.learn { p, line -> report(Step.Style, from + p * 0.2f, line) } }.getOrNull()
        } else {
            null
        }
        // The quick answers nudge the style for this edit only.
        val profile: StyleProfile? = (learnedNow ?: styles.load())?.takeIf { it.learned }?.let(answers::apply)

        report(Step.Merge, base)
        val sources = clips.mapIndexed { i, uri -> Source("c${i + 1}", uri, durationOf(Uri.parse(uri))) }
        require(sources.any { it.duration > 0.0 }) { "I couldn't open that video." }

        val spellings = SettingsStore(ctx).prefs.spellings
        val words = mutableListOf<Word>()
        val levels = mutableMapOf<String, DoubleArray>()
        val audio = mutableMapOf<String, FloatArray>()
        val transcriber = try {
            Transcriber(models.file.path, models.beam, spellings)
        } catch (e: IllegalStateException) {
            models.delete()
            throw e
        }
        transcriber.use { whisper ->
            sources.forEachIndexed { i, source ->
                val share = (transcribeTo - base) / sources.size
                report(Step.Transcribe, base + share * i, if (sources.size == 1) "Listening to every word…" else "Listening to clip ${i + 1} of ${sources.size}…")
                val samples = AudioDecoder.decode(ctx, Uri.parse(source.uri))
                audio[source.id] = samples
                levels[source.id] = Speech.levels(samples, 16_000)
                val line = if (sources.size == 1) "Listening to every word…" else "Listening to clip ${i + 1} of ${sources.size}…"
                val heard = whisper.words(source.id, samples) { p -> report(Step.Transcribe, base + share * (i + 0.85f * p), line) }
                val full = whisper.fillGaps(source.id, samples, heard) {
                    report(Step.Transcribe, base + share * (i + 0.85f), "Checking a part you said twice…")
                }
                words += Tidy.words(full, spellings)
            }
        }
        return Prepared(sources, words, audio, levels, profile, styles, Brain(ctx))
    }

    /** Where the face is in each source, found once and shared by every clip. */
    private fun facesOf(prep: Prepared): Map<String, com.dawray.edity.look.FaceInfo?> =
        prep.faces ?: prep.sources.associate { it.id to FaceFinder.find(getApplication(), Uri.parse(it.uri), it.duration) }.also { prep.faces = it }

    /** Talking to camera, a voiceover or a montage: what was heard, and whether a face is on screen. */
    private fun kindOf(prep: Prepared, forced: Kind?): VideoKind.Verdict {
        if (forced != null) return VideoKind.Verdict(forced, "You asked me to edit it as ${forced.label}.")
        report(Step.Cut, 0.76f, "Watching your clips to see what kind of video this is…")
        val faces = facesOf(prep)
        return VideoKind.detect(prep.sources.map { VideoKind.Clip(it.id, it.duration, faces[it.id]?.box?.height) }, prep.words)
    }

    private fun run(clips: List<String>, styleId: String, forced: Kind?): String {
        val prep = prepare(clips, 0.75f)
        try {
            val kind = kindOf(prep, forced)
            val cutStyle = if (prep.profile != null) StyleProfile.ID else styleId
            if (kind.kind == Kind.Montage) {
                // Pick the song first, so every piece can be a whole number of its beats.
                report(Step.Cut, 0.8f, "Listening to your music for the beat…")
                val style = prep.profile?.preset() ?: presetById(styleId)
                val ctx = getApplication<Application>()
                val track = runCatching {
                    Extras(ctx, SettingsStore(ctx), report = { _, line -> report(Step.Cut, 0.8f, line) }).pickTrack(style, System.currentTimeMillis())
                }.getOrNull()
                report(Step.Cut, 0.82f, "Cutting your clips to the beat…")
                val segments = MontageCut.segments(
                    prep.sources,
                    MontageCut.Settings(
                        beat = track?.bpm?.takeIf { it > 0 }?.let { 60.0 / it } ?: 0.0,
                        pace = prep.profile?.middleShot?.coerceIn(1.2, 3.2) ?: 2.0,
                    ),
                )
                val cut = com.dawray.edity.plan.EditPlan(styleId = cutStyle, sources = prep.sources, segments = segments)
                return finish(prep, cut, styleId, 0.84f, 0.98f, kind = kind, track = track)
            }
            report(Step.Cut, 0.8f)
            val cut = CleanCut.plan(cutStyle, prep.sources, prep.words, CleanCut.pace(answers.silence(prep.profile?.maxSilence ?: 0.4)), prep.levels)
            // Clips with no talking are b-roll: keep their best few seconds, not the whole thing.
            val trimmed = cut.copy(segments = MontageCut.trimBroll(cut.segments, prep.sources, VideoKind.silentSources(prep.sources, cut.words)))
            return finish(prep, trimmed, styleId, 0.82f, 0.98f, kind = kind)
        } finally {
            prep.brain.close()
        }
    }

    private fun runClips(video: String, count: Int): EditState {
        val prep = prepare(listOf(video), 0.6f)
        report(Step.Cut, 0.6f, "Hunting for your best moments…")
        val marked = CleanCut.markRetakes(prep.sources, CleanCut.markFillers(prep.words), CleanCut.Settings())
        val found = ClipFinder.find(prep.sources, marked, count)
        if (found.isEmpty()) {
            throw IllegalStateException("I couldn't find a 20 to 60 second moment with talking in it. Clip finding works best on videos over 2 minutes.")
        }
        val ids = mutableListOf<String>()
        // Clips always have talking in them: to camera, or a voice over other footage.
        val kind = kindOf(prep, null).let { if (it.kind == Kind.Montage) VideoKind.Verdict(Kind.Talking, "") else it }
        try {
            found.forEachIndexed { i, clip ->
                val from = 0.62f + 0.36f * i / found.size
                val to = 0.62f + 0.36f * (i + 1) / found.size
                report(Step.Look, from, "Editing clip ${i + 1} of ${found.size}…")
                val inside = prep.words.filter { it.src == clip.src && it.t >= clip.from - 1e-6 && it.end <= clip.to + 1e-6 }
                val cut = CleanCut.plan(
                    if (prep.profile != null) StyleProfile.ID else presetDefault,
                    prep.sources,
                    inside,
                    CleanCut.pace(answers.silence(prep.profile?.maxSilence ?: 0.4)),
                    prep.levels,
                )
                val name = "Clip ${i + 1}: " + clip.opening.split(" ").take(6).joinToString(" ").trimEnd(',', '.', '?', '!')
                ids += finish(prep, cut.copy(name = name), presetDefault, from, to, quiet = true, kind = kind)
            }
        } finally {
            prep.brain.close()
        }
        return EditState.Done(ids.first(), ids.size)
    }

    private val presetDefault: String get() = com.dawray.edity.data.StylePresets.first().id

    /** Captions, title, zooms, photos and sound on a cut plan, then saves it. Returns the project id. */
    private fun finish(
        prep: Prepared,
        cut: com.dawray.edity.plan.EditPlan,
        styleId: String,
        from: Float,
        to: Float,
        quiet: Boolean = false,
        kind: VideoKind.Verdict = VideoKind.Verdict(Kind.Talking, ""),
        track: TrackInfo? = null,
    ): String {
        val ctx = getApplication<Application>()
        val profile = prep.profile
        val brain = prep.brain
        val sources = prep.sources
        fun at(f: Float) = from + (to - from) * f
        if (!quiet) report(Step.Look, at(0f), "Finding your face so nothing covers it…")
        val talking = kind.kind == Kind.Talking
        val montage = kind.kind == Kind.Montage
        val faces = facesOf(prep)
        // Zooms and captions follow the face only when someone is talking to the camera.
        val lookFaces = if (talking) faces else emptyMap()
        // Edi's brain (if downloaded) writes the title; otherwise the opening words. Montages have no words.
        val aiHook = if (brain.isReady && !montage) {
            if (!quiet) report(Step.Look, at(0.1f), "Thinking up a title (this takes a moment on the phone)…")
            brain.ask(Prompts.hook(LookBuilder.transcript(cut), profile), temperature = 0.6f)?.let(Prompts::readHook)
        } else {
            null
        }
        val style = profile?.preset() ?: answers.apply(presetById(styleId))
        // Wide footage in a vertical video: keep the speaker in the middle of the crop.
        val face = faces[sources.first().id]
        val reframe = if (talking && sources.size == 1 && style.aspect == "9:16" && face != null) {
            Layout.cropCenter(face.box.centerX, face.frameW, face.frameH, 1080, 1920)
                ?.let { Reframe(it, face.frameW.toDouble() / face.frameH) }
        } else {
            null
        }
        val (outW, outH) = if (style.aspect == "16:9") 1920 to 1080 else 1080 to 1920
        val eyes = face?.let {
            val b = Layout.toOutput(com.dawray.edity.look.Box(it.eyeX, it.eyeY, it.eyeX, it.eyeY), it.frameW, it.frameH, outW, outH, reframe?.cx ?: 0.5)
            b.left to b.top
        }
        val kinded = cut.copy(reframe = reframe, kind = kind.kind.id, kindWhy = kind.why.ifBlank { null })
        val projects = Projects(ctx)
        val id = projects.newId()
        val dir = projects.dir(id)
        // The cleaned voice lives in the project, next to its photos.
        val voices = if (montage) emptyMap() else voicesOf(prep, dir, quiet, at(0.15f))
        prep.voicesIn?.takeIf { it != dir }?.let { made -> voices.values.forEach { File(made, it.file).copyTo(File(dir, it.file), overwrite = true) } }
        val heard = kinded.copy(sources = kinded.sources.map { it.copy(voice = voices[it.id]?.file) })
        var looked = LookBuilder.apply(heard, style, prep.audio + voices.mapValues { it.value.samples }, lookFaces, aiHook)
        // Nothing left to gate: turning the gaps down on top would only make the voice pump.
        if (voices.isNotEmpty() && heard.words.all { it.src in voices }) looked = looked.copy(audio = looked.audio?.copy(denoise = false))
        if (profile != null) {
            val anchor = if (talking) eyes else null
            val shown = face?.let { Layout.toOutput(it.box, it.frameW, it.frameH, outW, outH, reframe?.cx ?: 0.5) }?.takeIf { talking }
            val follow = if (anchor != null && profile.framing != null) {
                if (!quiet) report(Step.Look, at(0.2f), "Keeping your eyes level from shot to shot…")
                followEyes(looked, sources, faces, outW, outH, reframe?.cx ?: 0.5)
            } else {
                null
            }
            looked = StyleApply.apply(looked, profile, anchor, shown, follow)
        } else if (!answers.isDefault) {
            // No learned style yet: the answers still change caption size and the title.
            looked = looked.copy(
                captions = looked.captions?.let { c -> c.copy(look = answers.caption(c.look ?: com.dawray.edity.look.CaptionStyles.toLook(com.dawray.edity.look.CaptionStyles.byId(c.preset)))) },
                hook = if (answers.title == -1) null else looked.hook,
            )
        }
        // A montage is all pictures and beat: no title or punch-ins.
        if (montage) looked = looked.copy(hook = null, zooms = emptyList())
        // No learned style yet: Edi picks transitions from the free preset library to fit the pace.
        // (A learned style decides its own transitions, copied from the owner's videos; montages cut on the beat.)
        if (profile == null && !montage) looked = com.dawray.edity.presets.AutoPresets.apply(looked, com.dawray.edity.presets.AutoPresets.energyFromPace(style.zoomEvery))

        val picker: ((List<com.dawray.edity.look.TimedWord>, Int) -> List<PhotoPick>?)? = if (brain.isReady && !montage) {
            { words, count ->
                if (!quiet) report(Step.Extras, at(0.3f), "Choosing photo moments…")
                brain.ask(Prompts.photos(words, count, profile?.pictures?.labels.orEmpty()))?.let(Prompts::readPhotos)?.mapNotNull { (word, search) ->
                    val key = word.lowercase().filter { it.isLetterOrDigit() }
                    words.firstOrNull { it.text.lowercase().filter { c -> c.isLetterOrDigit() } == key }?.let { PhotoPick(it, search) }
                }?.takeIf { it.isNotEmpty() }
            }
        } else {
            null
        }
        val extras = Extras(ctx, settings = SettingsStore(ctx), report = { p, line -> report(Step.Extras, at(0.3f + 0.6f * p.coerceIn(0f, 1f)), line) })
            .add(
                looked, style, lookFaces, dir, seed = id.toLong(),
                music = montage || (profile?.music ?: true),
                picker = picker,
                pictureStyle = profile?.pictures,
                sfxStyle = profile?.sfx,
                cutaways = kind.kind == Kind.Voiceover,
                picked = track,
            )
        // Montage: the song leads, the clips' own sound sits under it.
        val plan = if (montage && extras.music != null) extras.copy(videoVolume = 0.35) else extras
        report(Step.Save, at(0.95f))
        // Named after its title, so it's easy to find in Projects.
        val named = if (plan.name.isNotBlank()) plan else plan.copy(name = plan.hook?.text ?: com.dawray.edity.look.TitleWriter.write(Timeline(plan).words(), aiHook)?.first.orEmpty())
        val saved = projects.save(named, id)
        prep.styles.rememberAiEdit(dir, plan)
        // Ids are the time in ms: make sure the next project can't get the same one.
        Thread.sleep(2)
        return saved
    }

    /** The eyes through the finished video, looked for about every half second: people shift between takes. */
    private fun followEyes(
        plan: com.dawray.edity.plan.EditPlan,
        sources: List<Source>,
        faces: Map<String, com.dawray.edity.look.FaceInfo?>,
        outW: Int,
        outH: Int,
        cx: Double,
    ): ((Double, Double) -> Pair<Double, Double>?) {
        val every = maxOf(0.55, plan.duration / 70)
        val wanted = plan.segments.flatMap { s ->
            val n = Math.ceil((s.out - s.`in`) / every).toInt().coerceAtLeast(1)
            (0 until n).map { k -> s.src to s.`in` + (s.out - s.`in`) * (k + 0.5) / n }
        }
        val timeline = Timeline(plan)
        val seen = wanted.groupBy({ it.first }, { it.second }).flatMap { (src, times) ->
            val f = faces[src] ?: return@flatMap emptyList()
            val uri = sources.first { it.id == src }.uri
            FaceFinder.eyes(getApplication(), Uri.parse(uri), times.sorted()).mapNotNull { (t, e) ->
                val o = Layout.toOutput(com.dawray.edity.look.Box(e.first, e.second, e.first, e.second), f.frameW, f.frameH, outW, outH, cx)
                timeline.toOutput(src, t)?.let { it to (o.left to o.top) }
            }
        }
        return { from, to ->
            val here = seen.filter { it.first >= from - 0.05 && it.first <= to + 0.05 }.map { it.second }
            if (here.isEmpty()) null
            else here.map { it.first }.sorted()[here.size / 2] to here.map { it.second }.sorted()[here.size / 2]
        }
    }

    private fun durationOf(uri: Uri): Double = Projects.durationOf(getApplication(), uri)
}
