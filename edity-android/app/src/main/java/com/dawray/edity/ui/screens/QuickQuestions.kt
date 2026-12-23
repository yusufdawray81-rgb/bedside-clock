package com.dawray.edity.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dawray.edity.style.EditAnswers
import com.dawray.edity.ui.components.EditySheet
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.components.Segmented
import com.dawray.edity.ui.components.SheetTitle
import com.dawray.edity.ui.theme.EditySpace

/**
 * A few quick taps before the AI edit: more energy or calmer, how tight,
 * how many pictures, caption size, a title or not. "Like my style" is
 * picked for each, so one tap on "Edit it" keeps the learned style as it is.
 */
@Composable
fun QuickQuestions(clipCount: Int, onCancel: () -> Unit, onGo: (EditAnswers) -> Unit) {
    EditySheet(onDismissRequest = onCancel) { QuestionsBody(clipCount, onGo) }
}

@Composable
fun QuestionsBody(clipCount: Int, onGo: (EditAnswers) -> Unit) {
    var answers by remember { mutableStateOf(EditAnswers()) }
    Column(Modifier.padding(horizontal = EditySpace.edge).navigationBarsPadding()) {
        SheetTitle("Anything different this time?", "Already set to your style for ${if (clipCount == 1) "this video" else "these $clipCount clips"}.")
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            EditAnswers.questions.forEach { q ->
                Text(q.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                Segmented(q.answers, answers.get(q.field) + 1, onSelect = { answers = answers.with(q.field, it - 1) })
            }
        }
        GoldenButton("Edit it", onClick = { onGo(answers) }, modifier = Modifier.padding(top = 24.dp, bottom = 16.dp))
    }
}
