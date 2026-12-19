package com.dawray.edity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dawray.edity.ui.theme.EdityColors

/** The one big golden pill button each screen gets. */
@Composable
fun GoldenButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = EdityColors.Golden,
            contentColor = EdityColors.Navy,
            disabledContainerColor = EdityColors.Surface,
            disabledContentColor = EdityColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 58.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** A speech bubble for Edi's lines. */
@Composable
fun EdiSays(line: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(EdityColors.Surface, RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(line, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A second, calmer action next to the golden one. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = EdityColors.SurfaceHigh,
            contentColor = EdityColors.Cream,
            disabledContainerColor = EdityColors.Surface,
            disabledContentColor = EdityColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
