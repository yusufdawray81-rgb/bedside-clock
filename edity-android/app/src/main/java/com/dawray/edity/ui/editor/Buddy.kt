package com.dawray.edity.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.dawray.edity.plan.EdiTips
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace

/** Edi sitting by the timeline, with a speech bubble when Edi has something to say. */
@Composable
fun BuddyBadge(line: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Keep the words while the bubble fades out.
    var shown by remember { mutableStateOf("") }
    if (line != null) shown = line
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = line != null,
            enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
        ) {
            Box(
                Modifier
                    .widthIn(max = 220.dp)
                    .clip(RoundedCornerShape(16.dp, 16.dp, 5.dp, 16.dp))
                    .background(EdityColors.SurfaceHigh)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) { Text(shown, style = MaterialTheme.typography.bodySmall) }
        }
        Box(Modifier.press(scale = 0.88f, onClick = onClick)) {
            Edi(size = 52.dp)
        }
    }
}

private class BuddyJob(val label: String, val detail: String, val icon: ImageVector, val run: () -> Unit)

/** What Edi can do for you right now, plus a tip about this video. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuddySheet(
    plan: EditPlan,
    onRemovePauses: () -> Unit,
    onCleanSound: () -> Unit,
    onCaptions: () -> Unit,
    onTitle: () -> Unit,
    onPhotos: () -> Unit,
    onAsk: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var request by remember { mutableStateOf("") }
    fun send() {
        val text = request.trim()
        if (text.isEmpty()) return
        onDismiss()
        onAsk(text)
    }
    val tip = remember(plan) { EdiTips.tips(plan).first() }
    val jobs = listOf(
        BuddyJob("Remove pauses", "Cut the quiet gaps between sentences", Icons.Rounded.ContentCut, onRemovePauses),
        BuddyJob("Clean up my sound", "Less hiss, steady loud voice", Icons.Rounded.GraphicEq, onCleanSound),
        BuddyJob(if (plan.captions == null) "Add captions" else "Edit captions", "Words on screen, made on your phone", Icons.Rounded.ClosedCaption, onCaptions),
        BuddyJob("Find photos", "Real ones from the web that match your words", Icons.Rounded.PhotoLibrary, onPhotos),
        BuddyJob(if (plan.hook == null) "Add a title" else "Change the title", "Big text in the first seconds", Icons.Rounded.TextFields, onTitle),
    )
    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Edi(size = 64.dp)
                Spacer(Modifier.size(8.dp))
                EdiSays(tip, Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            Field(
                request,
                { request = it.take(200) },
                hint = "Ask me, like \u201Cbigger captions\u201D",
                keyboard = KeyboardOptions(imeAction = ImeAction.Send),
                actions = KeyboardActions(onSend = { send() }),
                trailing = { RoundButton(Icons.AutoMirrored.Rounded.Send, "Ask", { send() }, enabled = request.isNotBlank(), filled = false, tint = EdityColors.Golden) },
            )
            Spacer(Modifier.height(16.dp))
            Column(Modifier.clip(RoundedCornerShape(EditySpace.radius)).background(EdityColors.SurfaceHigh)) {
                jobs.forEachIndexed { i, job ->
                    if (i > 0) RowLine(start = 62.dp)
                    GroupRow(job.label, detail = job.detail, icon = job.icon, end = RowEnd.Chevron, onClick = { onDismiss(); job.run() })
                }
            }
        }
    }
}
