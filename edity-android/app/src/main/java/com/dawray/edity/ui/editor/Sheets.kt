package com.dawray.edity.ui.editor

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.dawray.edity.edit.Exporter
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolumeSheet(title: String, max: Double, value: Double, onDismiss: () -> Unit, onDone: (Double) -> Unit) {
    var v by remember { mutableFloatStateOf(value.toFloat()) }
    ModalBottomSheet(
        onDismissRequest = { if (v.toDouble() != value) onDone(v.toDouble()); onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = EdityColors.Surface,
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${(v * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = EdityColors.Golden)
            }
            Spacer(Modifier.height(16.dp))
            Slider(
                value = v,
                onValueChange = { v = it },
                valueRange = 0f..max.toFloat(),
                colors = SliderDefaults.colors(thumbColor = EdityColors.Golden, activeTrackColor = EdityColors.Golden, inactiveTrackColor = EdityColors.Line),
            )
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
    ModalBottomSheet(
        onDismissRequest = { if (step !is ExportStep.Running) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { step !is ExportStep.Running }),
        containerColor = EdityColors.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val s = step) {
                ExportStep.Ready -> {
                    Text("Export", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("1080p · 60 fps · saved to your gallery", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                    Spacer(Modifier.height(24.dp))
                    GoldenButton(
                        text = if (state.mixing) "Mixing the sound…" else "Export",
                        enabled = !state.mixing,
                        onClick = {
                            step = ExportStep.Running(0f)
                            scope.launch {
                                step = try {
                                    val uri = Exporter(context).export(state.planForExport(), state.dir) { p ->
                                        step = ExportStep.Running(p)
                                    }
                                    state.markExported()
                                    // Learn from what you changed in an AI edit.
                                    val learned = withContext(Dispatchers.IO) {
                                        runCatching { StyleStore(context).learnFromExport(state.dir, state.committed) }.getOrNull()
                                    }
                                    ExportStep.Done(uri, learned)
                                } catch (e: Exception) {
                                    ExportStep.Failed(e.message ?: "Something went wrong.")
                                }
                            }
                        },
                    )
                }
                is ExportStep.Running -> {
                    Text("Exporting… ${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { s.progress },
                        color = EdityColors.Golden,
                        trackColor = EdityColors.Line,
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Keep Edity open until it's done.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                }
                is ExportStep.Done -> {
                    Edi(size = 96.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("Saved to your gallery. Go post it.", style = MaterialTheme.typography.titleMedium)
                    s.learned?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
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
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Back to editing", color = EdityColors.Cream) }
                }
                is ExportStep.Failed -> {
                    Text("That export didn't work.", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldenButton("Try again", onClick = { step = ExportStep.Ready })
                    }
                }
            }
        }
    }
}
