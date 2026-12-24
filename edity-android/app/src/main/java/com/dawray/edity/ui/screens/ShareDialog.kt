package com.dawray.edity.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import com.dawray.edity.ui.components.EditySheet
import com.dawray.edity.ui.theme.EditySpace
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    var problem by remember { mutableStateOf<String?>(null) }
    fun go(choice: ShareChoice) {
        if (busy != null) return
        busy = "Bringing your video in…"
        scope.launch {
            val kept = withContext(Dispatchers.IO) {
                Imports(context).open(uris) { i -> busy = if (uris.size == 1) "Bringing your video in…" else "Bringing in video ${i + 1} of ${uris.size}…" }
            }
            busy = null
            problem = kept.problem.takeIf { kept.videos.isEmpty() }
            if (kept.videos.isNotEmpty()) onChoice(choice, kept.videos)
        }
    }
    EditySheet(onDismissRequest = { if (busy == null) onDismiss() }) {
        Column(Modifier.padding(horizontal = EditySpace.edge).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Edi(size = 64.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (uris.size == 1) "got your video" else "got your ${uris.size} videos", style = MaterialTheme.typography.titleLarge)
                    Text(busy ?: problem ?: "What shall we do with ${if (uris.size == 1) "it" else "them"}?", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                }
            }
            Spacer(Modifier.height(20.dp))
            GoldenButton("Edit in my style", onClick = { go(ShareChoice.Ai) }, enabled = busy == null)
            if (uris.size == 1) {
                Spacer(Modifier.height(10.dp))
                QuietButton("Find the best clips", onClick = { go(ShareChoice.Clips) }, enabled = busy == null)
            }
            Spacer(Modifier.height(10.dp))
            QuietButton("Edit it myself", onClick = { go(ShareChoice.Normal) }, enabled = busy == null)
        }
    }
}
