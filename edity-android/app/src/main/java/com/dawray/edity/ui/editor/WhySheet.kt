package com.dawray.edity.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dawray.edity.edit.Decisions
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors

/** "Why?": every choice the AI made, why it made it, and an undo for just that one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhySheet(
    plan: EditPlan,
    onUndo: (Decisions.Decision) -> Unit,
    onSeek: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val list = remember(plan) { Decisions.list(plan) }
    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle(
                "Why?",
                if (list.isEmpty()) "When I edit with AI, every choice I make shows up here, and you can undo any one of them."
                else "Everything I did, and why. Tap one to jump there, or undo just that one.",
                onDismiss,
            )
            plan.kindWhy?.let { why ->
                // What kind of video I took it for, and why (talking, voiceover or montage).
                Text(
                    why,
                    style = MaterialTheme.typography.bodyMedium,
                    color = EdityColors.Cream,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(EdityColors.SurfaceHigh).padding(12.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.toString() }) { d ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(EdityColors.SurfaceHigh)
                            .clickable(enabled = d.at != null) { d.at?.let(onSeek) }
                            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(d.title, style = MaterialTheme.typography.titleMedium)
                            Text(d.why, style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted)
                        }
                        Box(
                            Modifier
                                .padding(start = 8.dp)
                                .press { onUndo(d) }
                                .clip(CircleShape)
                                .background(EdityColors.SurfaceTop)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) { Text(d.undo, style = MaterialTheme.typography.labelLarge, color = EdityColors.Golden) }
                    }
                }
            }
        }
    }
}
