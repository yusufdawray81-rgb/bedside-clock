package com.dawray.edity.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.SpeechQuality
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace

/** Settings: every change is kept the moment it's made, so there's no Save button. */
@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var musicFolder by remember { mutableStateOf(store.prefs.musicFolderUri) }
    var speech by remember { mutableStateOf(store.prefs.speechQuality) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Keep read access after the phone restarts.
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            musicFolder = uri.toString()
            store.prefs.musicFolderUri = musicFolder
        }
    }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }

    Column(Modifier.fillMaxSize().background(EdityColors.Navy).safeDrawingPadding()) {
        Box(Modifier.padding(start = 12.dp, top = 8.dp)) { RoundButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", onBack) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            LargeTitle("Settings")
            Column(Modifier.padding(horizontal = EditySpace.edge)) {
                Text("caption words", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 10.dp))
                Spellings(store)
                GroupNote("Names and words I should spell your way. If I keep hearing one wrong, type what I write, an equals sign, then what you want: dawood=Dawud.")

                GroupTitle("Listening")
                Group {
                    SpeechQuality.entries.forEachIndexed { i, q ->
                        if (i > 0) RowLine()
                        GroupRow(q.label, detail = q.detail, end = if (speech == q) RowEnd.Check else RowEnd.Empty, onClick = { speech = q; store.prefs.speechQuality = q })
                    }
                }
                GroupNote("The model that turns your voice into captions. It downloads once, then runs on this phone.")

                GroupTitle("Free to use")
                Group {
                    GroupRow(
                        "Music folder",
                        detail = "Your own royalty-free tracks. Montages are cut to them.",
                        value = musicFolder?.let(::folderName) ?: "Choose",
                        icon = Icons.Rounded.MusicNote,
                        end = RowEnd.Chevron,
                        onClick = { runCatching { folderPicker.launch(null) } },
                    )
                    RowLine(start = 62.dp)
                    GroupRow(
                        "Stock photos",
                        detail = "From Openverse and Wikimedia Commons, only pictures you're free to use. If a photo asks for credit, it's on the photo's layer: paste it into your post.",
                        icon = Icons.Rounded.Photo,
                    )
                }

                GroupTitle("Privacy")
                Group {
                    GroupRow(
                        "Your videos stay here",
                        detail = "Listening, cutting and learning all happen on this phone. The only things sent out are the search words for stock photos.",
                        icon = Icons.Rounded.Lock,
                    )
                }
                if (version != null) GroupNote("Edity $version")
            }
        }
    }
}

/** The owner's words, each on its own row, with a box to add another. */
@Composable
private fun Spellings(store: SettingsStore) {
    var words by remember { mutableStateOf(store.prefs.spellings) }
    var typing by remember { mutableStateOf("") }
    fun keep(next: List<String>) { words = next; store.prefs.spellings = next }
    fun add() {
        val new = typing.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() && it !in words }
        if (new.isNotEmpty()) keep(words + new)
        typing = ""
    }
    Group {
        words.forEach { w ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val (heard, want) = w.split('=', limit = 2).let { if (it.size == 2) it[0].trim() to it[1].trim() else null to w }
                Text(want, style = MaterialTheme.typography.titleMedium)
                if (heard != null) Text("  when I hear \u201C$heard\u201D", style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted)
                Spacer(Modifier.weight(1f))
                RoundButton(Icons.Rounded.Close, "Remove $want", { keep(words - w) }, filled = false, tint = EdityColors.Muted)
            }
            RowLine()
        }
        Field(
            typing,
            { typing = it },
            modifier = Modifier.padding(8.dp),
            hint = "Add a name or word",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { add() }),
            trailing = if (typing.isBlank()) null else ({ RoundButton(Icons.Rounded.Add, "Add", { add() }, filled = false, tint = EdityColors.Golden) }),
        )
    }
}

/** "content://.../tree/primary%3AMusic%2FEdity" -> "Edity" */
private fun folderName(uri: String): String =
    Uri.decode(uri.substringAfterLast("/tree/")).substringAfter(':').substringAfterLast('/').ifBlank { "Chosen" }
