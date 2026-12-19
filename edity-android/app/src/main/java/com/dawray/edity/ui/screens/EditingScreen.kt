package com.dawray.edity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.EdiLines
import com.dawray.edity.edit.EditJob
import com.dawray.edity.edit.EditState
import com.dawray.edity.edit.Step
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.EdiSays
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors

/** PRD screen 3: Edi animated, each pipeline step ticks off with a joke line, and a progress bar. */
@Composable
fun EditingScreen(job: EditJob, onDone: (String, Int) -> Unit, onBack: () -> Unit) {
    val state by job.state.collectAsState()
    // Long edits: keep the screen awake while Edi works.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(state) {
        (state as? EditState.Done)?.let { onDone(it.projectId, it.count) }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(EdityColors.Navy)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Edi(size = 180.dp)
        Spacer(Modifier.height(16.dp))
        when (val s = state) {
            is EditState.Running -> {
                EdiSays(s.detail)
                Spacer(Modifier.height(24.dp))
                LinearProgressIndicator(
                    progress = { s.progress },
                    color = EdityColors.Golden,
                    trackColor = EdityColors.Surface,
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                )
                Spacer(Modifier.height(24.dp))
                Steps(current = s.step)
            }
            is EditState.Failed -> {
                EdiSays("${EdiLines.failed} ${s.message}")
                Spacer(Modifier.height(24.dp))
                GoldenButton(text = "Back", onClick = { job.reset(); onBack() })
            }
            else -> EdiSays(EdiLines.progressJoke(0))
        }
    }
}

@Composable
private fun Steps(current: Step) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Step.entries.filter { it != Step.Model || current == Step.Model }.forEach { step ->
            val done = step.ordinal < current.ordinal
            val active = step == current
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier
                        .size(26.dp)
                        .background(if (done) EdityColors.Golden else EdityColors.Surface, CircleShape),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (done) Icon(Icons.Rounded.Check, contentDescription = null, tint = EdityColors.Navy, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.padding(start = 12.dp))
                Text(
                    step.label,
                    style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    color = if (done || active) EdityColors.Cream else EdityColors.Muted,
                )
            }
        }
    }
}
