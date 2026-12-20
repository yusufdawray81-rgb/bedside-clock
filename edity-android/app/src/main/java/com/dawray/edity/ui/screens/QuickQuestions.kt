package com.dawray.edity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dawray.edity.style.EditAnswers
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors

/**
 * A few quick taps before the AI edit: more energy or calmer, how tight,
 * how many pictures, caption size, a title or not. "Like my style" is
 * picked for each, so one tap on "Edit it" keeps the learned style as it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickQuestions(clipCount: Int, onCancel: () -> Unit, onGo: (EditAnswers) -> Unit) {
    var answers by remember { mutableStateOf(EditAnswers()) }
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = EdityColors.Surface,
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Edi(size = 44.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Quick questions", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap what you want for ${if (clipCount == 1) "this video" else "these $clipCount clips"}, or just hit Edit it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EdityColors.Muted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            EditAnswers.questions.forEach { q ->
                Text(q.text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    q.answers.forEachIndexed { i, label ->
                        val value = i - 1
                        val selected = answers.get(q.field) == value
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) EdityColors.Golden else EdityColors.SurfaceHigh)
                                .clickable { answers = answers.with(q.field, value) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) EdityColors.Navy else EdityColors.Cream,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            GoldenButton("Edit it", onClick = { onGo(answers) }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Not now", color = EdityColors.Muted)
            }
        }
    }
}
