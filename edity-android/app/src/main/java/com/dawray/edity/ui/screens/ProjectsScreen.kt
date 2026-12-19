package com.dawray.edity.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.Format
import com.dawray.edity.data.ProjectSort
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.edit.ProjectCard
import com.dawray.edity.edit.Projects
import com.dawray.edity.ui.components.Cover
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.rememberVideoPicker
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Projects tab: every project as a 9:16 cover, newest first, and + to start a new one. */
@Composable
fun ProjectsScreen(store: SettingsStore, onOpen: (String) -> Unit, onSettings: () -> Unit, bottomPadding: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val projects = remember { Projects(context) }
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<ProjectCard>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var sort by remember { mutableStateOf(store.prefs.projectSort) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) { cards = withContext(Dispatchers.IO) { projects.cards() } }

    val newProject = rememberVideoPicker { uris ->
        creating = true
        scope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { projects.create(uris.map { it.toString() }) }.getOrNull() }
            creating = false
            if (id == null) error = "I couldn't open those clips. Try picking them again." else onOpen(id)
        }
    }

    val shown = remember(cards, sort, query) {
        val list = cards.orEmpty().filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            ProjectSort.Edited -> list.sortedByDescending { it.updatedAt }
            ProjectSort.Newest -> list.sortedByDescending { it.createdAt }
            ProjectSort.Name -> list.sortedBy { it.name.ifBlank { "\uFFFF" }.lowercase() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (searching) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Search projects") },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EdityColors.Golden, cursorColor = EdityColors.Golden),
                    )
                    IconButton(onClick = { searching = false; query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = EdityColors.Cream)
                    }
                } else {
                    Text("Projects", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { searching = true }) { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = EdityColors.Cream) }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = EdityColors.Cream) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = EdityColors.Surface) {
                            ProjectSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label) },
                                    trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, contentDescription = null, tint = EdityColors.Golden) },
                                    onClick = {
                                        sort = s
                                        store.prefs.projectSort = s
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = EdityColors.Cream) }
                }
            }

            val list = cards
            when {
                list == null -> Spacer(Modifier.weight(1f))
                list.isEmpty() -> EmptyProjects(Modifier.weight(1f).fillMaxWidth())
                shown.isEmpty() -> Text(
                    "Nothing called \u201C$query\u201D.",
                    color = EdityColors.Muted,
                    modifier = Modifier.padding(20.dp),
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(shown, key = { it.id }) { card ->
                        ProjectTile(
                            card = card,
                            onOpen = { onOpen(card.id) },
                            onRename = { name -> scope.launch { withContext(Dispatchers.IO) { projects.rename(card.id, name) }; reload++ } },
                            onDuplicate = { scope.launch { withContext(Dispatchers.IO) { projects.duplicate(card.id) }; reload++ } },
                            onDelete = { scope.launch { withContext(Dispatchers.IO) { projects.delete(card.id) }; reload++ } },
                        )
                    }
                }
            }
        }

        // The + button.
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = bottomPadding + 16.dp)
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(EdityColors.Golden)
                .clickable(enabled = !creating, onClick = newProject),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New project", tint = EdityColors.Navy, modifier = Modifier.size(32.dp))
        }
        if (creating) {
            Box(Modifier.fillMaxSize().background(EdityColors.Navy.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Edi(size = 96.dp)
                    Text("Lining up your clips…", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null },
            containerColor = EdityColors.Surface,
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK", color = EdityColors.Golden) } },
        )
    }
}

@Composable
private fun EmptyProjects(modifier: Modifier) {
    Column(modifier.padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Edi(size = 120.dp)
        Spacer(Modifier.height(16.dp))
        Text("Nothing here yet.", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text("Tap + and pick your clips.", style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectTile(
    card: ProjectCard,
    onOpen: () -> Unit,
    onRename: (String) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = { menu = true })) {
        Box {
            Cover(card.cover, Modifier.fillMaxWidth())
            Text(
                Format.time(card.duration),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(EdityColors.Navy.copy(alpha = 0.7f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = EdityColors.Surface) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = true })
                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                DropdownMenuItem(text = { Text("Delete", color = EdityColors.Danger) }, onClick = { menu = false; confirmDelete = true })
            }
        }
        Spacer(Modifier.height(6.dp))
        if (card.name.isNotBlank()) {
            Text(card.name, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            "${Format.age(System.currentTimeMillis(), card.updatedAt)} · ${Format.size(card.sizeBytes)}",
            style = MaterialTheme.typography.labelMedium,
            color = EdityColors.Muted,
            maxLines = 1,
        )
    }
    if (renaming) {
        var text by remember { mutableStateOf(card.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            containerColor = EdityColors.Surface,
            title = { Text("Name this project", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(60) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EdityColors.Golden, cursorColor = EdityColors.Golden),
                )
            },
            confirmButton = { TextButton(onClick = { renaming = false; onRename(text) }) { Text("Save", color = EdityColors.Golden) } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel", color = EdityColors.Muted) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = EdityColors.Surface,
            title = { Text("Delete this project?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Your original clips stay in your gallery. Only the edit is deleted.", color = EdityColors.Muted) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = EdityColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it", color = EdityColors.Muted) } },
        )
    }
}
