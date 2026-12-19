package com.dawray.edity.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.dawray.edity.data.Imports
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.components.QuietButton
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What to do with videos shared into Edity from the gallery or another app. */
enum class ShareChoice { Ai, Clips, Normal }

@Composable
fun ShareDialog(uris: List<Uri>, onChoice: (ShareChoice, List<String>) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    fun go(choice: ShareChoice) {
        if (busy != null) return
        busy = "Bringing your video in…"
        scope.launch {
            val kept = withContext(Dispatchers.IO) {
                Imports(context).bring(uris) { i -> busy = if (uris.size == 1) "Bringing your video in…" else "Bringing in video ${i + 1} of ${uris.size}…" }
            }
            busy = null
            onChoice(choice, kept)
        }
    }
    Dialog(onDismissRequest = { if (busy == null) onDismiss() }) {
        Column(
            Modifier.fillMaxWidth().background(EdityColors.Surface, RoundedCornerShape(12.dp)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Edi(size = 56.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    busy ?: if (uris.size == 1) "Got your video! What shall we do?" else "Got ${uris.size} videos! What shall we do?",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(20.dp))
            GoldenButton("Edit it in my style", onClick = { go(ShareChoice.Ai) }, enabled = busy == null)
            if (uris.size == 1) {
                Spacer(Modifier.height(8.dp))
                QuietButton("Find the best clips in it", onClick = { go(ShareChoice.Clips) }, enabled = busy == null)
            }
            Spacer(Modifier.height(8.dp))
            QuietButton("Edit it myself", onClick = { go(ShareChoice.Normal) }, enabled = busy == null)
            TextButton(onClick = onDismiss, enabled = busy == null) { Text("Not now", color = EdityColors.Muted) }
        }
    }
}
