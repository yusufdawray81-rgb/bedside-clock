package com.dawray.edity.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors

@Composable
private fun PresetTile(width: androidx.compose.ui.unit.Dp, title: String, blurb: String?, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .press(onClick = onClick)
            .width(width)
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) EdityColors.Golden.copy(alpha = 0.18f) else EdityColors.SurfaceHigh)
            .border(2.dp, if (selected) EdityColors.Golden else EdityColors.SurfaceHigh, RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (selected) EdityColors.Golden else EdityColors.Cream)
        if (blurb != null) {
            Spacer(Modifier.height(2.dp))
            Text(blurb, style = MaterialTheme.typography.labelSmall, color = EdityColors.Muted, maxLines = 3)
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
    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            val count = plan.transitions.size
            SheetTitle("Transitions", if (count == 0) "Each one comes with its own sound." else "$count in this video.")
            Tiles(3, Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) { w ->
                PresetLibrary.transitions.filter { it.id != "cut" }.forEach { t ->
                    val sound = t.sound?.let { PresetLibrary.sfxById(it)?.name }
                    PresetTile(w, t.name, sound?.let { "+ $it" }, kind == t.id) { kind = t.id }
                }
            }
            Spacer(Modifier.height(16.dp))
            GoldenButton("Put on every cut", onClick = { onEveryCut(kind) }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextAction("At the playhead", { onHere(kind) }, color = EdityColors.Golden)
                TextAction("Edi picks", onAuto, color = EdityColors.Golden)
                if (count > 0) TextAction("Remove all", onClear, color = EdityColors.Danger)
            }
        }
    }
}

/** Film looks laid over the whole video. Tap to turn each on or off. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LooksSheet(plan: EditPlan, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Film looks", "Mix as many as you like.", onDismiss)
            Tiles(3, Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) { w ->
                PresetLibrary.looks.forEach { l -> PresetTile(w, l.name, l.blurb, l.id in plan.looks) { onToggle(l.id) } }
            }
        }
    }
}
