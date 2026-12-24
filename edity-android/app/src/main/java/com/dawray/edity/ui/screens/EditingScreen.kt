package com.dawray.edity.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import com.dawray.edity.ui.components.Dawn
import com.dawray.edity.ui.theme.EditySpace
import androidx.compose.ui.unit.sp
import com.dawray.edity.ui.theme.Motion
import kotlin.math.roundToInt

/** While the AI edits: Edi rising as it gets done, what's happening now, and the steps ticking off. */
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
    // Edi comes up over the dune as the edit gets done: that's the progress bar.
    val up by animateFloatAsState((running?.progress ?: 0f).coerceIn(0f, 1f), Motion.smooth(), label = "sunrise")
    Column(Modifier.fillMaxSize().background(EdityColors.Navy).navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Dawn(
                Modifier.fillMaxWidth().height(400.dp),
                behind = {
                    Edi(Modifier.align(Alignment.BottomCenter).offset { androidx.compose.ui.unit.IntOffset(0, (if (failed != null) 4.dp else (58 - 150 * up).dp).roundToPx()) }, size = 160.dp)
                },
            ) {
                Text(
                    when {
                        failed != null -> "that didn’t\nwork"
                        running != null -> "${(running.progress * 100).roundToInt()}%"
                        else -> "starting"
                    },
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = if (failed == null) 72.sp else 46.sp, lineHeight = if (failed == null) 74.sp else 48.sp),
                    modifier = Modifier.statusBarsPadding().padding(start = EditySpace.edge, top = 28.dp),
                )
            }
            Column(Modifier.padding(horizontal = EditySpace.edge)) {
            Spacer(Modifier.height(6.dp))
            AnimatedContent(
                failed?.message ?: running?.detail ?: EdiLines.progressJoke(0),
                transitionSpec = { fadeIn(tween(220, 90)) togetherWith fadeOut(tween(90)) },
                label = "line",
            ) { line ->
                Text(line, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
            }
            Spacer(Modifier.height(16.dp))
            if (failed == null) Steps(running?.step ?: Step.entries.first())
            Spacer(Modifier.height(24.dp))
            }
        }
        if (failed != null) {
            GoldenButton("Go back", onBack, Modifier.padding(horizontal = EditySpace.edge, vertical = 16.dp))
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
                title = { Text("stop this edit?", style = MaterialTheme.typography.titleLarge) },
                text = { Text("What I've done so far won't be kept. Your clips are safe.", color = EdityColors.Muted) },
                confirmButton = { com.dawray.edity.ui.components.TextAction("Stop", { stopping = false; onStop() }, color = EdityColors.Danger) },
                dismissButton = { com.dawray.edity.ui.components.TextAction("Keep going", { stopping = false }) },
            )
        }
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
