package com.dawray.edity.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.EdiLines
import com.dawray.edity.edit.EditJob
import com.dawray.edity.edit.EditState
import com.dawray.edity.edit.Step
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.components.Group
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace
import com.dawray.edity.ui.theme.Motion
import kotlin.math.roundToInt

/** While the AI edits: Edi inside a ring that fills, what's happening now, and the steps ticking off. */
@Composable
fun EditingScreen(job: EditJob, onDone: (String, Int) -> Unit, onBack: () -> Unit) {
    val state by job.state.collectAsState()
    // Long edits: keep the screen awake while Edi works.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // So the notification can say when it's ready. Fine without it.
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && view.context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(state) {
        (state as? EditState.Done)?.let { onDone(it.projectId, it.count) }
    }
    EditingView(state, onStop = { job.stop(); onBack() }) { job.reset(); onBack() }
}

@Composable
fun EditingView(state: EditState, onStop: () -> Unit = {}, onBack: () -> Unit) {
    val failed = state as? EditState.Failed
    val running = state as? EditState.Running
    var stopping by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(EdityColors.Navy).safeDrawingPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Ring(if (failed != null) 0f else running?.progress ?: 0f)
            Spacer(Modifier.height(24.dp))
            Text(
                when {
                    failed != null -> "That didn't work"
                    running != null -> "${(running.progress * 100).roundToInt()}%"
                    else -> "Starting"
                },
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(6.dp))
            AnimatedContent(
                failed?.message ?: running?.detail ?: EdiLines.progressJoke(0),
                transitionSpec = { fadeIn(tween(220, 90)) togetherWith fadeOut(tween(90)) },
                label = "line",
            ) { line ->
                Text(line, style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            }
            Spacer(Modifier.height(24.dp))
            if (failed == null) Steps(running?.step ?: Step.entries.first())
            Spacer(Modifier.height(24.dp))
        }
        if (failed != null) {
            GoldenButton("Go back", onBack, Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
        } else {
            Text(
                "You can use other apps. I'll tell you when it's ready.",
                style = MaterialTheme.typography.bodySmall,
                color = EdityColors.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            com.dawray.edity.ui.components.TextAction("Stop", { stopping = true }, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp), color = EdityColors.Muted)
            if (stopping) androidx.compose.material3.AlertDialog(
                onDismissRequest = { stopping = false },
                containerColor = EdityColors.Sheet,
                title = { Text("Stop this edit?", style = MaterialTheme.typography.titleLarge) },
                text = { Text("What I've done so far won't be kept. Your clips are safe.", color = EdityColors.Muted) },
                confirmButton = { com.dawray.edity.ui.components.TextAction("Stop", { stopping = false; onStop() }, color = EdityColors.Danger) },
                dismissButton = { com.dawray.edity.ui.components.TextAction("Keep going", { stopping = false }) },
            )
        }
    }
}

@Composable
private fun Ring(progress: Float) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), Motion.smooth(), label = "ring")
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            drawArc(EdityColors.SurfaceHigh, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            if (p > 0f) drawArc(EdityColors.Golden, -90f, 360f * p, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Edi(size = 144.dp)
    }
}

@Composable
private fun Steps(current: Step) {
    Group {
        Spacer(Modifier.height(8.dp))
        Step.entries.filter { it != Step.Model || current == Step.Model }.forEach { step ->
            val done = step.ordinal < current.ordinal
            val active = step == current
            Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    when {
                        done -> Box(Modifier.fillMaxSize().clip(CircleShape).background(EdityColors.Golden), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = "Done", tint = EdityColors.Navy, modifier = Modifier.size(15.dp))
                        }
                        active -> CircularProgressIndicator(color = EdityColors.Golden, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                        else -> Box(Modifier.size(8.dp).clip(CircleShape).background(EdityColors.SurfaceTop))
                    }
                }
                Spacer(Modifier.width(EditySpace.m))
                Text(
                    step.label,
                    style = if (active) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                    color = if (done || active) EdityColors.Cream else EdityColors.Muted,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
