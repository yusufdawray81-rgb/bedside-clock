package com.dawray.edity.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.presets.PresetLibrary
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors

@Composable
private fun PresetTile(title: String, blurb: String?, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) EdityColors.Golden.copy(alpha = 0.18f) else EdityColors.SurfaceHigh)
            .border(if (selected) 2.dp else 0.dp, if (selected) EdityColors.Golden else EdityColors.SurfaceHigh, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = if (selected) EdityColors.Golden else EdityColors.Cream)
        if (blurb != null) {
            Spacer(Modifier.height(2.dp))
            Text(blurb, style = MaterialTheme.typography.labelSmall, color = EdityColors.Muted, maxLines = 2)
        }
    }
}

/** Pick a transition, then put it on every cut, at the playhead, or let Edi choose. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransitionsSheet(
    plan: EditPlan,
    onEveryCut: (String) -> Unit,
    onHere: (String) -> Unit,
    onAuto: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by remember { mutableStateOf(plan.transitions.firstOrNull()?.kind ?: "zoom_in") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = EdityColors.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Transitions", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            val count = plan.transitions.size
            Text(
                if (count == 0) "Free, made in the app. Each one has its own sound." else "$count in this video. Tap a cut to see it.",
                style = MaterialTheme.typography.bodyMedium,
                color = EdityColors.Muted,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetLibrary.transitions.filter { it.id != "cut" }.forEach { t ->
                    val sound = t.sound?.let { PresetLibrary.sfxById(it)?.name }
                    PresetTile(t.name, sound?.let { "+ $it" }, kind == t.id) { kind = t.id }
                }
            }
            Spacer(Modifier.height(16.dp))
            GoldenButton("Put on every cut", onClick = { onEveryCut(kind) }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onHere(kind) }) { Text("At the playhead", color = EdityColors.Golden) }
                TextButton(onClick = onAuto) { Text("Edi picks", color = EdityColors.Golden) }
                if (count > 0) TextButton(onClick = onClear) { Text("Remove all", color = EdityColors.Danger) }
            }
        }
    }
}

/** Film looks laid over the whole video. Tap to turn each on or off. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LooksSheet(plan: EditPlan, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = EdityColors.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Film looks", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text("Free overlays, drawn by the app. Mix as many as you like.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetLibrary.looks.forEach { l -> PresetTile(l.name, l.blurb, l.id in plan.looks) { onToggle(l.id) } }
            }
        }
    }
}
