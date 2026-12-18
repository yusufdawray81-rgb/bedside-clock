package com.dawray.edity.ui.screens

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.dawray.edity.data.EdiLines
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.edit.Exporter
import com.dawray.edity.edit.Projects
import com.dawray.edity.edit.segmentItem
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.ui.components.EdiSays
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.launch

/** PRD screen 4 (Phase 2 version): full-screen player of the cut, and Export. */
@OptIn(UnstableApi::class)
@Composable
fun PreviewScreen(projectId: String, store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val projects = remember { Projects(context) }
    val project = remember(projectId) { projects.load(projectId) }
    if (project == null) {
        Column(Modifier.fillMaxSize().background(EdityColors.Navy).safeDrawingPadding().padding(24.dp)) {
            EdiSays("I can't find that edit any more.")
            Spacer(Modifier.height(16.dp))
            GoldenButton(text = "Back", onClick = onBack)
        }
        return
    }
    val plan = project.plan
    val player = remember(projectId) { buildPlayer(context, plan) }
    DisposableEffect(player) { onDispose { player.release() } }

    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var message by remember { mutableStateOf(EdiLines.done + " " + summary(plan)) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    DisposableEffect(exporting) {
        view.keepScreenOn = exporting
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(EdityColors.Navy).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = EdityColors.Cream)
                }
            }
            Column(Modifier.padding(20.dp)) {
                EdiSays(message)
                Spacer(Modifier.height(14.dp))
                if (exporting) {
                    Text("Exporting… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        color = EdityColors.Golden,
                        trackColor = EdityColors.Surface,
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                    )
                } else {
                    GoldenButton(
                        text = "Export",
                        onClick = {
                            exporting = true
                            progress = 0f
                            player.pause()
                            scope.launch {
                                message = try {
                                    Exporter(context).export(plan, store.prefs.exportFps) { progress = it }
                                    projects.markExported(projectId)
                                    EdiLines.exported
                                } catch (e: Exception) {
                                    "${EdiLines.failed} Export failed: ${e.message}"
                                }
                                exporting = false
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun buildPlayer(context: Context, plan: EditPlan): ExoPlayer =
    ExoPlayer.Builder(context).build().apply {
        setMediaItems(plan.segments.indices.map { segmentItem(plan, it) })
        prepare()
        playWhenReady = true
    }

private fun summary(plan: EditPlan): String {
    val raw = plan.sources.sumOf { it.duration }
    val cut = plan.words.count { it.cut != null }
    val saved = (raw - plan.duration).coerceAtLeast(0.0)
    return "Cut ${"%.0f".format(saved)} s and $cut filler or retake words. Now ${"%.0f".format(plan.duration)} s."
}
