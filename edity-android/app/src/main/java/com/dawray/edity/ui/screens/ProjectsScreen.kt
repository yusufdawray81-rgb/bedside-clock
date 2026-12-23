package com.dawray.edity.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.Format
import com.dawray.edity.data.ProjectSort
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.edit.ProjectCard
import com.dawray.edity.edit.Projects
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace
import com.dawray.edity.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    // Deleting waits a few seconds, so a slip can be taken back.
    var binned by remember { mutableStateOf<ProjectCard?>(null) }
    fun emptyBin() {
        val gone = binned ?: return
        cards = cards?.filter { it.id != gone.id }
        binned = null
        scope.launch(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { projects.delete(gone.id) }
    }
    LaunchedEffect(binned) { if (binned != null) { delay(5_000); emptyBin() } }
    LaunchedEffect(reload) { cards = withContext(Dispatchers.IO) { projects.cards() } }

    val newProject = rememberVideoPicker { uris ->
        creating = true
        scope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { projects.create(uris.map { it.toString() }) }.getOrNull() }
            creating = false
            if (id == null) error = "I couldn't open those clips. Try picking them again." else onOpen(id)
        }
    }

    val shown = remember(cards, sort, query, binned) {
        val list = cards.orEmpty().filter { it.id != binned?.id }.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            ProjectSort.Edited -> list.sortedByDescending { it.updatedAt }
            ProjectSort.Newest -> list.sortedByDescending { it.createdAt }
            ProjectSort.Name -> list.sortedBy { it.name.ifBlank { "\uFFFF" }.lowercase() }
        }
    }

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            if (searching) {
                SearchBar(query, { query = it }, onClose = { searching = false; query = "" })
            } else {
                LargeTitle("Projects") {
                    if (!cards.isNullOrEmpty()) {
                        RoundButton(Icons.Rounded.Search, "Search", { searching = true })
                        Box {
                            RoundButton(Icons.AutoMirrored.Rounded.Sort, "Sort", { sortMenu = true })
                            Menu(sortMenu, { sortMenu = false }) {
                                ProjectSort.entries.forEach { s ->
                                    MenuItem(s.label, if (s == sort) Icons.Rounded.Check else null) { sort = s; store.prefs.projectSort = s; sortMenu = false }
                                }
                            }
                        }
                    }
                    RoundButton(Icons.Rounded.Settings, "Settings", onSettings)
                }
            }

            val list = cards
            when {
                list == null -> Spacer(Modifier.weight(1f))
                list.none { it.id != binned?.id } -> EmptyProjects(Modifier.weight(1f).fillMaxWidth().padding(bottom = bottomPadding), onNew = newProject)
                shown.isEmpty() -> Text(
                    "Nothing called \u201C$query\u201D.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = EdityColors.Muted,
                    modifier = Modifier.padding(EditySpace.edge),
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    contentPadding = PaddingValues(start = EditySpace.edge, end = EditySpace.edge, top = 4.dp, bottom = bottomPadding + 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(shown, key = { it.id }) { card ->
                        ProjectTile(
                            card = card,
                            modifier = Modifier.animateItem(placementSpec = Motion.smooth()),
                            onOpen = { onOpen(card.id) },
                            onRename = { name -> scope.launch { withContext(Dispatchers.IO) { projects.rename(card.id, name) }; reload++ } },
                            onDuplicate = { scope.launch { withContext(Dispatchers.IO) { projects.duplicate(card.id) }; reload++ } },
                            onDelete = { emptyBin(); binned = card },
                        )
                    }
                }
            }
        }

        if (!cards.isNullOrEmpty() && binned == null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = EditySpace.edge, bottom = bottomPadding + 8.dp)
                    .press(enabled = !creating, scale = 0.92f, onClick = newProject)
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(EdityColors.Golden),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, contentDescription = "New project", tint = EdityColors.Navy, modifier = Modifier.size(30.dp)) }
        }
        AnimatedVisibility(
            binned != null,
            enter = slideInVertically(Motion.smooth()) { it } + fadeIn(),
            exit = slideOutVertically(Motion.smooth()) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 20.dp, end = 20.dp, bottom = bottomPadding + 8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(EdityColors.SurfaceTop).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Project deleted. Your clips are still in your gallery.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextAction("Undo", { binned = null })
            }
        }
        if (creating) Working("Lining up your clips…")
    }
    error?.let { msg -> Notice(msg) { error = null } }
}

/** Covers the screen for the few seconds something is being set up. */
@Composable
internal fun Working(line: String) {
    Box(Modifier.fillMaxSize().background(EdityColors.Navy.copy(alpha = 0.8f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Edi(size = 96.dp)
            Spacer(Modifier.height(12.dp))
            Text(line, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Something went wrong: what, and OK. */
@Composable
internal fun Notice(message: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = EdityColors.Sheet,
        text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextAction("OK", onClose) },
    )
}

@Composable
private fun Menu(open: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onClose, containerColor = EdityColors.SurfaceHigh, shape = RoundedCornerShape(14.dp), content = content)
}

@Composable
private fun MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, danger: Boolean = false, onClick: () -> Unit) {
    val ink = if (danger) EdityColors.Danger else EdityColors.Cream
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge, color = ink) },
        trailingIcon = { icon?.let { Icon(it, contentDescription = null, tint = if (danger) ink else EdityColors.Golden, modifier = Modifier.size(20.dp)) } },
        onClick = onClick,
    )
}

@Composable
private fun SearchBar(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(start = EditySpace.edge, end = 10.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(EditySpace.inner)).background(EdityColors.SurfaceHigh).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = EdityColors.Muted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search projects", style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted)
                BasicTextField(query, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge, cursorBrush = SolidColor(EdityColors.Golden), modifier = Modifier.fillMaxWidth().focusRequester(focus))
            }
        }
        TextAction("Cancel", onClose)
    }
}

@Composable
private fun EmptyProjects(modifier: Modifier, onNew: () -> Unit) {
    Column(modifier.padding(horizontal = 40.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Edi(size = 120.dp)
        Spacer(Modifier.height(20.dp))
        Text("Your edits live here", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("Pick some clips to edit by hand, or let me do it in AI editing.", style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        GoldenButton("Pick clips", onNew)
    }
}

@Composable
private fun ProjectTile(
    card: ProjectCard,
    onOpen: () -> Unit,
    onRename: (String) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    Column(modifier.press(onLongClick = { menu = true }, onClick = onOpen)) {
        Box {
            Cover(card.cover, Modifier.fillMaxWidth())
            Text(
                Format.time(card.duration),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(EdityColors.Navy.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Menu(menu, { menu = false }) {
                MenuItem("Rename", Icons.Rounded.Edit) { menu = false; renaming = true }
                MenuItem("Duplicate", Icons.Rounded.ContentCopy) { menu = false; onDuplicate() }
                MenuItem("Delete", Icons.Rounded.Delete, danger = true) { menu = false; onDelete() }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(card.name.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            Format.age(System.currentTimeMillis(), card.updatedAt) + if (card.sizeBytes > 0) " · ${Format.size(card.sizeBytes)}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = EdityColors.Muted,
            maxLines = 1,
        )
    }
    if (renaming) NameDialog("Name this project", card.name, onClose = { renaming = false }) { renaming = false; onRename(it) }
}

/** One line to type, Save and Cancel. */
@Composable
internal fun NameDialog(title: String, current: String, onClose: () -> Unit, limit: Int = 60, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = EdityColors.Sheet,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Field(text, { text = it.take(limit) }) },
        confirmButton = { TextAction("Save", { onSave(text) }) },
        dismissButton = { TextAction("Cancel", onClose, color = EdityColors.Muted) },
    )
}
