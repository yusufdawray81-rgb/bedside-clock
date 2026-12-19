package com.dawray.edity.ui.editor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dawray.edity.data.Format
import com.dawray.edity.render.LayerColors
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.delay
import java.io.File

// ---------------- Voice ----------------

/**
 * Records a voice-over from the playhead. The video plays (silently) while you
 * talk so you can follow along; the recording lands on the audio track.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(dir: File, onStart: () -> Unit, onStop: () -> Unit, onDone: (File) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var started by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }

    fun stop(keep: Boolean) {
        val r = recorder ?: return
        recorder = null
        runCatching { r.stop() }
        r.release()
        onStop()
        val f = file
        if (keep && f != null && f.length() > 0 && elapsed > 300) onDone(f) else f?.delete()
    }

    fun start() {
        val f = File(dir, "voice-${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(128_000)
            r.setOutputFile(f.path)
            r.prepare()
            r.start()
            file = f
            recorder = r
            started = System.currentTimeMillis()
            elapsed = 0
            onStart()
        } catch (e: Exception) {
            r.release()
            error = "I couldn't use the microphone."
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else error = "I need the microphone to record. You can allow it in your phone's settings."
    }
    LaunchedEffect(recorder) {
        while (recorder != null) {
            elapsed = System.currentTimeMillis() - started
            delay(100)
        }
    }
    DisposableEffect(Unit) { onDispose { stop(keep = false) } }

    ModalBottomSheet(onDismissRequest = { stop(keep = true); onDismiss() }, containerColor = EdityColors.Surface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Voice", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                if (recorder == null) "Records from the playhead while the video plays." else "Recording… tap to stop",
                style = MaterialTheme.typography.bodyMedium,
                color = EdityColors.Muted,
            )
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(if (recorder == null) EdityColors.Golden else EdityColors.Danger)
                    .clickable {
                        if (recorder != null) {
                            stop(keep = true)
                            onDismiss()
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            start()
                        } else {
                            permission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (recorder == null) Icons.Rounded.Mic else Icons.Rounded.Stop,
                    contentDescription = if (recorder == null) "Record" else "Stop",
                    tint = EdityColors.Navy,
                    modifier = Modifier.size(40.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(Format.time(elapsed / 1000.0), style = MaterialTheme.typography.titleMedium)
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Danger)
            }
        }
    }
}

// ---------------- Doodles ----------------

private class Stroke2(val color: Color, val width: Float, val points: MutableList<Offset>)

/** Draw with your finger on a 9:16 frame. Saved as a see-through picture layer. */
@Composable
fun DoodlePad(onCancel: () -> Unit, onDone: (Bitmap?) -> Unit) {
    val strokes = remember { mutableStateListOf<Stroke2>() }
    var color by remember { mutableStateOf(Color.White) }
    var width by remember { mutableFloatStateOf(0.012f) }
    var tick by remember { mutableLongStateOf(0L) }
    var canvasSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    Column(Modifier.fillMaxSize().background(EdityColors.Navy.copy(alpha = 0.92f))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("Cancel", color = EdityColors.Muted) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo stroke", tint = EdityColors.Cream)
            }
            TextButton(onClick = {
                if (strokes.isEmpty() || canvasSize.width <= 0f) onDone(null) else onDone(render(strokes, canvasSize))
            }) { Text("Done", color = EdityColors.Golden, style = MaterialTheme.typography.labelLarge) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .padding(16.dp)
                    .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                    .border(1.dp, EdityColors.Line, RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { p -> strokes += Stroke2(color, width, mutableListOf(p)) },
                        ) { change, _ ->
                            change.consume()
                            strokes.lastOrNull()?.points?.add(change.position)
                            tick++
                        }
                    },
            ) {
                canvasSize = size
                tick // redraw while drawing
                strokes.forEach { s -> drawStroke(s, size.width) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LayerColors.forEach { hexColor ->
                val c = Color(android.graphics.Color.parseColor(hexColor))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (c == color) 3.dp else 1.dp, if (c == color) EdityColors.Golden else EdityColors.Line, CircleShape)
                        .clickable { color = c },
                )
            }
            Spacer(Modifier.weight(1f))
            listOf(0.006f, 0.012f, 0.024f).forEach { w ->
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (w == width) EdityColors.SurfaceHigh else Color.Transparent).clickable { width = w },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size((w * 600).dp).clip(CircleShape).background(EdityColors.Cream)) }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStroke(s: Stroke2, frameWidth: Float) {
    if (s.points.size == 1) {
        drawCircle(s.color, s.width * frameWidth / 2, s.points[0])
        return
    }
    val path = androidx.compose.ui.graphics.Path()
    s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
    drawPath(path, s.color, style = Stroke(width = s.width * frameWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Redraws the strokes at 1080 x 1920 on a see-through picture. */
private fun render(strokes: List<Stroke2>, size: androidx.compose.ui.geometry.Size): Bitmap {
    val w = 1080
    val h = 1920
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val sx = w / size.width
    val sy = h / size.height
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }
    strokes.forEach { s ->
        paint.color = s.color.toArgb()
        paint.strokeWidth = s.width * w
        val path = android.graphics.Path()
        s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x * sx, p.y * sy) else path.lineTo(p.x * sx, p.y * sy) }
        if (s.points.size == 1) path.lineTo(s.points[0].x * sx + 0.1f, s.points[0].y * sy)
        canvas.drawPath(path, paint)
    }
    return bmp
}

/** Plays a sound file once (Sound FX preview). */
fun playOnce(context: Context, file: File) {
    runCatching {
        android.media.MediaPlayer().apply {
            setDataSource(file.path)
            setOnCompletionListener { it.release() }
            prepare()
            start()
        }
    }
}
