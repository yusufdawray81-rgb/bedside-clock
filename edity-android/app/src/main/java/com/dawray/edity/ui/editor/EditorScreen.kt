package com.dawray.edity.ui.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.ui.text.style.TextAlign
import com.dawray.edity.ui.theme.EditySpace
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Filter
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.dawray.edity.data.Format
import com.dawray.edity.edit.Projects
import com.dawray.edity.edit.PhotoOps
import com.dawray.edity.edit.TimelineOps
import com.dawray.edity.edit.TitleOps
import com.dawray.edity.edit.previewSource
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.Source
import com.dawray.edity.render.OverlayPainter
import com.dawray.edity.render.LooksPainter
import com.dawray.edity.presets.TransitionMath
import com.dawray.edity.render.LayerPainter
import com.dawray.edity.render.LiveGradeEffect
import com.dawray.edity.look.ColorGrade
import com.dawray.edity.plan.Captions
import com.dawray.edity.plan.Layer
import com.dawray.edity.ai.Brain
import com.dawray.edity.ai.EdiActions
import com.dawray.edity.ai.EdiCommands
import com.dawray.edity.ai.Prompts
import com.dawray.edity.look.LookBuilder
import com.dawray.edity.style.StyleStore
import com.dawray.edity.edit.EditTools
import androidx.media3.common.Effect
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** The editor: preview on top, timeline in the middle, tools along the bottom. */
@OptIn(UnstableApi::class)
@Composable
fun EditorScreen(projectId: String, onClose: () -> Unit, clipsMade: Int = 0) {
    val context = LocalContext.current
    val initial = remember(projectId) { Projects(context).load(projectId)?.plan }
    if (initial == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val scope = rememberCoroutineScope()
    val state = remember(projectId) { EditorState(context, projectId, initial, scope) }
    val cache = remember(projectId) { MediaCache(context) }
    DisposableEffect(cache) { onDispose { CoroutineScope(Dispatchers.IO).launch { cache.release() } } }
    val snackbar = remember { SnackbarHostState() }
    // Edi's brain takes a lot of memory: let it go when leaving the editor.
    DisposableEffect(Unit) { onDispose { Brain(context).close() } }

    fun say(line: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(line) } }

    // ---- Players: the clips, and the sound mix next to them ----
    val player = remember(projectId) {
        com.dawray.edity.render.SharedDisplay.install()
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    // 2000s are about reaching the file; the rest are about playing it.
                    say(if (error.errorCode in 2000..2999) "I couldn't open a clip. Was it moved or deleted?" else "Your phone couldn't play a clip. If it was filmed in HDR, try one filmed with HDR off.")
                }
            })
        }
    }
    val bedPlayer = remember(projectId) { ExoPlayer.Builder(context).build() }
    DisposableEffect(player) {
        onDispose {
            player.release()
            bedPlayer.release()
        }
    }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) player.pause()
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    val committed = state.committed
    // Rebuild the clip list when the cut changes, staying at the same moment.
    LaunchedEffect(committed.segments, committed.sources) {
        val pos = TimelineOps.positionAt(committed, state.time)
        player.setMediaSources(committed.segments.indices.map { previewSource(context, committed, it, state.dir) }, pos.index, (TimelineOps.sourceTime(committed, pos) * 1000).toLong())
        player.prepare()
    }
    // Leaving the app stops the video, and coming back draws the paused picture again.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) player.pause()
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START) player.redraw()
        }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }
    val liveGrade = remember(projectId) { LiveGradeEffect().also { player.setVideoEffects(listOf<Effect>(it)) } }
    LaunchedEffect(state.plan.grade) {
        liveGrade.matrix = ColorGrade.columnMajor(state.plan.grade)
        // Paused: show the new colour on the current frame.
        if (!player.isPlaying) player.seekTo(player.currentMediaItemIndex, player.currentPosition)
    }
    // The preview is as loud as the finished video, so what you check is what you post.
    DisposableEffect(player, committed.audio?.gainDb) {
        val boost = committed.audio?.gainDb?.takeIf { it > 0.5 }?.let { db ->
            runCatching { android.media.audiofx.LoudnessEnhancer(player.audioSessionId).apply { setTargetGain((db * 100).toInt().coerceAtMost(2_400)); enabled = true } }.getOrNull()
        }
        onDispose { boost?.release() }
    }
    LaunchedEffect(committed.videoVolume) { player.volume = committed.videoVolume.toFloat().coerceIn(0f, 1f) }
    LaunchedEffect(state.bed) {
        val f = state.bed?.let { File(state.dir, it) }?.takeIf { it.isFile }
        if (f == null) bedPlayer.clearMediaItems() else {
            bedPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
            bedPlayer.prepare()
            bedPlayer.seekTo((state.time * 1000).toLong())
        }
    }

    // ---- Timeline scroll <-> playhead ----
    val density = LocalDensity.current
    var pps by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
    val scroll = rememberScrollState()
    // The speed of the clip that's playing.
    fun playSpeed() = state.committed.segments.getOrNull(player.currentMediaItemIndex)?.speed ?: 1.0
    LaunchedEffect(player) {
        while (true) {
            withFrameMillis { }
            if (player.isPlaying) {
                val starts = TimelineOps.starts(state.committed)
                state.time = (starts.getOrNull(player.currentMediaItemIndex) ?: 0.0) + player.currentPosition / 1000.0 / playSpeed()
                if (player.playbackParameters.speed != playSpeed().toFloat()) player.setPlaybackSpeed(playSpeed().toFloat())
                scroll.scrollTo((state.time * pps).roundToInt())
                if (bedPlayer.mediaItemCount > 0) {
                    if (!bedPlayer.playWhenReady) bedPlayer.play()
                    if (abs(bedPlayer.currentPosition / 1000.0 - state.time) > 0.12) bedPlayer.seekTo((state.time * 1000).toLong())
                }
            } else if (bedPlayer.playWhenReady) {
                bedPlayer.pause()
            }
        }
    }
    LaunchedEffect(scroll, pps) {
        snapshotFlow { scroll.value }.collect { v ->
            if (!player.isPlaying) {
                val t = (v / pps).toDouble().coerceIn(0.0, state.committed.duration)
                if (abs(t - state.time) > 0.01 || player.playbackState == Player.STATE_IDLE) {
                    state.time = t
                    val pos = TimelineOps.positionAt(state.committed, t)
                    player.seekTo(pos.index, (TimelineOps.sourceTime(state.committed, pos) * 1000).toLong())
                    if (bedPlayer.mediaItemCount > 0) bedPlayer.seekTo((t * 1000).toLong())
                }
            }
        }
    }
    LaunchedEffect(pps) { scroll.scrollTo((state.time * pps).roundToInt()) }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else {
            if (state.time >= state.committed.duration - 0.05) {
                state.time = 0.0
                player.seekTo(0, 0)
            }
            player.setPlaybackSpeed(playSpeed().toFloat())
            player.play()
        }
    }

    // ---- Pickers ----
    val addClips = com.dawray.edity.ui.components.rememberVideoPicker { uris ->
        scope.launch {
            val sources = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val d = Projects.durationOf(context, uri)
                    if (d > 0) Source("new", uri.toString(), d) else null
                }
            }
            if (sources.isEmpty()) say("I couldn't open those clips.") else {
                state.commit(TimelineOps.addSources(state.committed, sources))
                say(if (sources.size == 1) "Clip added at the end." else "${sources.size} clips added at the end.")
            }
        }
    }
    val addAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val clip = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val d = Projects.durationOf(context, uri)
                if (d <= 0) null else {
                    val start = state.time
                    val room = (state.committed.duration - start).coerceAtLeast(TimelineOps.MIN_LENGTH)
                    AudioClip(
                        id = state.newSoundId(),
                        uri = uri.toString(),
                        name = displayName(context, uri),
                        start = start,
                        `in` = 0.0,
                        out = minOf(d, room),
                        fileDuration = d,
                    )
                }
            }
            if (clip == null) say("I couldn't open that sound.") else {
                state.commit(TimelineOps.addAudio(state.committed, clip))
                state.selection = Selection.Sound(clip.id)
            }
        }
    }

    LaunchedEffect(projectId) {
        if (clipsMade > 1) {
            state.edi("I made $clipsMade clips. This is the strongest one; the others are in Projects.", 7)
        } else if (clipsMade == 1 && initial.kind != com.dawray.edity.plan.Kind.Talking.id && initial.kindWhy != null) {
            // Just edited with AI as a voiceover or montage: say so, so it's not a surprise.
            state.edi(if (initial.kind == com.dawray.edity.plan.Kind.Montage.id) "I edited this as a montage, cut to the beat. Tap Why? to see why." else "I edited this as a voiceover: pictures over your voice. Tap Why? to see why.", 7)
        }
    }
    var fullscreen by remember { mutableStateOf(false) }
    // A fresh AI edit opens on the quick check: read it, fix it, save it.
    var checking by androidx.compose.runtime.saveable.rememberSaveable(projectId) { mutableStateOf(clipsMade > 0) }
    var unsure by remember { mutableStateOf<Pair<String, List<EdiCommands.Kind>>?>(null) }
    var cutoutNext by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var volumeFor by remember { mutableStateOf<VolumeTarget?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    /** The caption being retyped: the place of its first word in plan.words. */
    var phrase by remember { mutableStateOf<Int?>(null) }
    var voiceStart by remember { mutableStateOf(0.0) }
    val tools = remember { EditTools(context) }

    /** New layers start at the playhead and show for 3 seconds (or to the end). */
    fun addLayer(layer: Layer) {
        val start = state.time.coerceAtMost((state.committed.duration - 0.5).coerceAtLeast(0.0))
        val end = minOf(start + 3.0, state.committed.duration).coerceAtLeast(start + TimelineOps.MIN_LENGTH)
        val placed = layer.copy(start = start, end = end)
        state.commit(TimelineOps.addLayer(state.committed, placed))
        state.selection = Selection.Layer(placed.id)
        state.edi("Drag it on the video to move it. Pinch to resize.", 4)
    }

    suspend fun addSoundFile(f: java.io.File, name: String, at: Double = state.time) {
        val d = withContext(Dispatchers.IO) { Projects.durationOf(context, Uri.fromFile(f)) }
        if (d <= 0) { say("That sound didn't save."); return }
        val clip = AudioClip(id = state.newSoundId(), uri = Uri.fromFile(f).toString(), name = name, start = at, `in` = 0.0, out = d, fileDuration = d)
        state.commit(TimelineOps.addAudio(state.committed, clip))
        state.selection = Selection.Sound(clip.id)
    }

    fun openCaptions() {
        if (state.committed.captions != null && state.committed.words.isNotEmpty()) { sheet = Sheet.Captions; return }
        player.pause()
        state.runJob("Listening to every word…", ::say, { progress ->
            // New captions get the look of the style that's picked in AI editing.
            val profile = StyleStore(context).load()
            tools.captions(state.committed, progress, profile?.let { Captions(look = it.caption, y = it.captionY) })
        }) {
            state.edi("Captions are in. Tap Captions to restyle or fix a word.", 4)
            sheet = Sheet.Captions
        }
    }

    /** Edit by script: listens first if some clips haven't been heard yet. */
    fun openScript() {
        val heard = state.committed.words.map { it.src }.toSet()
        if (state.committed.segments.all { it.src in heard }) { player.pause(); sheet = Sheet.Script; return }
        player.pause()
        state.runJob("Writing down every word…", ::say, { progress ->
            tools.captions(state.committed, progress, turnOn = false)
        }) {
            sheet = Sheet.Script
        }
    }

    fun removePauses() {
        state.runJob("Finding the pauses…", ::say, { _ -> tools.removePauses(state.committed) }) {
            state.edi("Pauses gone. Much snappier.")
        }
    }

    fun cleanSound() {
        state.runJob("Taking the noise out…", ::say, { _ -> tools.cleanSound(state.committed, state.dir) }) {
            state.edi("Voice cleaned and levelled.")
        }
    }

    /** "Ask Edi": a request in your own words, understood by rules or by Edi's on-device brain. */
    fun askEdi(request: String) {
        if (request.isBlank() || state.busy != null) return
        player.pause()
        scope.launch {
            val profile = withContext(Dispatchers.IO) { StyleStore(context).load() }
            val brain = Brain(context)
            var cmd = EdiCommands.byRules(request)
            if (cmd == null && brain.isReady) {
                state.busy = "Thinking about that…" to 0.4f
                cmd = withContext(Dispatchers.Default) { brain.ask(Prompts.command(request), temperature = 0.1f) }?.let(EdiCommands::fromModel)
                state.busy = null
            }
            if (cmd != null && cmd.id == "title" && cmd.value.isBlank() && brain.isReady && state.committed.words.isNotEmpty()) {
                state.busy = "Thinking up a title…" to 0.5f
                val written = withContext(Dispatchers.Default) {
                    brain.ask(Prompts.hook(LookBuilder.transcript(state.committed), profile), temperature = 0.7f)?.let(Prompts::readHook)
                }
                state.busy = null
                cmd = written?.let { cmd!!.copy(value = it) } ?: cmd
            }
            val c = cmd
            if (c == null) {
                // Not sure: ask instead of guessing.
                unsure = request to EdiCommands.suggest(request)
                return@launch
            }
            when (c.id) {
                "captions_on" -> openCaptions()
                "remove_pauses" -> removePauses()
                "script" -> openScript()
                "remove_ums" -> {
                    var found = 0
                    state.runJob("Listening for ums…", ::say, { progress ->
                        val heard = tools.captions(state.committed, progress, turnOn = false)
                        val words = com.dawray.edity.edit.ScriptOps.words(heard)
                        val ums = com.dawray.edity.edit.ScriptOps.fillers(words, heard)
                        found = ums.size
                        com.dawray.edity.edit.ScriptOps.cut(heard, words, ums)
                    }) { state.edi(if (found > 0) "$found um${if (found == 1) "" else "s"} gone. You sound sharp." else "No ums found. Smooth talker.", 4) }
                }
                "clean_sound" -> cleanSound()
                "photos" -> sheet = Sheet.Photos(null)
                "title" -> {
                    val next = if (c.value.isBlank()) null else EdiActions.apply(state.committed, c, profile)
                    if (next != null) {
                        state.commit(next)
                        state.edi("New title: ${next.hook?.text}", 4)
                    } else if (c.value.isBlank()) {
                        sheet = Sheet.Title
                    } else {
                        say("A title needs 3 to 8 words.")
                    }
                }
                else -> {
                    val next = EdiActions.apply(state.committed, c, profile)
                    if (next == null || next == state.committed) {
                        say(if (c.id == "my_style") (if (profile == null) "I haven't studied that video yet. Pick a style in AI editing." else "It already has your style.") else "Nothing to change there.")
                    } else {
                        state.commit(next)
                        state.edi(EdiCommands.kind(c.id)?.says ?: "Done.")
                    }
                }
            }
        }
    }

    fun cutoutLayer(layer: Layer) {
        state.runJob("Cutting you out…", ::say, { _ ->
            val file = tools.cutout(state.dir, layer.file) ?: throw IllegalStateException("I couldn't find a person in that photo. Cutout works on people.")
            TimelineOps.updateLayer(state.committed, layer.id) { it.copy(file = file) }
        }) { state.edi("Background gone.") }
    }

    val photoPicker = com.dawray.edity.ui.components.rememberPhotoPicker { uri ->
        scope.launch {
            val imported = withContext(Dispatchers.IO) { runCatching { tools.importPhoto(state.dir, uri) }.getOrNull() }
            if (imported == null) { say("I couldn't open that photo."); return@launch }
            val (file, aspect) = imported
            val layer = Layer(id = state.newLayerId(), kind = Layer.PHOTO, start = 0.0, end = 0.0, x = 0.5, y = 0.45, scale = 0.6, file = file, aspect = aspect)
            addLayer(layer)
            if (cutoutNext) cutoutLayer(layer.copy(start = state.time))
        }
    }
    /** Puts web photos in: a new group at the playhead, or in place of the one being swapped. */
    fun addWebPhotos(photos: List<com.dawray.edity.extras.StockPhotos.Photo>, query: String, swap: Int?) {
        val before = state.committed
        state.runJob(if (photos.size == 1) "Getting your photo…" else "Getting your photos…", ::say, { progress ->
            val finder = com.dawray.edity.extras.PhotoFinder(context)
            val like = (swap?.let { before.overlays.getOrNull(it) } ?: before.overlays.firstOrNull { it.look == "cluster" })?.box
            val (outW, outH) = if (before.aspect == "16:9") 1920 to 1080 else 1080 to 1920
            val w = ((like?.get(2) ?: 0.21) * outW * 1.5).toInt().coerceIn(120, 1600)
            val h = ((like?.get(3) ?: 0.16) * outH * 1.5).toInt().coerceIn(120, 2400)
            val got = photos.mapIndexedNotNull { i, p ->
                progress(i.toFloat() / photos.size, "Getting photo ${i + 1} of ${photos.size}…")
                runCatching { finder.save(p, query, state.dir, w, h) }.getOrNull()
            }
            if (got.isEmpty()) throw IllegalStateException("That photo wouldn't download. Try another one.")
            if (swap != null) PhotoOps.swap(before, swap, got.first()) else PhotoOps.add(before, got, state.time)
        }) { next ->
            state.selection = Selection.Photo(swap ?: next.overlays.indexOfFirst { o -> before.overlays.none { it.file == o.file } }.coerceAtLeast(0))
            state.edi(if (swap != null) "Swapped." else "In. Drag them on the video to move them.")
        }
    }

    /** Finds photos for everything that's said. [fresh] starts over instead of filling the gaps. */
    fun findPhotos(fresh: Boolean) {
        val old = state.committed
        val from = if (fresh) PhotoOps.groups(old).map { old.overlays[it.first] }.fold(old) { p, o -> PhotoOps.removeGroup(p, p.overlays.indexOf(o)) } else old
        player.pause()
        state.runJob("Listening for things to show…", ::say, { progress -> tools.findPhotos(from, state.dir, progress) }) { next ->
            val n = next.overlays.size - from.overlays.size
            state.edi("$n photos in. Tap one to swap it.", 5)
            next.overlays.firstOrNull()?.let { o -> scope.launch { scroll.scrollTo(((o.t + 0.3) * pps).roundToInt()) } }
        }
    }

    /** Edits what's picked: the words of a text, the title or a caption, or swaps a photo. */
    fun openPicked() {
        when (val sel = state.selection) {
            is Selection.Layer -> state.committed.layers.firstOrNull { it.id == sel.id && it.kind == Layer.TEXT }?.let { sheet = Sheet.Text(it) }
            Selection.Title -> sheet = Sheet.Title
            is Selection.Photo -> sheet = Sheet.Photos(sel.index)
            is Selection.Caption -> phrase = sel.word
            else -> {}
        }
    }

    fun pickPhoto(cutout: Boolean) {
        cutoutNext = cutout
        photoPicker()
    }

    BackHandler(enabled = fullscreen) { fullscreen = false }
    BackHandler(enabled = !fullscreen && state.selection != null) { state.selection = null }

    /** Goes to a moment of the finished video, with the timeline on screen or not. */
    fun goTo(t: Double) {
        player.pause()
        state.time = t.coerceIn(0.0, state.committed.duration)
        val pos = TimelineOps.positionAt(state.committed, state.time)
        player.seekTo(pos.index, (TimelineOps.sourceTime(state.committed, pos) * 1000).toLong())
        if (bedPlayer.mediaItemCount > 0) bedPlayer.seekTo((state.time * 1000).toLong())
        scope.launch { scroll.scrollTo((state.time * pps).roundToInt()) }
    }

    val plan = state.plan
    Box(Modifier.fillMaxSize().background(EdityColors.Navy).then(if (checking && !fullscreen) Modifier else Modifier.safeDrawingPadding())) {
        if (checking && !fullscreen) {
            QuickCheck(
                plan = state.committed,
                dir = state.dir,
                time = { state.time },
                playing = playing,
                canUndo = state.canUndo,
                note = state.ediLine,
                actions = CheckActions(
                    close = onClose,
                    play = ::togglePlay,
                    seek = ::goTo,
                    undo = { player.pause(); state.undo() },
                    commit = { next -> player.pause(); state.commit(next) },
                    fixWord = { i -> phrase = TimelineRows(state.committed).captions.firstOrNull { g -> g.words.any { it.index == i } }?.words?.first()?.index },
                    title = { player.pause(); sheet = Sheet.Title },
                    swapPhoto = { i -> sheet = Sheet.Photos(i) },
                    addPhoto = { sheet = Sheet.Photos(null) },
                    editMore = { player.pause(); checking = false },
                    save = { player.pause(); exporting = true },
                ),
            ) { m -> Preview(state, player, m, onTap = ::togglePlay, onOpen = {}, edge = 0.dp) }
        } else if (fullscreen) {
            Column(Modifier.fillMaxSize()) {
                Preview(state, player, Modifier.weight(1f).fillMaxWidth(), onTap = ::togglePlay, onOpen = ::openPicked)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayButton(playing, ::togglePlay)
                    Spacer(Modifier.width(12.dp))
                    Time(state.time, plan.duration, Modifier.weight(1f))
                    RoundButton(Icons.Rounded.CloseFullscreen, "Back to editing", { fullscreen = false })
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(
                    name = plan.name,
                    onClose = onClose,
                    onRename = { renaming = true },
                    onExport = { player.pause(); exporting = true },
                )
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Preview(state, player, Modifier.fillMaxSize(), onTap = ::togglePlay, onOpen = ::openPicked)
                    BuddyBadge(
                        line = state.ediLine,
                        onClick = { player.pause(); sheet = Sheet.Buddy },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 4.dp),
                    )
                }
                ControlRow(
                    playing = playing,
                    time = state.time,
                    duration = plan.duration,
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    onPlay = ::togglePlay,
                    onUndo = { player.pause(); state.undo() },
                    onRedo = { player.pause(); state.redo() },
                    onFullscreen = { fullscreen = true },
                )
                val rows = remember(plan) { TimelineRows(plan) }
                Box(Modifier.heightIn(max = 264.dp).verticalScroll(rememberScrollState())) {
                    TimelineView(
                        state = state,
                        rows = rows,
                        cache = cache,
                        pps = pps,
                        onPps = { pps = it },
                        scroll = scroll,
                        onTouch = { if (player.isPlaying) player.pause() },
                        onAddAudio = { addAudio.launch(arrayOf("audio/*")) },
                        onAddClips = addClips,
                        onToggleMute = {
                            val next = if (state.committed.videoVolume == 0.0) 1.0 else 0.0
                            state.commit(state.committed.copy(videoVolume = next))
                            say(if (next == 0.0) "Clip sound muted." else "Clip sound back on.")
                        },
                        modifier = Modifier.height(rows.height),
                    )
                }
                Spacer(Modifier.height(8.dp))
                when (val sel = state.selection) {
                    is Selection.Clip -> ToolRow(
                        listOf(
                            Tool("Split", Icons.Rounded.ContentCut) {
                                val next = TimelineOps.split(state.committed, state.time)
                                if (next == state.committed) say("Move the playhead inside the clip, away from its ends, to split.") else {
                                    state.commit(next)
                                    state.edi(listOf("Clean cut.", "Snip!", "Nice split.").random())
                                }
                            },
                            Tool("Speed", Icons.Rounded.Speed) { player.pause(); sheet = Sheet.Speed(sel.index) },
                            Tool("Closer", Icons.Rounded.ZoomIn) { player.pause(); sheet = Sheet.Framing(sel.index) },
                            Tool("Volume", Icons.AutoMirrored.Rounded.VolumeUp) { volumeFor = VolumeTarget.Clips },
                            Tool("Copy", Icons.Rounded.ContentCopy) { state.commit(TimelineOps.duplicate(state.committed, sel.index)) },
                            Tool("Move left", Icons.AutoMirrored.Rounded.ArrowBack) {
                                state.commit(TimelineOps.move(state.committed, sel.index, sel.index - 1))
                                state.selection = Selection.Clip((sel.index - 1).coerceAtLeast(0))
                            },
                            Tool("Move right", Icons.AutoMirrored.Rounded.ArrowForward) {
                                state.commit(TimelineOps.move(state.committed, sel.index, sel.index + 1))
                                state.selection = Selection.Clip((sel.index + 1).coerceAtMost(state.committed.segments.lastIndex))
                            },
                            Tool("Delete", Icons.Rounded.Delete, danger = true) {
                                if (state.committed.segments.size <= 1) say("A video needs at least one clip.") else {
                                    state.commit(TimelineOps.delete(state.committed, sel.index))
                                    state.selection = null
                                    state.edi(listOf("Gone. Tighter already.", "Bye, boring bit.").random())
                                }
                            },
                        ),
                        onClose = { state.selection = null },
                    )
                    is Selection.Sound -> ToolRow(
                        listOf(
                            Tool("Split", Icons.Rounded.ContentCut) {
                                val next = TimelineOps.splitAudio(state.committed, sel.id, state.time, state.newSoundId())
                                if (next == state.committed) say("Move the playhead inside the sound, away from its ends, to split.") else state.commit(next)
                            },
                            Tool("Volume", Icons.AutoMirrored.Rounded.VolumeUp) { volumeFor = VolumeTarget.Sound(sel.id) },
                            Tool("Delete", Icons.Rounded.Delete, danger = true) {
                                state.commit(TimelineOps.deleteAudio(state.committed, sel.id))
                                state.selection = null
                            },
                        ),
                        onClose = { state.selection = null },
                    )
                    is Selection.Layer -> {
                        val layer = state.committed.layers.firstOrNull { it.id == sel.id }
                        layer?.credit?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
                        }
                        ToolRow(
                            listOfNotNull(
                                layer?.takeIf { it.kind == Layer.TEXT }?.let { l -> Tool("Edit", Icons.Rounded.TextFields) { sheet = Sheet.Text(l) } },
                                layer?.takeIf { it.kind == Layer.PHOTO }?.let { l -> Tool("Cutout", Icons.Rounded.AutoFixHigh) { cutoutLayer(l) } },
                                Tool("Copy", Icons.Rounded.ContentCopy) { state.commit(TimelineOps.duplicateLayer(state.committed, sel.id, state.newLayerId())) },
                                Tool("Delete", Icons.Rounded.Delete, danger = true) {
                                    state.commit(TimelineOps.deleteLayer(state.committed, sel.id))
                                    state.selection = null
                                },
                                ),
                            onClose = { state.selection = null },
                        )
                    }
                    Selection.Title -> ToolRow(
                        listOf(
                            Tool("Edit", Icons.Rounded.TextFields) { sheet = Sheet.Title },
                            Tool("Delete", Icons.Rounded.Delete, danger = true) { state.commit(state.committed.copy(hook = null)) },
                        ),
                        onClose = { state.selection = null },
                    )
                    is Selection.Photo -> {
                        val group = PhotoOps.groupOf(plan, sel.index)
                        plan.overlays.getOrNull(sel.index)?.credit?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp))
                        }
                        ToolRow(
                            listOfNotNull(
                                Tool("Swap", Icons.Rounded.Autorenew) { player.pause(); sheet = Sheet.Photos(sel.index) },
                                Tool(if ((group?.members?.size ?: 1) > 1) "Delete one" else "Delete", Icons.Rounded.Delete, danger = true) { state.commit(PhotoOps.remove(state.committed, sel.index)) },
                                if ((group?.members?.size ?: 1) > 1) Tool("Delete all ${group!!.members.size}", Icons.Rounded.DeleteSweep, danger = true) { state.commit(PhotoOps.removeGroup(state.committed, sel.index)) } else null,
                            ),
                            onClose = { state.selection = null },
                        )
                    }
                    is Selection.Caption -> ToolRow(
                        listOf(
                            Tool("Fix words", Icons.Rounded.TextFields) { phrase = sel.word },
                            Tool("Style", Icons.Rounded.ClosedCaption) { sheet = Sheet.Captions },
                            Tool("Cut from video", Icons.Rounded.ContentCut, danger = true) {
                                val mine = rows.captions.firstOrNull { it.words.first().index == sel.word }?.words?.map { it.index }?.toSet().orEmpty()
                                val words = com.dawray.edity.edit.ScriptOps.words(state.committed)
                                val next = com.dawray.edity.edit.ScriptOps.cut(state.committed, words, words.indices.filter { words[it].index in mine }.toSet())
                                if (next == state.committed) say("I can't cut every word. Leave something to watch!") else {
                                    state.commit(next)
                                    state.selection = null
                                    state.edi("Cut, words and picture. Undo brings it back.")
                                }
                            },
                        ),
                        onClose = { state.selection = null },
                    )
                    is Selection.Cue -> ToolRow(
                        listOf(
                            Tool("Hear it", Icons.Rounded.PlayArrow) {
                                state.committed.sfx.getOrNull(sel.index)?.let { c -> scope.launch { playOnce(context, withContext(Dispatchers.IO) { tools.soundEffect(state.dir, c.file) }) } }
                            },
                            Tool("Change", Icons.Rounded.Autorenew) { sheet = Sheet.Sfx },
                            Tool("Delete", Icons.Rounded.Delete, danger = true) { state.commit(state.committed.copy(sfx = state.committed.sfx.filterIndexed { k, _ -> k != sel.index })) },
                        ),
                        onClose = { state.selection = null },
                    )
                    Selection.Music -> ToolRow(
                        listOf(
                            Tool("Volume", Icons.AutoMirrored.Rounded.VolumeUp) { volumeFor = VolumeTarget.Music },
                            Tool("Delete", Icons.Rounded.Delete, danger = true) { state.commit(state.committed.copy(music = null)) },
                        ),
                        onClose = { state.selection = null },
                    )
                    null -> ToolRow(
                        listOf(
                            Tool("Split", Icons.Rounded.ContentCut) {
                                player.pause()
                                val next = TimelineOps.split(state.committed, state.time)
                                if (next == state.committed) say("Move the white line to where you want the cut, then tap Split.") else {
                                    state.commit(next)
                                    state.selection = Selection.Clip(TimelineOps.positionAt(next, state.time + 0.01).index)
                                }
                            },
                            Tool("Photos", Icons.Rounded.PhotoLibrary) { player.pause(); sheet = Sheet.Photos(null) },
                            Tool("Text", Icons.Rounded.TextFields) { sheet = Sheet.Text(null) },
                            Tool("Title", Icons.Rounded.Title) { player.pause(); sheet = Sheet.Title },
                            Tool("Captions", Icons.Rounded.ClosedCaption) { openCaptions() },
                            Tool("Audio", Icons.Rounded.MusicNote) { addAudio.launch(arrayOf("audio/*")) },
                            Tool("Sound FX", Icons.Rounded.GraphicEq) { sheet = Sheet.Sfx },
                            Tool("Voice", Icons.Rounded.Mic) { sheet = Sheet.Voice },
                            Tool("Script", Icons.Rounded.Description) { openScript() },
                            Tool("Quick check", Icons.Rounded.Checklist) { player.pause(); checking = true },
                            Tool("Why?", Icons.Rounded.Lightbulb) { player.pause(); sheet = Sheet.Why },
                            Tool("Transitions", Icons.Rounded.SwapHoriz) { sheet = Sheet.Transitions },
                            Tool("Adjust", Icons.Rounded.Tune) { sheet = Sheet.Adjust },
                            Tool("Filters", Icons.Rounded.Filter) { sheet = Sheet.Filters },
                            Tool("Looks", Icons.Rounded.AutoAwesome) { sheet = Sheet.Looks },
                            Tool("Sticker", Icons.Rounded.EmojiEmotions) { sheet = Sheet.Stickers },
                            Tool("Cutout", Icons.Rounded.AutoFixHigh) { pickPhoto(true) },
                            Tool("Doodles", Icons.Rounded.Draw) { player.pause(); sheet = Sheet.Doodle },
                        ),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        state.busy?.let { (line, p) ->
            Box(Modifier.fillMaxSize().background(EdityColors.Navy.copy(alpha = 0.6f)).clickable(enabled = true) {}, contentAlignment = Alignment.Center) {
                BusyCard(line, p)
            }
        }
        if (sheet == Sheet.Doodle) {
            DoodlePad(onCancel = { sheet = null }) { bmp ->
                sheet = null
                if (bmp != null) scope.launch {
                    val name = withContext(Dispatchers.IO) { tools.saveDoodle(state.dir, bmp) }
                    addLayer(Layer(id = state.newLayerId(), kind = Layer.DOODLE, start = 0.0, end = 0.0, x = 0.5, y = 0.5, scale = 1.0, file = name, aspect = 9.0 / 16.0))
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    when (val sh = sheet) {
        is Sheet.Text -> TextSheet(
            initial = sh.layer ?: Layer(id = "", kind = Layer.TEXT, start = 0.0, end = 0.0, y = 0.3, scale = 0.075, bg = "box"),
            onCancel = { sheet = null },
        ) { edited ->
            sheet = null
            if (sh.layer == null) addLayer(edited.copy(id = state.newLayerId())) else {
                state.commit(TimelineOps.updateLayer(state.committed, edited.id) { edited })
            }
        }
        Sheet.Stickers -> StickerSheet(onDismiss = { sheet = null }) { emoji ->
            sheet = null
            addLayer(Layer(id = state.newLayerId(), kind = Layer.STICKER, start = 0.0, end = 0.0, text = emoji, scale = 0.2, y = 0.45, bg = "none"))
        }
        Sheet.Sfx -> SfxSheet(
            onDismiss = { sheet = null },
            onPreview = { id -> scope.launch { playOnce(context, withContext(Dispatchers.IO) { tools.soundEffect(state.dir, id) }) } },
        ) { id, name ->
            sheet = null
            val cue = (state.selection as? Selection.Cue)?.index
            if (cue != null) state.commit(state.committed.copy(sfx = state.committed.sfx.mapIndexed { k, c -> if (k == cue) c.copy(file = id) else c }))
            else scope.launch {
                val f = withContext(Dispatchers.IO) { tools.soundEffect(state.dir, id) }
                addSoundFile(f, name)
            }
        }
        Sheet.Voice -> VoiceSheet(
            dir = state.dir,
            onStart = {
                player.volume = 0f
                if (state.time >= state.committed.duration - 0.1) { state.time = 0.0; player.seekTo(0, 0) }
                voiceStart = state.time
                player.play()
            },
            onStop = {
                player.pause()
                player.volume = state.committed.videoVolume.toFloat().coerceIn(0f, 1f)
            },
            onDone = { f -> scope.launch { addSoundFile(f, "Voice", at = voiceStart) } },
            onDismiss = { sheet = null },
        )
        Sheet.Adjust -> AdjustSheet(
            initial = state.committed.grade,
            onChange = { g -> state.preview(state.committed.copy(grade = g)) },
        ) { g -> sheet = null; state.commit(state.committed.copy(grade = g)) }
        Sheet.Filters -> FilterSheet(
            initial = state.committed.grade,
            frame = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
                val plan = state.committed
                val at = TimelineOps.positionAt(plan, state.time)
                val clip = plan.segments.getOrNull(at.index) ?: return@produceState
                val uri = plan.sources.firstOrNull { it.id == clip.src }?.uri ?: return@produceState
                value = cache.frame(uri, clip.`in` + TimelineOps.sourceTime(plan, at))
            }.value,
            onChange = { g -> state.preview(state.committed.copy(grade = g)) },
        ) { g -> sheet = null; state.commit(state.committed.copy(grade = g)) }
        Sheet.Captions -> CaptionsSheet(
            plan = state.committed,
            onStyle = { id ->
                // Library styles are full looks; the classic presets are drawn from their id.
                val look = com.dawray.edity.presets.PresetLibrary.caption(id)?.look
                state.commit(state.committed.copy(captions = (state.committed.captions ?: Captions()).copy(preset = id, look = look)))
            },
            onPosition = { y -> state.commit(state.committed.copy(captions = (state.committed.captions ?: Captions()).copy(y = y))) },
            onEditWord = { i, text -> state.commit(tools.editWord(state.committed, i, text)) },
            onRemove = { sheet = null; state.commit(state.committed.copy(captions = null)) },
            onDismiss = { sheet = null },
        )
        Sheet.Transitions -> TransitionsSheet(
            plan = state.committed,
            onEveryCut = { kind ->
                val next = com.dawray.edity.presets.AutoPresets.onEveryCut(state.committed, kind)
                if (next.isEmpty()) say("This video has no cuts yet. Split a clip first.") else state.commit(com.dawray.edity.presets.AutoPresets.withTransitions(state.committed, next))
                sheet = null
            },
            onHere = { kind ->
                state.commit(com.dawray.edity.presets.AutoPresets.withTransitions(state.committed, com.dawray.edity.presets.AutoPresets.addAt(state.committed, state.time, kind)))
                sheet = null
            },
            onAuto = {
                val energy = com.dawray.edity.presets.AutoPresets.energyFromPace(com.dawray.edity.data.presetById(state.committed.styleId).zoomEvery)
                val next = com.dawray.edity.presets.AutoPresets.transitions(state.committed.copy(transitions = emptyList()), energy)
                if (next.isEmpty()) say("No cuts between shots to put a transition on.") else state.commit(com.dawray.edity.presets.AutoPresets.withTransitions(state.committed, next))
                sheet = null
            },
            onClear = { state.commit(com.dawray.edity.presets.AutoPresets.withTransitions(state.committed, emptyList())); sheet = null },
            onDismiss = { sheet = null },
        )
        Sheet.Looks -> LooksSheet(
            plan = state.committed,
            onToggle = { id ->
                val looks = state.committed.looks
                state.commit(state.committed.copy(looks = if (id in looks) looks - id else looks + id))
            },
            onDismiss = { sheet = null },
        )
        Sheet.Why -> WhySheet(
            plan = state.committed,
            onUndo = { d ->
                state.commit(com.dawray.edity.edit.Decisions.undo(state.committed, d))
                state.edi(if (d is com.dawray.edity.edit.Decisions.CutWords) "Put back. Your call." else "Undone. Just that one.")
            },
            onSeek = { t -> scope.launch { scroll.scrollTo((t * pps).roundToInt()) } },
            onDismiss = { if (sheet == Sheet.Why) sheet = null },
        )
        Sheet.Script -> ScriptSheet(
            plan = state.committed,
            onCut = { words, picked ->
                val next = com.dawray.edity.edit.ScriptOps.cut(state.committed, words, picked)
                if (next == state.committed) say("I can't cut every word. Leave something to watch!") else {
                    state.commit(next)
                    state.edi(if (picked.size == 1) "Cut. Nobody will know." else "${picked.size} words gone. Tighter already.")
                }
            },
            onSeek = { t -> scope.launch { scroll.scrollTo((t * pps).roundToInt()) } },
            onDismiss = { if (sheet == Sheet.Script) sheet = null },
        )
        is Sheet.Photos -> PhotosSheet(
            plan = state.committed,
            dir = state.dir,
            swap = sh.swap,
            onFindAll = { fresh -> sheet = null; findPhotos(fresh) },
            onGoTo = { i ->
                sheet = null
                state.committed.overlays.getOrNull(i)?.let { o -> scope.launch { scroll.scrollTo(((o.t + 0.2) * pps).roundToInt()) } }
                state.selection = Selection.Photo(i)
            },
            onFromPhone = { pickPhoto(false) },
            onPick = { photos, q -> sheet = null; addWebPhotos(photos, q, sh.swap) },
            onDismiss = { if (sheet == sh) sheet = null },
        )
        Sheet.Title -> {
            val said = remember(state.committed.words, state.committed.segments) { com.dawray.edity.look.TitleWriter.write(com.dawray.edity.look.Timeline(state.committed).words())?.first }
            TitleSheet(
                initial = state.committed.hook ?: com.dawray.edity.plan.Hook(
                    "", end = minOf(3.0, state.committed.duration), top = com.dawray.edity.style.MyStyle.title.y - 0.045, source = "you", look = com.dawray.edity.style.MyStyle.title.look,
                ),
                suggestion = said,
                onChange = { h ->
                    state.preview(state.committed.copy(hook = h))
                    if (state.time < h.start || state.time >= h.end) scope.launch { scroll.scrollTo(((h.start + 0.4) * pps).roundToInt()) }
                },
                onDone = { h -> sheet = null; if (h != state.committed.hook) state.commit(state.committed.copy(hook = h)) },
                onCancel = { sheet = null; state.cancelPreview() },
            )
        }
        is Sheet.Speed -> SpeedSheet(
            value = state.committed.segments.getOrNull(sh.clip)?.speed ?: 1.0,
            seconds = state.committed.segments.getOrNull(sh.clip)?.let { it.out - it.`in` } ?: 0.0,
            several = state.committed.segments.size > 1,
            onChange = { v, all -> state.preview(if (all) TimelineOps.speedAll(state.committed, v) else TimelineOps.speed(state.committed, sh.clip, v)) },
        ) { sheet = null; if (state.plan != state.committed) state.commit(state.plan) }
        is Sheet.Framing -> FramingSheet(
            value = TimelineOps.framing(state.committed, sh.clip),
            onChange = { state.preview(TimelineOps.frame(state.committed, sh.clip, it)) },
        ) { v ->
            sheet = null
            if (abs(v - TimelineOps.framing(state.committed, sh.clip)) > 0.004) state.commit(TimelineOps.frame(state.committed, sh.clip, v)) else state.cancelPreview()
        }
        Sheet.Buddy -> BuddySheet(
            plan = state.committed,
            onRemovePauses = { removePauses() },
            onCleanSound = { cleanSound() },
            onAsk = { askEdi(it) },
            onCaptions = { openCaptions() },
            onTitle = { sheet = Sheet.Title },
            onPhotos = { sheet = Sheet.Photos(null) },
            onDismiss = { if (sheet == Sheet.Buddy) sheet = null },
        )
        else -> {}
    }

    unsure?.let { (request, options) ->
        AlertDialog(
            onDismissRequest = { unsure = null },
            containerColor = EdityColors.Sheet,
            title = { Text("did you mean…", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text("I wasn't sure what \u201C${request.take(60)}\u201D means, so I'd rather ask than guess.", color = EdityColors.Muted)
                    Spacer(Modifier.height(12.dp))
                    options.forEach { k ->
                        TextAction(k.says, { unsure = null; askEdi(EdiCommands.phrase(k)) }, Modifier.offset(x = (-10).dp))
                    }
                }
            },
            confirmButton = { TextAction("None of these", { unsure = null }, color = EdityColors.Muted) },
        )
    }
    phrase?.let { first ->
        val group = remember(first, state.committed) { TimelineRows(state.committed).captions.firstOrNull { it.words.first().index == first } }
        if (group == null) phrase = null else com.dawray.edity.ui.screens.NameDialog(
            "Fix the words", group.words.joinToString(" ") { state.committed.words[it.index].text }, onClose = { phrase = null }, limit = 80,
        ) { text ->
            phrase = null
            state.commit(com.dawray.edity.edit.CaptionOps.retype(state.committed, group.words.map { it.index }, text))
        }
    }
    if (renaming) {
        com.dawray.edity.ui.screens.NameDialog("Name this project", plan.name, onClose = { renaming = false }) { state.rename(it); renaming = false }
    }
    volumeFor?.let { target ->
        val current = when (target) {
            VolumeTarget.Clips -> state.committed.videoVolume
            is VolumeTarget.Sound -> state.committed.audioClips.firstOrNull { it.id == target.id }?.volume ?: 1.0
            VolumeTarget.Music -> Math.pow(10.0, ((state.committed.music?.gainDb ?: -18.0) + 12) / 20).coerceIn(0.0, 2.0)
        }
        VolumeSheet(
            title = when (target) { VolumeTarget.Clips -> "Clip sound"; VolumeTarget.Music -> "Music"; else -> "Sound volume" },
            max = if (target == VolumeTarget.Clips) 1.0 else 2.0,
            value = current,
            onDismiss = { volumeFor = null },
        ) { v ->
            state.commit(
                when (target) {
                    VolumeTarget.Clips -> state.committed.copy(videoVolume = v)
                    is VolumeTarget.Sound -> TimelineOps.audioVolume(state.committed, target.id, v)
                    VolumeTarget.Music -> state.committed.copy(music = state.committed.music?.copy(gainDb = if (v < 0.005) -60.0 else 20 * Math.log10(v) - 12))
                },
            )
        }
    }
    if (exporting) {
        // Phones have few video decoders: hand the preview's over while exporting, then pick up where it was.
        DisposableEffect(player) {
            player.stop()
            bedPlayer.stop()
            onDispose {
                player.prepare()
                bedPlayer.prepare()
            }
        }
        ExportSheet(state, start = checking, onDismiss = { exporting = false })
    }
}

private sealed interface VolumeTarget {
    data object Clips : VolumeTarget
    data class Sound(val id: String) : VolumeTarget
    data object Music : VolumeTarget
}

/** The tool panel that's open. */
private sealed interface Sheet {
    data class Text(val layer: Layer?) : Sheet
    data object Stickers : Sheet
    data object Sfx : Sheet
    data object Voice : Sheet
    data object Adjust : Sheet
    data object Filters : Sheet
    data object Captions : Sheet
    data object Buddy : Sheet
    data object Doodle : Sheet
    /** Web photos: to add, or to swap the one at this place in plan.overlays. */
    data class Photos(val swap: Int?) : Sheet
    data object Title : Sheet
    data class Framing(val clip: Int) : Sheet
    data class Speed(val clip: Int) : Sheet
    data object Script : Sheet
    data object Why : Sheet
    data object Transitions : Sheet
    data object Looks : Sheet
}

private fun displayName(context: Context, uri: Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Sound"

/**
 * The finished frame: video cropped to 9:16, zooms, captions and layers.
 * Tap a layer to select it; drag to move it, pinch to resize and twist to turn it.
 */
/** Draws a paused picture again. A seek to exactly where it is gets skipped, so this goes one millisecond back or forth. */
private fun ExoPlayer.redraw() {
    if (!isPlaying && mediaItemCount > 0) seekTo(currentMediaItemIndex, currentPosition xor 1L)
}

@OptIn(UnstableApi::class)
@Composable
private fun Preview(state: EditorState, player: ExoPlayer, modifier: Modifier, onTap: () -> Unit, onOpen: () -> Unit, edge: androidx.compose.ui.unit.Dp = 8.dp) {
    val context = LocalContext.current
    val plan = state.plan
    val layerPainter = remember(state.dir) { LayerPainter(context, state.dir) }
    val photos = remember(state.dir) { mutableMapOf<String, android.graphics.Bitmap?>() }
    val painter = remember(plan) { OverlayPainter(context, plan, state.dir, layerPainter, photos) }
    val currentOpen by rememberUpdatedState(onOpen)
    /** While something is dragged: which middle lines it has snapped to (up-down, across). */
    var snapped by remember { mutableStateOf(false to false) }
    val looksPainter = remember(plan.looks, plan.transitions) { LooksPainter(plan) }
    val currentPainter by rememberUpdatedState(painter)
    val currentTap by rememberUpdatedState(onTap)
    Box(modifier.padding(horizontal = edge * 2, vertical = edge), contentAlignment = Alignment.Center) {
        val ratio = if (plan.aspect == "16:9") 16f / 9f else 9f / 16f
        Box(
            Modifier
                .aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
                .clip(RoundedCornerShape(16.dp))
                .background(EdityColors.Surface)
                .clipToBounds(),
        ) {
            // Auto-reframe: the wide picture at full width, slid so the speaker sits in the middle.
            val reframe = plan.reframe?.takeIf { plan.aspect != "16:9" }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Transitions move the whole picture about its centre (same maths as the export).
                        val f = TransitionMath.at(plan.transitions, state.time)
                        scaleX = f.scale.toFloat()
                        scaleY = f.scale.toFloat()
                        rotationZ = f.rotation.toFloat()
                        translationX = (f.dx * size.width).toFloat()
                        translationY = (f.dy * size.height).toFloat()
                    }
                    .graphicsLayer {
                        val (scale, cx, cy) = Zooms.at(plan.zooms, state.time)
                        scaleX = scale.toFloat()
                        scaleY = scale.toFloat()
                        transformOrigin = TransformOrigin(cx.toFloat(), cy.toFloat())
                    },
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        // A texture, not a surface: it zooms and moves together with the captions, and keeps its picture when the preview changes size.
                        (android.view.LayoutInflater.from(ctx).inflate(com.dawray.edity.R.layout.preview_player, null) as PlayerView).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            // A paused picture is only drawn once, so draw it again to fit when the preview settles at a new size.
                            // Twice: the first frame after a resize still lands in a buffer of the old size, which leaves a black strip.
                            val redraw = Runnable { player.redraw() }
                            addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
                                if (r - l != or - ol || b - t != ob - ot) { v.removeCallbacks(redraw); v.postDelayed(redraw, 120); v.postDelayed(redraw, 600) }
                            }
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        }
                    },
                    update = { it.player = player },
                    modifier = if (reframe == null) Modifier.fillMaxSize() else Modifier
                        .fillMaxHeight()
                        .wrapContentWidth(unbounded = true)
                        .aspectRatio(reframe.srcAspect.toFloat(), matchHeightConstraintsFirst = true)
                        .graphicsLayer { translationX = ((0.5 - reframe.cx) * size.width).toFloat() },
                )
            }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val w = size.width
                            val h = size.height
                            val p = currentPainter
                            val x = down.position.x
                            val y = down.position.y
                            // What's under the finger, front to back.
                            val hit: Selection? = p.layerAt(state.time, x, y, w, h)?.let { Selection.Layer(it.id) }
                                ?: Selection.Title.takeIf { p.titleRect?.contains(x, y) == true }
                                ?: p.captionRect?.takeIf { it.contains(x, y) }?.let { p.captionAt(state.time) }?.let { Selection.Caption(it) }
                                ?: p.photoAt(state.time, x, y, w, h)?.let { Selection.Photo(it) }
                            val again = hit != null && hit == state.selection
                            val start = state.committed
                            var moved = false
                            var dx = 0f
                            var dy = 0f
                            var zoom = 1f
                            var turn = 0f
                            do {
                                val event = awaitPointerEvent()
                                if (hit != null) {
                                    val pan = event.calculatePan()
                                    dx += pan.x
                                    dy += pan.y
                                    zoom *= event.calculateZoom()
                                    turn += event.calculateRotation()
                                    if (!moved && (abs(dx) + abs(dy) > viewConfiguration.touchSlop || abs(zoom - 1f) > 0.04f || abs(turn) > 4f)) {
                                        moved = true
                                        player.pause()
                                        state.selection = hit
                                    }
                                    if (moved) {
                                        event.changes.forEach { it.consume() }
                                        state.preview(
                                            when (hit) {
                                                is Selection.Layer -> TimelineOps.updateLayer(start, hit.id) { l ->
                                                    // The middle of the picture pulls a little, so centring is easy.
                                                    val nx = (l.x + dx / w).let { if (abs(it - 0.5) < 0.015) 0.5 else it }
                                                    val ny = (l.y + dy / h).let { if (abs(it - 0.5) < 0.01) 0.5 else it }
                                                    snapped = (nx == 0.5) to (ny == 0.5)
                                                    l.copy(x = nx.coerceIn(0.0, 1.0), y = ny.coerceIn(0.0, 1.0), scale = (l.scale * zoom).coerceIn(0.02, 3.0), rotation = l.rotation + turn)
                                                }
                                                is Selection.Photo -> {
                                                    val box = PhotoOps.groupOf(start, hit.index)?.members?.map { start.overlays[it].box }
                                                    val mid = if (box == null) 0.5 else (box.minOf { it[0] } + box.maxOf { it[0] + it[2] }) / 2
                                                    val nx = (dx / w).toDouble().let { if (abs(mid + it - 0.5) < 0.015) 0.5 - mid else it }
                                                    snapped = (abs(mid + nx - 0.5) < 1e-6) to false
                                                    PhotoOps.place(start, hit.index, nx, (dy / h).toDouble(), zoom.toDouble())
                                                }
                                                Selection.Title -> TitleOps.place(start, (dy / h).toDouble(), zoom.toDouble())
                                                is Selection.Caption -> start.captions?.let { c ->
                                                    start.copy(captions = c.copy(y = (c.y + dy / h).coerceIn(0.1, 0.92), look = c.look?.let { it.copy(size = (it.size * zoom).coerceIn(0.035, 0.13)) }))
                                                } ?: start
                                                else -> start
                                            },
                                        )
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            snapped = false to false
                            when {
                                moved -> state.commit(state.plan)
                                // First tap picks it, the next one opens it.
                                again -> { player.pause(); currentOpen() }
                                hit != null -> { player.pause(); state.selection = hit }
                                state.selection != null -> state.selection = null
                                else -> currentTap()
                            }
                        }
                    },
            ) {
                drawIntoCanvas {
                    painter.draw(it.nativeCanvas, state.time, size.width.toInt(), size.height.toInt())
                    looksPainter.draw(it.nativeCanvas, state.time, size.width.toInt(), size.height.toInt())
                }
                if (snapped.first) drawLine(EdityColors.Golden, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx())
                if (snapped.second) drawLine(EdityColors.Golden, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
                fun outline(r: android.graphics.RectF) = drawRoundRect(
                    EdityColors.Golden, topLeft = Offset(r.left, r.top), size = Size(r.width(), r.height()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()), style = Stroke(width = 2.dp.toPx()),
                )
                when (val picked = state.selection) {
                    Selection.Title -> painter.titleRect?.let(::outline)
                    is Selection.Caption -> if (painter.captionAt(state.time) == picked.word) painter.captionRect?.let(::outline)
                    is Selection.Photo -> plan.overlays.getOrNull(picked.index)?.takeIf { state.time >= it.t && state.time < it.t + it.d }
                        ?.let { outline(painter.photoRect(it, size.width.toInt(), size.height.toInt())) }
                    else -> {}
                }
                // Outline the selected layer.
                val sel = (state.selection as? Selection.Layer)?.let { s -> plan.layers.firstOrNull { it.id == s.id } }
                if (sel != null && state.time >= sel.start && state.time < sel.end) {
                    val r = painter.layerBounds(sel, size.width.toInt(), size.height.toInt())
                    rotate(sel.rotation.toFloat(), Offset(r.centerX(), r.centerY())) {
                        drawRect(
                            EdityColors.Golden,
                            topLeft = Offset(r.left, r.top),
                            size = Size(r.width(), r.height()),
                            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(name: String, onClose: () -> Unit, onRename: () -> Unit, onExport: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(Icons.Rounded.Close, "Close", onClose)
        Text(
            name.ifBlank { "Untitled" },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).press(onClick = onRename).padding(horizontal = 12.dp, vertical = 11.dp),
        )
        Box(
            Modifier.press(onClick = onExport).height(EditySpace.touch).clip(CircleShape).background(EdityColors.Golden).padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Export", style = MaterialTheme.typography.labelLarge, color = EdityColors.Navy) }
    }
}

@Composable
private fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", onClick)
}

/** Where the playhead is, out of how long. Digits keep their width so nothing jitters. */
@Composable
private fun Time(time: Double, duration: Double, modifier: Modifier = Modifier) {
    val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Row(modifier) {
        Text(Format.time(time), style = digits)
        Text(" / ${Format.time(duration)}", style = digits, color = EdityColors.Muted)
    }
}

@Composable
private fun ControlRow(
    playing: Boolean,
    time: Double,
    duration: Double,
    canUndo: Boolean,
    canRedo: Boolean,
    onPlay: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFullscreen: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Time(time, duration, Modifier.align(Alignment.CenterStart).padding(start = 4.dp))
        Box(Modifier.align(Alignment.Center)) { PlayButton(playing, onPlay) }
        Row(Modifier.align(Alignment.CenterEnd)) {
            RoundButton(Icons.AutoMirrored.Rounded.Undo, "Undo", onUndo, enabled = canUndo, filled = false)
            RoundButton(Icons.AutoMirrored.Rounded.Redo, "Redo", onRedo, enabled = canRedo, filled = false)
            RoundButton(Icons.Rounded.OpenInFull, "Full screen", onFullscreen, filled = false)
        }
    }
}

private class Tool(val label: String, val icon: ImageVector, val danger: Boolean = false, val onClick: () -> Unit)

/** The tools along the bottom. With something selected, the round arrow on the left goes back to all of them. */
@Composable
private fun ToolRow(tools: List<Tool>, onClose: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onClose != null) {
            RoundButton(Icons.Rounded.KeyboardArrowDown, "Done", onClose, Modifier.padding(start = 12.dp, end = 4.dp))
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tools.forEach { tool ->
                Column(
                    Modifier.press(scale = 0.9f, onClick = tool.onClick).widthIn(min = 70.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(tool.icon, contentDescription = null, tint = if (tool.danger) EdityColors.Danger else EdityColors.Cream, modifier = Modifier.size(25.dp))
                    Spacer(Modifier.height(5.dp))
                    Text(tool.label, style = MaterialTheme.typography.labelSmall, color = if (tool.danger) EdityColors.Danger else EdityColors.Muted, maxLines = 1)
                }
            }
        }
    }
}
