package com.dawray.edity.ui.editor

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dawray.edity.audio.Sfx
import com.dawray.edity.edit.PhotoGroup
import com.dawray.edity.edit.PhotoOps
import com.dawray.edity.edit.TimelineOps
import com.dawray.edity.edit.TitleOps
import com.dawray.edity.look.CaptionGroup
import com.dawray.edity.look.CaptionStyles
import com.dawray.edity.look.Captions
import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Layer
import com.dawray.edity.plan.Segment
import com.dawray.edity.plan.SfxCue
import com.dawray.edity.ui.components.rememberSmallImage
import com.dawray.edity.ui.components.press
import com.dawray.edity.ui.theme.EdityColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val RulerH = 20.dp
private val LaneH = 32.dp
private val PictureH = 44.dp
private val CaptionH = 30.dp
private val CueH = 32.dp
private val AddRowH = 44.dp
private val GapH = 6.dp
private val FilmH = 44.dp
private val WaveH = 20.dp
private val TileW = 32.dp
private val HandleW = 14.dp

/** Pixels per second the timeline may zoom between. */
const val MIN_PPS = 12f
const val MAX_PPS = 600f

/** Something in the pictures row: the title, or a group of photos. */
private class Shown(val group: PhotoGroup?, val start: Double, val end: Double)

/** Everything under the clips, row by row. */
class TimelineRows(plan: EditPlan) {
    private val shown = (listOfNotNull(plan.hook?.let { Shown(null, it.start, it.end) }) + PhotoOps.groups(plan).map { Shown(it, it.start, it.end) }).sortedBy { it.start }

    /** The title and photo groups; ones that overlap get their own row. */
    internal val pictures: List<List<Any>> = shown.fold(mutableListOf<MutableList<Shown>>()) { rows, s ->
        (rows.firstOrNull { it.last().end <= s.start + 0.01 } ?: mutableListOf<Shown>().also { rows += it }) += s
        rows
    }
    val captions = if (plan.captions == null) emptyList() else Captions.forStyle(Timeline(plan).words(), CaptionStyles.of(plan.captions))
    val layers = TimelineOps.layerLanes(plan.layers)
    val sounds = TimelineOps.audioLanes(plan.audioClips)

    /** Sound cues by their place in plan.sfx. A photo's own pop goes with the photo, so it isn't listed. */
    val cues = plan.sfx.withIndex().filter { (_, c) -> !(c.file == Sfx.POP && plan.overlays.any { abs(it.t - c.t) < 0.03 }) }
    val music = plan.music

    val height: Dp
        get() = RulerH + FilmH + WaveH + GapH + PictureH * pictures.size + LaneH * (layers.size + sounds.size) +
            (if (captions.isEmpty()) 0.dp else CaptionH) + (if (cues.isEmpty()) 0.dp else CueH) + (if (music == null) 0.dp else LaneH) + AddRowH
}

/**
 * The timeline: a fixed playhead in the middle, the clips on top and everything
 * laid over them (text, photos, sounds) below. Scrolling moves time under the playhead; pinching zooms.
 */
@Composable
fun TimelineView(
    state: EditorState,
    rows: TimelineRows,
    cache: MediaCache,
    pps: Float,
    onPps: (Float) -> Unit,
    scroll: ScrollState,
    onTouch: () -> Unit,
    onAddAudio: () -> Unit,
    onAddClips: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = state.plan
    val density = LocalDensity.current
    val currentPps by rememberUpdatedState(pps)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                // Any touch pauses playback; two fingers zoom (and don't scroll).
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onTouch()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) onPps((currentPps * zoom).coerceIn(MIN_PPS, MAX_PPS))
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val half = maxWidth / 2
        val halfPx = with(density) { half.toPx() }
        val contentPx = (plan.duration * pps).toFloat()
        val totalWidth = with(density) { (halfPx * 2 + contentPx).toDp() }
        fun xDp(seconds: Double): Dp = with(density) { (halfPx + seconds * pps).toFloat().toDp() }
        fun wDp(seconds: Double): Dp = with(density) { (seconds * pps).toFloat().toDp() }

        Box(Modifier.horizontalScroll(scroll)) {
            Column(
                Modifier
                    .width(totalWidth)
                    .pointerInput(Unit) { detectTapGestures { state.selection = null } },
            ) {
                Ruler(halfPx, pps, plan.duration, Modifier.fillMaxWidth().height(RulerH))
                Box(Modifier.fillMaxWidth().height(FilmH + WaveH)) {
                    val starts = TimelineOps.starts(plan)
                    plan.segments.forEachIndexed { i, seg ->
                        val uri = plan.sources.firstOrNull { it.id == seg.src }?.uri ?: return@forEachIndexed
                        ClipBox(
                            state = state,
                            index = i,
                            seg = seg,
                            uri = uri,
                            cache = cache,
                            pps = pps,
                            modifier = Modifier.offset(x = xDp(starts[i])).width(wDp(seg.length)).fillMaxHeight(),
                        )
                    }
                }
                Spacer(Modifier.height(GapH))
                // Text, stickers, photos and doodles; overlapping ones get their own row.
                rows.pictures.forEach { row ->
                    Box(Modifier.fillMaxWidth().height(PictureH).padding(vertical = 2.dp)) {
                        row.forEach { s ->
                            s as Shown
                            val at = Modifier.offset(x = xDp(s.start)).width(wDp(s.end - s.start)).fillMaxHeight()
                            if (s.group == null) TitleBox(state, pps, at) else key(s.group.first) { PhotosBox(state, s.group, pps, at) }
                        }
                    }
                }
                if (rows.captions.isNotEmpty()) CaptionStrip(state, rows.captions, halfPx, pps, Modifier.fillMaxWidth().height(CaptionH).padding(vertical = 2.dp))
                rows.layers.forEach { lane ->
                    Box(Modifier.fillMaxWidth().height(LaneH).padding(vertical = 2.dp)) {
                        lane.forEach { layer ->
                            LayerBox(
                                state = state,
                                layer = layer,
                                pps = pps,
                                modifier = Modifier.offset(x = xDp(layer.start)).width(wDp(layer.length)).fillMaxHeight(),
                            )
                        }
                    }
                }
                // Sounds on the audio track; overlapping ones get their own row.
                rows.sounds.forEach { lane ->
                    Box(Modifier.fillMaxWidth().height(LaneH).padding(vertical = 2.dp)) {
                        lane.forEach { clip ->
                            SoundBox(
                                state = state,
                                clip = clip,
                                cache = cache,
                                pps = pps,
                                modifier = Modifier.offset(x = xDp(clip.start)).width(wDp(clip.length)).fillMaxHeight(),
                            )
                        }
                    }
                }
                if (rows.cues.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth().height(CueH).padding(vertical = 2.dp)) {
                        rows.cues.forEach { (i, c) -> key(i) { CueDot(state, i, c, pps, Modifier.offset(x = xDp(c.t))) } }
                    }
                }
                rows.music?.let { m ->
                    val on = state.selection == Selection.Music
                    Box(
                        Modifier.height(LaneH).padding(vertical = 2.dp).offset(x = half).width(wDp(plan.duration)).fillMaxHeight()
                            .clip(RoundedCornerShape(9.dp)).background(EdityColors.Golden.copy(alpha = 0.18f))
                            .then(if (on) Modifier.border(2.dp, EdityColors.Golden, RoundedCornerShape(9.dp)) else Modifier)
                            .clickable { state.selection = Selection.Music },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = EdityColors.Golden, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(m.name.ifBlank { "Music" }, style = MaterialTheme.typography.labelMedium, color = EdityColors.Cream, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(AddRowH))
            }
        }

        // Fixed parts that don't scroll: "Add audio" next to the playhead, mute on the left, + on the right.
        val videoTop = RulerH
        val addRowTop = rows.height - AddRowH
        Row(
            Modifier
                .offset(x = half + 6.dp, y = addRowTop)
                .height(AddRowH)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAddAudio)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = EdityColors.Muted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add audio", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
        }
        Box(
            Modifier
                .offset(y = videoTop)
                .padding(start = 8.dp)
                .size(40.dp, FilmH + WaveH)
                .clip(RoundedCornerShape(12.dp))
                .background(EdityColors.Navy.copy(alpha = 0.85f))
                .clickable(onClick = onToggleMute),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (plan.videoVolume == 0.0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (plan.videoVolume == 0.0) "Turn clip sound on" else "Mute clip sound",
                tint = if (plan.videoVolume == 0.0) EdityColors.Golden else EdityColors.Muted,
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-12).dp, y = videoTop + (FilmH + WaveH - 44.dp) / 2)
                .size(44.dp)
                .press(scale = 0.9f, onClick = onAddClips)
                .clip(CircleShape)
                .background(EdityColors.Cream),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add clips", tint = EdityColors.Navy)
        }

        // The playhead.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(2.dp)
                .height(addRowTop + AddRowH - 6.dp)
                .background(EdityColors.Cream),
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(10.dp)
                .clip(CircleShape)
                .background(EdityColors.Golden),
        )
    }
}

/** Second ticks, with a label every few seconds depending on zoom. */
@Composable
private fun Ruler(startPx: Float, pps: Float, duration: Double, modifier: Modifier) {
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = EdityColors.Muted.toArgb() }
    }
    val density = LocalDensity.current
    Canvas(modifier) {
        paint.textSize = with(density) { 10.dp.toPx() }
        val labelEvery = listOf(1, 2, 5, 10, 30, 60).firstOrNull { it * pps >= 56 * density.density } ?: 60
        val tickEvery = if (pps >= 30 * density.density) 1 else labelEvery
        var s = 0
        while (s <= duration + 0.001) {
            val x = startPx + s * pps
            if (s % labelEvery == 0) {
                drawIntoCanvas { it.nativeCanvas.drawText(com.dawray.edity.data.Format.time(s.toDouble()), x + 4, size.height * 0.6f, paint) }
                drawLine(EdityColors.Muted, Offset(x, size.height * 0.2f), Offset(x, size.height), 1f)
            } else if (s % tickEvery == 0) {
                drawLine(EdityColors.Line, Offset(x, size.height * 0.6f), Offset(x, size.height), 1f)
            }
            s++
        }
    }
}

/** One clip on the video track: filmstrip on top, its sound wave below. Handles trim it when selected. */
@Composable
private fun ClipBox(state: EditorState, index: Int, seg: Segment, uri: String, cache: MediaCache, pps: Float, modifier: Modifier) {
    val selected = (state.selection as? Selection.Clip)?.index == index
    val density = LocalDensity.current
    val currentPps by rememberUpdatedState(pps)
    val currentIndex by rememberUpdatedState(index)
    val widthPx = (seg.length * pps).toFloat()
    val tilePx = with(density) { TileW.toPx() }

    Box(
        modifier
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(EdityColors.Surface)
            .then(if (selected) Modifier.border(2.dp, EdityColors.Golden, RoundedCornerShape(9.dp)) else Modifier)
            .semantics {
                contentDescription = "Clip ${index + 1}, ${"%.1f".format(seg.length)} seconds"
                this.selected = selected
                onClick { state.selection = Selection.Clip(currentIndex); true }
            }
            .pointerInput(Unit) { detectTapGestures { state.selection = Selection.Clip(currentIndex) } },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(FilmH).clipToBounds()) {
                val tiles = ceil(widthPx / tilePx).toInt().coerceIn(1, 400)
                repeat(tiles) { k ->
                    val t = seg.`in` + ((k + 0.5) * tilePx) / pps * seg.speed
                    FilmTile(cache, uri, t)
                }
            }
            Wave(cache, uri, seg.`in`, (pps / seg.speed).toFloat(), Modifier.fillMaxWidth().height(WaveH))
        }
        if (seg.speed != 1.0) {
            Text(
                speedLabel(seg.speed),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.align(Alignment.TopStart).padding(start = if (selected) HandleW + 4.dp else 4.dp, top = 4.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        if (selected) {
            fun handle(left: Boolean) = Modifier
                .width(HandleW)
                .fillMaxHeight()
                .background(EdityColors.Golden)
                .pointerInput(left) {
                    var start: EditPlan? = null
                    var acc = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { start = state.committed; acc = 0f },
                        onDragEnd = { state.commit(state.plan) },
                        onDragCancel = { state.cancelPreview() },
                    ) { change, dx ->
                        change.consume()
                        acc += dx
                        val p = start ?: return@detectHorizontalDragGestures
                        val s = p.segments.getOrNull(currentIndex) ?: return@detectHorizontalDragGestures
                        val delta = acc / currentPps * s.speed
                        state.preview(
                            if (left) TimelineOps.trim(p, currentIndex, s.`in` + delta, s.out)
                            else TimelineOps.trim(p, currentIndex, s.`in`, s.out + delta),
                        )
                    }
                }
            Box(handle(true).align(Alignment.CenterStart), contentAlignment = Alignment.Center) { Grip() }
            Box(handle(false).align(Alignment.CenterEnd), contentAlignment = Alignment.Center) { Grip() }
        }
    }
}

@Composable
private fun Grip() {
    Box(Modifier.size(3.dp, 18.dp).clip(CircleShape).background(EdityColors.Navy))
}

@Composable
private fun FilmTile(cache: MediaCache, uri: String, t: Double) {
    val frame by produceState<ImageBitmap?>(null, uri, Math.round(t * 2)) { value = cache.frame(uri, t) }
    Box(Modifier.width(TileW).fillMaxHeight().background(EdityColors.SurfaceHigh)) {
        frame?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** A sound wave drawn from [from] seconds into the file, at [pps] pixels per second. */
@Composable
private fun Wave(cache: MediaCache, uri: String, from: Double, pps: Float, modifier: Modifier, color: Color = EdityColors.Golden) {
    val peaks by produceState(FloatArray(0), uri) { value = cache.peaks(uri) }
    Canvas(modifier.background(EdityColors.Navy.copy(alpha = 0.35f))) {
        if (peaks.isEmpty()) return@Canvas
        val step = 3f
        var x = 0f
        while (x < size.width) {
            val idx = ((from + x / pps) * MediaCache.PEAKS_PER_SECOND).roundToInt()
            val v = peaks.getOrElse(idx) { 0f }
            val h = (v * size.height * 0.9f).coerceAtLeast(1f)
            drawRect(color, Offset(x, (size.height - h) / 2), Size(step - 1f, h))
            x += step
        }
    }
}

/** A sound on the audio track. When selected: drag it to move, handles to trim. */
@Composable
private fun SoundBox(state: EditorState, clip: AudioClip, cache: MediaCache, pps: Float, modifier: Modifier) {
    val id = clip.id
    ItemBox(
        state = state,
        selected = (state.selection as? Selection.Sound)?.id == id,
        onSelect = { state.selection = Selection.Sound(id) },
        pps = pps,
        color = EdityColors.Golden.copy(alpha = 0.18f),
        move = { p, d -> p.audioClips.firstOrNull { it.id == id }?.let { TimelineOps.moveAudio(p, id, it.start + d) } ?: p },
        trimLeft = { p, d -> p.audioClips.firstOrNull { it.id == id }?.let { TimelineOps.trimAudio(p, id, it.`in` + d, it.out) } ?: p },
        trimRight = { p, d -> p.audioClips.firstOrNull { it.id == id }?.let { TimelineOps.trimAudio(p, id, it.`in`, it.out + d) } ?: p },
        label = clip.name,
        modifier = modifier,
    ) {
        Wave(cache, clip.uri, clip.`in`, pps, Modifier.fillMaxSize(), EdityColors.Golden.copy(alpha = 0.55f))
    }
}

/** Text, a sticker, a photo or a doodle on the layers track. */
@Composable
private fun LayerBox(state: EditorState, layer: Layer, pps: Float, modifier: Modifier) {
    val id = layer.id
    val label = when (layer.kind) {
        Layer.TEXT -> layer.text.replace('\n', ' ').ifBlank { "Text" }
        Layer.STICKER -> layer.text
        Layer.PHOTO -> "Photo"
        else -> "Doodle"
    }
    ItemBox(
        state = state,
        selected = (state.selection as? Selection.Layer)?.id == id,
        onSelect = { state.selection = Selection.Layer(id) },
        pps = pps,
        color = if (layer.kind == Layer.TEXT) EdityColors.Cream.copy(alpha = 0.16f) else EdityColors.SurfaceHigh,
        move = { p, d -> p.layers.firstOrNull { it.id == id }?.let { TimelineOps.moveLayer(p, id, it.start + d) } ?: p },
        trimLeft = { p, d -> p.layers.firstOrNull { it.id == id }?.let { TimelineOps.timeLayer(p, id, it.start + d, it.end) } ?: p },
        trimRight = { p, d -> p.layers.firstOrNull { it.id == id }?.let { TimelineOps.timeLayer(p, id, it.start, it.end + d) } ?: p },
        label = label,
        modifier = modifier,
    ) {}
}

/** The big title: drag it along, or its ends to change how long it stays. */
@Composable
private fun TitleBox(state: EditorState, pps: Float, modifier: Modifier) {
    ItemBox(
        state = state,
        selected = state.selection == Selection.Title,
        onSelect = { state.selection = Selection.Title },
        pps = pps,
        color = EdityColors.Cream.copy(alpha = 0.16f),
        move = { p, d -> TitleOps.move(p, (p.hook?.start ?: 0.0) + d) },
        trimLeft = { p, d -> p.hook?.let { TitleOps.time(p, it.start + d, it.end) } ?: p },
        trimRight = { p, d -> p.hook?.let { TitleOps.time(p, it.start, it.end + d) } ?: p },
        label = state.plan.hook?.text.orEmpty(),
        modifier = modifier,
    ) {}
}

/** Photos that show together, with little pictures of them. Tap one to pick it; drag or trim them all. */
@Composable
private fun PhotosBox(state: EditorState, group: PhotoGroup, pps: Float, modifier: Modifier) {
    val i = group.first
    val members by rememberUpdatedState(group.members)
    val picked = (state.selection as? Selection.Photo)?.index
    fun span(p: EditPlan) = PhotoOps.groupOf(p, i)
    ItemBox(
        state = state,
        selected = picked in group.members,
        onSelect = { state.selection = Selection.Photo(i) },
        onSelectAt = { x -> state.selection = Selection.Photo(members[(x * members.size).toInt().coerceIn(members.indices)]) },
        pps = pps,
        color = EdityColors.SurfaceHigh,
        move = { p, d -> span(p)?.let { PhotoOps.move(p, i, it.start + d) } ?: p },
        trimLeft = { p, d -> span(p)?.let { PhotoOps.time(p, i, it.start + d, it.end) } ?: p },
        trimRight = { p, d -> span(p)?.let { PhotoOps.time(p, i, it.start, it.end + d) } ?: p },
        label = "",
        description = if (group.members.size == 1) "Photo" else "${group.members.size} photos",
        modifier = modifier,
    ) {
        Row(Modifier.fillMaxSize()) {
            group.members.forEach { k ->
                val o = state.plan.overlays.getOrNull(k) ?: return@forEach
                val image = rememberSmallImage(java.io.File(state.dir, o.file))
                Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 0.5.dp).background(EdityColors.SurfaceTop)) {
                    image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    if (picked == k && group.members.size > 1) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).background(EdityColors.Golden))
                }
            }
        }
    }
}

/** All the captions in one strip, drawn in one go so long videos stay smooth. Tap one to pick it. */
@Composable
private fun CaptionStrip(state: EditorState, captions: List<CaptionGroup>, startPx: Float, pps: Float, modifier: Modifier) {
    val density = LocalDensity.current
    val paint = remember { android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = EdityColors.Cream.toArgb() } }
    val list by rememberUpdatedState(captions)
    val currentPps by rememberUpdatedState(pps)
    val picked = (state.selection as? Selection.Caption)?.word
    Canvas(
        modifier
            .semantics { contentDescription = "Caption row" }
            .pointerInput(startPx) {
                detectTapGestures { p ->
                    val t = (p.x - startPx) / currentPps
                    state.selection = list.firstOrNull { t >= it.start && t < it.end }?.let { Selection.Caption(it.words.first().index) }
                }
            },
    ) {
        paint.textSize = with(density) { 11.dp.toPx() }
        val gap = 1.dp.toPx()
        val r = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx())
        for (c in captions) {
            val x = startPx + (c.start * pps).toFloat() + gap
            val w = ((c.end - c.start) * pps).toFloat() - gap * 2
            if (w <= 1f) continue
            val on = c.words.first().index == picked
            drawRoundRect(EdityColors.SurfaceHigh, Offset(x, 0f), Size(w, size.height), r)
            if (on) drawRoundRect(EdityColors.Golden, Offset(x + gap, gap), Size(w - gap * 2, size.height - gap * 2), r, style = androidx.compose.ui.graphics.drawscope.Stroke(gap * 2))
            val room = w - 10.dp.toPx()
            if (room > 12.dp.toPx()) {
                val text = android.text.TextUtils.ellipsize(c.text, paint, room, android.text.TextUtils.TruncateAt.END).toString()
                clipRect(x, 0f, x + w, size.height) {
                    drawIntoCanvas { it.nativeCanvas.drawText(text, x + 5.dp.toPx(), size.height / 2 + paint.textSize * 0.36f, paint) }
                }
            }
        }
    }
}

/** One sound cue (a whoosh, a ding): tap to pick it, drag to move it. */
@Composable
private fun CueDot(state: EditorState, index: Int, cue: SfxCue, pps: Float, modifier: Modifier) {
    val on = (state.selection as? Selection.Cue)?.index == index
    val currentPps by rememberUpdatedState(pps)
    val name = com.dawray.edity.presets.PresetLibrary.sfx.firstOrNull { it.id == cue.file }?.name ?: "Sound"
    Row(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .background(if (on) EdityColors.Golden else EdityColors.Golden.copy(alpha = 0.18f))
            .pointerInput(index) { detectTapGestures { state.selection = Selection.Cue(index) } }
            .then(
                if (!on) Modifier else Modifier.dragging(state) { p, dx ->
                    p.copy(sfx = p.sfx.mapIndexed { k, c -> if (k == index) c.copy(t = (c.t + dx / currentPps).coerceIn(0.0, p.duration)) else c })
                },
            )
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.GraphicEq, contentDescription = "$name sound", tint = if (on) EdityColors.Navy else EdityColors.Golden, modifier = Modifier.size(15.dp))
        if (on) Text(name, style = MaterialTheme.typography.labelMedium, color = EdityColors.Navy, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
    }
}

/**
 * Something on a track that can be selected, dragged along the timeline, and
 * trimmed by its handles. [move] and friends get the plan from before the drag
 * and how many seconds the finger has moved.
 */
@Composable
private fun ItemBox(
    state: EditorState,
    selected: Boolean,
    onSelect: () -> Unit,
    pps: Float,
    color: Color,
    move: (EditPlan, Double) -> EditPlan,
    trimLeft: (EditPlan, Double) -> EditPlan,
    trimRight: (EditPlan, Double) -> EditPlan,
    label: String,
    modifier: Modifier,
    /** Said by screen readers when there's no [label]. */
    description: String = label,
    /** Told where along the box the tap was, 0 to 1. */
    onSelectAt: ((Float) -> Unit)? = null,
    background: @Composable () -> Unit,
) {
    val currentPps by rememberUpdatedState(pps)
    val currentMove by rememberUpdatedState(move)
    val currentLeft by rememberUpdatedState(trimLeft)
    val currentRight by rememberUpdatedState(trimRight)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentSelectAt by rememberUpdatedState(onSelectAt)
    Box(
        modifier
            .semantics { contentDescription = description }
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(color)
            .then(if (selected) Modifier.border(2.dp, EdityColors.Golden, RoundedCornerShape(9.dp)) else Modifier)
            .pointerInput(Unit) { detectTapGestures { p -> currentSelectAt?.invoke(p.x / size.width) ?: currentSelect() } }
            .then(if (!selected) Modifier else Modifier.dragging(state) { p, dx -> currentMove(p, (dx / currentPps).toDouble()) }),
    ) {
        background()
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = EdityColors.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = if (selected) 18.dp else 8.dp),
        )
        if (selected) {
            Box(
                Modifier.align(Alignment.CenterStart).width(HandleW).fillMaxHeight().background(EdityColors.Golden)
                    .dragging(state) { p, dx -> currentLeft(p, (dx / currentPps).toDouble()) },
                contentAlignment = Alignment.Center,
            ) { Grip() }
            Box(
                Modifier.align(Alignment.CenterEnd).width(HandleW).fillMaxHeight().background(EdityColors.Golden)
                    .dragging(state) { p, dx -> currentRight(p, (dx / currentPps).toDouble()) },
                contentAlignment = Alignment.Center,
            ) { Grip() }
        }
    }
}

/** Horizontal drag that previews [change] live and commits it when the finger lifts. */
private fun Modifier.dragging(state: EditorState, change: (EditPlan, Float) -> EditPlan): Modifier = pointerInput(Unit) {
    var start: EditPlan? = null
    var acc = 0f
    detectHorizontalDragGestures(
        onDragStart = { start = state.committed; acc = 0f },
        onDragEnd = { state.commit(state.plan) },
        onDragCancel = { state.cancelPreview() },
    ) { c, dx ->
        c.consume()
        acc += dx
        start?.let { state.preview(change(it, acc)) }
    }
}
