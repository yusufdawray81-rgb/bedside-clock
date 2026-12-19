package com.dawray.edity.ui.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dawray.edity.edit.ScriptOps
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors

/**
 * Edit by script: every word you say, in order. Tap words to pick them and cut
 * them out of the video, like editing a document. Long-press a word to jump there.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ScriptSheet(
    plan: EditPlan,
    onCut: (List<ScriptOps.ScriptWord>, Set<Int>) -> Unit,
    onSeek: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val words = remember(plan.words, plan.segments) { ScriptOps.words(plan) }
    val fillers = remember(words) { ScriptOps.fillers(words, plan) }
    var picked by remember(words) { mutableStateOf(emptySet<Int>()) }
    var rangeMode by remember { mutableStateOf(false) }
    var rangeStart by remember(words) { mutableStateOf<Int?>(null) }
    // Paragraphs: a new one after each sentence ends.
    val paragraphs = remember(words) {
        val out = mutableListOf<MutableList<Int>>(mutableListOf())
        words.forEachIndexed { i, w ->
            out.last() += i
            val t = w.text.trimEnd()
            if (t.endsWith(".") || t.endsWith("?") || t.endsWith("!")) out += mutableListOf<Int>()
        }
        out.filter { it.isNotEmpty() }
    }

    fun tap(i: Int) {
        if (rangeMode) {
            val a = rangeStart
            if (a == null) {
                rangeStart = i
                picked = picked + i
            } else {
                picked = picked + (minOf(a, i)..maxOf(a, i)).toSet()
                rangeStart = null
            }
        } else {
            picked = if (i in picked) picked - i else picked + i
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = EdityColors.Surface,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Script", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Done", color = EdityColors.Golden, style = MaterialTheme.typography.labelLarge) }
            }
            if (words.isEmpty()) {
                Text("I didn't hear any words in this video.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
            } else {
            Text(
                if (rangeMode) "Tap the first word, then the last. Everything between gets picked."
                else "Tap words to cut them. Hold a word to jump there.",
                style = MaterialTheme.typography.labelMedium,
                color = EdityColors.Muted,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Pick a range", rangeMode) { rangeMode = !rangeMode; rangeStart = null }
                if (fillers.isNotEmpty()) Pill("Pick ${fillers.size} um${if (fillers.size == 1) "" else "s"}", false) { picked = picked + fillers }
                if (picked.isNotEmpty()) Pill("Clear", false) { picked = emptySet(); rangeStart = null }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                paragraphs.forEach { para ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        para.forEach { i ->
                            val w = words[i]
                            val on = i in picked
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (on) EdityColors.Danger.copy(alpha = 0.22f) else EdityColors.SurfaceHigh)
                                    .combinedClickable(onClick = { tap(i) }, onLongClick = { onSeek(w.start) })
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    w.text.trim(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (on) EdityColors.Danger else EdityColors.Cream,
                                    textDecoration = if (on) TextDecoration.LineThrough else null,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            GoldenButton(
                text = if (picked.isEmpty()) "Pick words to cut" else "Cut ${picked.size} word${if (picked.size == 1) "" else "s"}",
                enabled = picked.isNotEmpty(),
                onClick = {
                    onCut(words, picked)
                    picked = emptySet()
                    rangeStart = null
                },
            )
            }
        }
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) EdityColors.Golden else EdityColors.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) EdityColors.Navy else EdityColors.Cream)
    }
}
