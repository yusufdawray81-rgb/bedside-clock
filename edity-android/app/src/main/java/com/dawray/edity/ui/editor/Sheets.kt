package com.dawray.edity.ui.editor

import android.content.Intent
import android.net.Uri
import com.dawray.edity.style.StyleStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.dawray.edity.edit.Exporter
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolumeSheet(title: String, max: Double, value: Double, onDismiss: () -> Unit, onDone: (Double) -> Unit) {
    var v by remember { mutableFloatStateOf(value.toFloat()) }
    EditySheet(onDismissRequest = { if (v.toDouble() != value) onDone(v.toDouble()); onDismiss() }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("${(v * 100).toInt()}%", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = EdityColors.Muted)
            }
            Spacer(Modifier.height(12.dp))
            EditySlider(v, { v = it }, 0f..max.toFloat())
            Spacer(Modifier.height(16.dp))
            GoldenButton("Done", onClick = { onDone(v.toDouble()); onDismiss() })
        }
    }
}

private sealed interface ExportStep {
    data object Ready : ExportStep
    data class Running(val progress: Float) : ExportStep
    data class Done(val uri: Uri, val learned: String? = null) : ExportStep
    data class Failed(val message: String) : ExportStep
}

/** "Next": export in 1080p, save to the gallery, then share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(state: EditorState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<ExportStep>(ExportStep.Ready) }
    val view = LocalView.current
    DisposableEffect(step is ExportStep.Running) {
        view.keepScreenOn = step is ExportStep.Running
        onDispose { view.keepScreenOn = false }
    }
    EditySheet(onDismissRequest = { if (step !is ExportStep.Running) onDismiss() }, locked = step is ExportStep.Running) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val s = step) {
                ExportStep.Ready -> {
                    Text("Export", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(EdityColors.SurfaceHigh)) {
                        ExportFact("Quality", "1080p, 60 fps")
                        RowLine()
                        ExportFact("Length", com.dawray.edity.data.Format.time(state.committed.duration))
                        RowLine()
                        ExportFact("Saves to", "Your gallery")
                    }
                    Spacer(Modifier.height(20.dp))
                    GoldenButton(
                        text = if (state.mixing) "Mixing the sound…" else "Export video",
                        enabled = !state.mixing,
                        onClick = {
                            step = ExportStep.Running(0f)
                            com.dawray.edity.edit.KeepGoing.start(context, "Exporting your video")
                            scope.launch {
                                step = try {
                                    val uri = Exporter(context).export(state.planForExport(), state.dir) { p ->
                                        step = ExportStep.Running(p)
                                        com.dawray.edity.edit.KeepGoing.update(context, p, "Saving it to your gallery")
                                    }
                                    state.markExported()
                                    // Learn from what you changed in an AI edit.
                                    val learned = withContext(Dispatchers.IO) {
                                        runCatching { StyleStore(context).learnFromExport(state.dir, state.committed) }.getOrNull()
                                    }
                                    com.dawray.edity.edit.KeepGoing.finish(context, "Your video is saved", "It's in your gallery, in the Edity album.")
                                    ExportStep.Done(uri, learned)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    com.dawray.edity.edit.KeepGoing.stop(context)
                                    throw e
                                } catch (e: Exception) {
                                    com.dawray.edity.edit.KeepGoing.finish(context, "The export didn't work", e.message ?: "Something went wrong.")
                                    ExportStep.Failed(e.message ?: "Something went wrong.")
                                }
                            }
                        },
                    )
                }
                is ExportStep.Running -> {
                    Text("${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"))
                    Text("Exporting", style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted)
                    Spacer(Modifier.height(20.dp))
                    GoldBar(s.progress)
                    Spacer(Modifier.height(12.dp))
                    Text("You can use other apps. I'll tell you when it's done.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                }
                is ExportStep.Done -> {
                    Edi(size = 120.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("It's in your gallery", style = MaterialTheme.typography.headlineSmall)
                    s.learned?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(24.dp))
                    GoldenButton("Share", onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, s.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Share your video"))
                    })
                    Spacer(Modifier.height(8.dp))
                    QuietButton("Back to editing", onDismiss)
                }
                is ExportStep.Failed -> {
                    Text("That export didn't work", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                    Spacer(Modifier.height(24.dp))
                    GoldenButton("Try again", onClick = { step = ExportStep.Ready })
                }
            }
        }
    }
}

@Composable
private fun ExportFact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
    }
}
