package com.dawray.edity.ui.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Filter
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.dawray.edity.edit.TimelineOps
import com.dawray.edity.edit.segmentItem
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Source
import com.dawray.edity.render.OverlayPainter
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
fun EditorScreen(projectId: String, onClose: () -> Unit) {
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
    fun say(line: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(line) } }

    // ---- Players: the clips, and the sound mix next to them ----
    val player = remember(projectId) {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    say("I couldn't play a clip. Was it moved or deleted?")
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
        player.setMediaItems(committed.segments.indices.map { segmentItem(committed, it) }, pos.index, (pos.offset * 1000).toLong())
        player.prepare()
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
    LaunchedEffect(player) {
        while (true) {
            withFrameMillis { }
            if (player.isPlaying) {
                val starts = TimelineOps.starts(state.committed)
                state.time = (starts.getOrNull(player.currentMediaItemIndex) ?: 0.0) + player.currentPosition / 1000.0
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
                    player.seekTo(pos.index, (pos.offset * 1000).toLong())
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
            player.play()
        }
    }

    // ---- Pickers ----
    val addClips = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val sources = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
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

    var fullscreen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var volumeFor by remember { mutableStateOf<VolumeTarget?>(null) }
    var exporting by remember { mutableStateOf(false) }
    BackHandler(enabled = fullscreen) { fullscreen = false }
    BackHandler(enabled = !fullscreen && state.selection != null) { state.selection = null }

    val plan = state.plan
    Box(Modifier.fillMaxSize().background(EdityColors.Navy).safeDrawingPadding()) {
        if (fullscreen) {
            Column(Modifier.fillMaxSize()) {
                Preview(state, player, Modifier.weight(1f).fillMaxWidth(), onTap = ::togglePlay)
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayButton(playing, ::togglePlay)
                    Spacer(Modifier.width(12.dp))
                    Text("${Format.time(state.time)} / ${Format.time(plan.duration)}", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.clip(CircleShape).background(EdityColors.Surface).clickable { fullscreen = false }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Edit", style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = EdityColors.Cream)
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(
                    name = plan.name,
                    onClose = onClose,
                    onRename = { renaming = true },
                    onNext = { player.pause(); exporting = true },
                )
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Preview(state, player, Modifier.fillMaxSize(), onTap = ::togglePlay)
                    IconButton(onClick = { fullscreen = true }, modifier = Modifier.align(Alignment.BottomCenter)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Full screen", tint = EdityColors.Cream)
                    }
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
                )
                TimelineView(
                    state = state,
                    cache = cache,
                    pps = pps,
                    onPps = { pps = it },
                    scroll = scroll,
                    onTouch = { if (player.isPlaying) player.pause() },
                    onAddAudio = { addAudio.launch(arrayOf("audio/*")) },
                    onAddClips = { addClips.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    onToggleMute = {
                        val next = if (state.committed.videoVolume == 0.0) 1.0 else 0.0
                        state.commit(state.committed.copy(videoVolume = next))
                        say(if (next == 0.0) "Clip sound muted." else "Clip sound back on.")
                    },
                    modifier = Modifier.height(timelineHeight(plan)),
                )
                Spacer(Modifier.height(8.dp))
                when (val sel = state.selection) {
                    is Selection.Clip -> ToolRow(
                        listOf(
                            Tool("Split", Icons.Rounded.ContentCut) {
                                val next = TimelineOps.split(state.committed, state.time)
                                if (next == state.committed) say("Move the playhead inside the clip, away from its ends, to split.") else state.commit(next)
                            },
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
                                }
                            },
                            Tool("Done", Icons.Rounded.Check) { state.selection = null },
                        ),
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
                            Tool("Done", Icons.Rounded.Check) { state.selection = null },
                        ),
                    )
                    null -> ToolRow(
                        listOf(
                            Tool("Audio", Icons.Rounded.MusicNote) { addAudio.launch(arrayOf("audio/*")) },
                            Tool("Text", Icons.Rounded.TextFields) { say(soon("Text")) },
                            Tool("Voice", Icons.Rounded.Mic) { say(soon("Voice recording")) },
                            Tool("Captions", Icons.Rounded.ClosedCaption) { say(soon("Captions")) },
                            Tool("Sound FX", Icons.Rounded.GraphicEq) { say(soon("Sound effects")) },
                            Tool("Adjust", Icons.Rounded.Tune) { say(soon("Adjust")) },
                            Tool("Filters", Icons.Rounded.Filter) { say(soon("Filters")) },
                            Tool("Overlay", Icons.Rounded.Layers) { say(soon("Overlay")) },
                            Tool("Sticker", Icons.Rounded.EmojiEmotions) { say(soon("Stickers")) },
                            Tool("Cutout", Icons.Rounded.AutoFixHigh) { say(soon("Cutout")) },
                            Tool("Doodles", Icons.Rounded.Draw) { say(soon("Doodles")) },
                        ),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (renaming) {
        RenameDialog(plan.name, onDismiss = { renaming = false }) { state.rename(it); renaming = false }
    }
    volumeFor?.let { target ->
        val current = when (target) {
            VolumeTarget.Clips -> state.committed.videoVolume
            is VolumeTarget.Sound -> state.committed.audioClips.firstOrNull { it.id == target.id }?.volume ?: 1.0
        }
        VolumeSheet(
            title = if (target == VolumeTarget.Clips) "Clip sound" else "Sound volume",
            max = if (target == VolumeTarget.Clips) 1.0 else 2.0,
            value = current,
            onDismiss = { volumeFor = null },
        ) { v ->
            state.commit(
                when (target) {
                    VolumeTarget.Clips -> state.committed.copy(videoVolume = v)
                    is VolumeTarget.Sound -> TimelineOps.audioVolume(state.committed, target.id, v)
                },
            )
        }
    }
    if (exporting) {
        ExportSheet(state, onDismiss = { exporting = false })
    }
}

private sealed interface VolumeTarget {
    data object Clips : VolumeTarget
    data class Sound(val id: String) : VolumeTarget
}

private fun soon(what: String) = "$what arrives in the next update."

private fun timelineHeight(plan: EditPlan) =
    20.dp + 36.dp * TimelineOps.audioLanes(plan.audioClips).size + 40.dp + 64.dp + 12.dp

private fun displayName(context: Context, uri: Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Sound"

/** The finished frame: video cropped to 9:16, zooms, and captions/titles/photos from an AI edit. */
@OptIn(UnstableApi::class)
@Composable
private fun Preview(state: EditorState, player: ExoPlayer, modifier: Modifier, onTap: () -> Unit) {
    val context = LocalContext.current
    val plan = state.committed
    val painter = remember(plan) { OverlayPainter(context, plan, state.dir) }
    Box(modifier.padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        val ratio = if (plan.aspect == "16:9") 16f / 9f else 9f / 16f
        Box(
            Modifier
                .aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
                .clip(RoundedCornerShape(12.dp))
                .background(EdityColors.Surface)
                .clipToBounds(),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    }
                },
                update = { it.player = player },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val (scale, cx, cy) = Zooms.at(plan.zooms, state.time)
                        scaleX = scale.toFloat()
                        scaleY = scale.toFloat()
                        transformOrigin = TransformOrigin(cx.toFloat(), cy.toFloat())
                    },
            )
            Canvas(Modifier.fillMaxSize().clickable(onClick = onTap)) {
                drawIntoCanvas { painter.draw(it.nativeCanvas, state.time, size.width.toInt(), size.height.toInt()) }
            }
        }
    }
}

@Composable
private fun TopBar(name: String, onClose: () -> Unit, onRename: () -> Unit, onNext: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = EdityColors.Cream) }
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onRename).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                name.ifBlank { "New project" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Rename", tint = EdityColors.Muted)
        }
        Text("1080p", style = MaterialTheme.typography.labelLarge, color = EdityColors.Muted, modifier = Modifier.padding(horizontal = 12.dp))
        Row(
            Modifier.clip(CircleShape).background(EdityColors.Golden).clickable(onClick = onNext).padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Next", style = MaterialTheme.typography.labelLarge, color = EdityColors.Navy)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = EdityColors.Navy)
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pause" else "Play",
            tint = EdityColors.Cream,
            modifier = Modifier.size(32.dp),
        )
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
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayButton(playing, onPlay)
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Format.time(time), style = MaterialTheme.typography.labelLarge)
            Text(Format.time(duration), style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onUndo, enabled = canUndo) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (canUndo) EdityColors.Cream else EdityColors.Line)
        }
        IconButton(onClick = onRedo, enabled = canRedo) {
            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", tint = if (canRedo) EdityColors.Cream else EdityColors.Line)
        }
    }
}

private class Tool(val label: String, val icon: ImageVector, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
private fun ToolRow(tools: List<Tool>) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tools.forEach { tool ->
            val tint = if (tool.danger) EdityColors.Danger else EdityColors.Cream
            Column(
                Modifier.width(68.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = tool.onClick).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tool.icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                Spacer(Modifier.height(4.dp))
                Text(tool.label, style = MaterialTheme.typography.labelMedium, color = if (tool.danger) EdityColors.Danger else EdityColors.Muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EdityColors.Surface,
        title = { Text("Name this project", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                singleLine = true,
                placeholder = { Text("New project") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EdityColors.Golden, cursorColor = EdityColors.Golden),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save", color = EdityColors.Golden) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = EdityColors.Muted) } },
    )
}
