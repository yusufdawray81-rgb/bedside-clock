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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dawray.edity.edit.TimelineOps
import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Layer
import com.dawray.edity.plan.Segment
import com.dawray.edity.ui.components.press
import com.dawray.edity.ui.theme.EdityColors
import kotlin.math.ceil
import kotlin.math.roundToInt

private val RulerH = 20.dp
private val LaneH = 32.dp
private val AddRowH = 44.dp
private val GapH = 6.dp
private val FilmH = 44.dp
private val WaveH = 20.dp
private val TileW = 32.dp
private val HandleW = 14.dp

/** Pixels per second the timeline may zoom between. */
const val MIN_PPS = 12f
const val MAX_PPS = 600f

/** How tall the whole timeline is; the editor shows a part of it and scrolls the rest. */
fun timelineHeight(plan: EditPlan): Dp =
    RulerH + FilmH + WaveH + GapH + LaneH * (TimelineOps.audioLanes(plan.audioClips).size + TimelineOps.layerLanes(plan.layers).size) + AddRowH

/**
 * The timeline: a fixed playhead in the middle, the clips on top and everything
 * laid over them (text, photos, sounds) below. Scrolling moves time under the playhead; pinching zooms.
 */
@Composable
fun TimelineView(
    state: EditorState,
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
    val lanes = remember(plan.audioClips) { TimelineOps.audioLanes(plan.audioClips) }
    val layerLanes = remember(plan.layers) { TimelineOps.layerLanes(plan.layers) }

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
                            modifier = Modifier.offset(x = xDp(starts[i])).width(wDp(seg.out - seg.`in`)).fillMaxHeight(),
                        )
                    }
                }
                Spacer(Modifier.height(GapH))
                // Text, stickers, photos and doodles; overlapping ones get their own row.
                layerLanes.forEach { lane ->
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
                lanes.forEach { lane ->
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
                Spacer(Modifier.height(AddRowH))
            }
        }

        // Fixed parts that don't scroll: "Add audio" next to the playhead, mute on the left, + on the right.
        val videoTop = RulerH
        val addRowTop = videoTop + FilmH + WaveH + GapH + LaneH * (lanes.size + layerLanes.size)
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
    val widthPx = ((seg.out - seg.`in`) * pps).toFloat()
    val tilePx = with(density) { TileW.toPx() }

    Box(
        modifier
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(EdityColors.Surface)
            .then(if (selected) Modifier.border(2.dp, EdityColors.Golden, RoundedCornerShape(9.dp)) else Modifier)
            .pointerInput(Unit) { detectTapGestures { state.selection = Selection.Clip(currentIndex) } },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(FilmH).clipToBounds()) {
                val tiles = ceil(widthPx / tilePx).toInt().coerceIn(1, 400)
                repeat(tiles) { k ->
                    val t = seg.`in` + ((k + 0.5) * tilePx) / pps
                    FilmTile(cache, uri, t)
                }
            }
            Wave(cache, uri, seg.`in`, pps, Modifier.fillMaxWidth().height(WaveH))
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
                        val delta = acc / currentPps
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
    background: @Composable () -> Unit,
) {
    val currentPps by rememberUpdatedState(pps)
    val currentMove by rememberUpdatedState(move)
    val currentLeft by rememberUpdatedState(trimLeft)
    val currentRight by rememberUpdatedState(trimRight)
    val currentSelect by rememberUpdatedState(onSelect)
    Box(
        modifier
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(color)
            .then(if (selected) Modifier.border(2.dp, EdityColors.Golden, RoundedCornerShape(9.dp)) else Modifier)
            .pointerInput(Unit) { detectTapGestures { currentSelect() } }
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
