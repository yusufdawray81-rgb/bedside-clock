package com.dawray.edity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dawray.edity.ui.theme.EdityColors

/** The one big golden button each screen gets. */
@Composable
fun GoldenButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = BigButton(text, onClick, modifier, enabled, EdityColors.Golden, EdityColors.Navy)

/** A second, calmer action next to the golden one. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = BigButton(text, onClick, modifier, enabled, EdityColors.SurfaceHigh, EdityColors.Cream)

@Composable
private fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, fill: Color, ink: Color) {
    Box(
        modifier
            .fillMaxWidth()
            .press(enabled = enabled, scale = 0.97f, onClick = onClick)
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) fill else EdityColors.SurfaceHigh)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = if (enabled) ink else EdityColors.Muted, textAlign = TextAlign.Center)
    }
}

/** Edi's words, next to Edi. */
@Composable
fun EdiSays(line: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(EdityColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(line, style = MaterialTheme.typography.bodyMedium)
    }
}
