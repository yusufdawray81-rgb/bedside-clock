package com.dawray.edity.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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

/** Home: first light with Edi coming up, one button to start an edit, and every edit so far below. */
@Composable
fun ProjectsScreen(store: SettingsStore, onOpen: (String) -> Unit, onSettings: () -> Unit, bottomPadding: androidx.compose.ui.unit.Dp, onNewEdit: () -> Unit) {
    val context = LocalContext.current
    val projects = remember { Projects(context) }
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<ProjectCard>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var sort by remember { mutableStateOf(store.prefs.projectSort) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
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

    val shown = remember(cards, sort, query, binned) {
        val list = cards.orEmpty().filter { it.id != binned?.id }.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            ProjectSort.Edited -> list.sortedByDescending { it.updatedAt }
            ProjectSort.Newest -> list.sortedByDescending { it.createdAt }
            ProjectSort.Name -> list.sortedBy { it.name.ifBlank { "\uFFFF" }.lowercase() }
        }
    }

    val grid = rememberLazyGridState()
    val wide = GridItemSpan(2)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "sky", span = { wide }) { Morning(onSettings, onNewEdit) }
            val list = cards
            if (list != null && list.none { it.id != binned?.id }) {
                item(key = "none", span = { wide }) {
                    Text(
                        "Your edits will be here. Pick a video of you talking and I'll cut the pauses, add captions and find photos for what you say.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = EdityColors.Muted,
                        modifier = Modifier.padding(horizontal = EditySpace.edge, vertical = 8.dp),
                    )
                }
            } else if (list != null) {
                item(key = "head", span = { wide }) {
                    if (searching) SearchBar(query, { query = it }, onClose = { searching = false; query = "" })
                    else Row(Modifier.fillMaxWidth().padding(start = EditySpace.edge, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("your edits", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        RoundButton(Icons.Rounded.Search, "Search", { searching = true }, filled = false)
                        Box {
                            RoundButton(Icons.AutoMirrored.Rounded.Sort, "Sort", { sortMenu = true }, filled = false)
                            Menu(sortMenu, { sortMenu = false }) {
                                ProjectSort.entries.forEach { s ->
                                    MenuItem(s.label, if (s == sort) Icons.Rounded.Check else null) { sort = s; store.prefs.projectSort = s; sortMenu = false }
                                }
                            }
                        }
                    }
                }
                if (shown.isEmpty()) item(key = "nothing", span = { wide }) {
                    Text(
                        "Nothing called \u201C$query\u201D.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = EdityColors.Muted,
                        modifier = Modifier.padding(horizontal = EditySpace.edge),
                    )
                }
                itemsIndexed(shown, key = { _, c -> c.id }) { i, card ->
                    ProjectTile(
                        card = card,
                        modifier = Modifier.animateItem(placementSpec = Motion.smooth())
                            .padding(start = if (i % 2 == 0) EditySpace.edge else 7.dp, end = if (i % 2 == 0) 7.dp else EditySpace.edge),
                        onOpen = { onOpen(card.id) },
                        onRename = { name -> scope.launch { withContext(Dispatchers.IO) { projects.rename(card.id, name) }; reload++ } },
                        onDuplicate = { scope.launch { withContext(Dispatchers.IO) { projects.duplicate(card.id) }; reload++ } },
                        onDelete = { emptyBin(); binned = card },
                    )
                }
            }
        }
        // Covers under the clock would make it unreadable.
        val scrolled by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
        if (scrolled) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(EdityColors.Navy.copy(alpha = 0.92f)))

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
    }
}

/** The top of the home screen: dawn, Edi just over the dune, and the one thing to do. */
@Composable
private fun Morning(onSettings: () -> Unit, onNewEdit: () -> Unit) {
    Column {
        Dawn(
            Modifier.fillMaxWidth().height(344.dp),
            behind = { Edi(Modifier.align(Alignment.BottomEnd).offset(x = (-44).dp, y = (-34).dp), size = 132.dp) },
        ) {
            Text(
                "what are we\nmaking today?",
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.statusBarsPadding().padding(start = EditySpace.edge, top = 52.dp),
            )
            RoundButton(Icons.Rounded.Settings, "Settings", onSettings, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 8.dp, top = 4.dp), filled = false)
        }
        GoldenButton("Edit a new video", onNewEdit, Modifier.padding(horizontal = EditySpace.edge).offset(y = (-12).dp))
    }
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
        title = { Text(title.lowercase(), style = MaterialTheme.typography.titleLarge) },
        text = { Field(text, { text = it.take(limit) }) },
        confirmButton = { TextAction("Save", { onSave(text) }) },
        dismissButton = { TextAction("Cancel", onClose, color = EdityColors.Muted) },
    )
}
