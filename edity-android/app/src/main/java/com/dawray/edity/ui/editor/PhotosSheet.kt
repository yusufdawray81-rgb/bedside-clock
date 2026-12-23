package com.dawray.edity.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dawray.edity.edit.PhotoOps
import com.dawray.edity.extras.PhotoFinder
import com.dawray.edity.extras.StockPhotos
import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Photos from the web. Edity can find them all from what's said, or you search
 * and pick up to three that show together. With [swap] set, one tap puts the
 * new photo where the old one was.
 */
@Composable
fun PhotosSheet(
    plan: EditPlan,
    dir: File,
    /** The photo being swapped (its place in plan.overlays), or null when adding. */
    swap: Int?,
    onFindAll: (fresh: Boolean) -> Unit,
    onGoTo: (Int) -> Unit,
    onFromPhone: () -> Unit,
    onPick: (List<StockPhotos.Photo>, String) -> Unit,
    onDismiss: () -> Unit,
    /** Photos to start with (for previews of this sheet). */
    start: List<StockPhotos.Photo> = emptyList(),
) {
    val finder = LocalContext.current.let { c -> remember { PhotoFinder(c) } }
    val focus = LocalFocusManager.current
    val old = swap?.let { plan.overlays.getOrNull(it) }
    var query by remember { mutableStateOf(old?.query.orEmpty()) }
    var asked by remember { mutableStateOf(old?.query.orEmpty()) }
    var results by remember { mutableStateOf(start) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf(emptyList<StockPhotos.Photo>()) }

    fun search(q: String = query) {
        if (q.isBlank()) return
        query = q
        asked = q.trim()
        focus.clearFocus()
    }
    LaunchedEffect(asked) {
        if (asked.isBlank()) return@LaunchedEffect
        searching = true
        error = null
        withContext(Dispatchers.IO) { runCatching { finder.search(asked) } }
            .onSuccess {
                results = it
                if (it.isEmpty()) error = "No photos for \u201C$asked\u201D. Try one plain word, like rain or desk."
            }
            .onFailure { results = emptyList(); error = PhotoFinder.OFFLINE }
        searching = false
    }

    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
            SheetTitle(if (swap != null) "Swap this photo" else "Photos")
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (swap == null) {
                    val groups = remember(plan.overlays) { PhotoOps.groups(plan) }
                    if (groups.isEmpty()) {
                        GoldenButton("Find photos for me", onClick = { onFindAll(false) })
                        GroupNote("I listen to what you say and add free web photos that match, two or three at a time.")
                    } else {
                        GroupsList(plan, dir, groups, onGoTo)
                        Row(Modifier.padding(top = 4.dp).offset(x = (-10).dp)) {
                            TextAction("Fill the gaps", { onFindAll(false) })
                            TextAction("Find all new ones", { onFindAll(true) })
                        }
                    }
                    Text("Search the web", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                }
                Field(
                    query,
                    { query = it.take(60) },
                    hint = "Search, like coffee",
                    keyboard = KeyboardOptions(imeAction = ImeAction.Search),
                    actions = KeyboardActions(onSearch = { search() }),
                    trailing = { RoundButton(Icons.Rounded.Search, "Search", { search() }, enabled = query.isNotBlank(), filled = false, tint = EdityColors.Golden) },
                )
                val ideas = remember(plan.words, plan.segments, swap) { ideas(plan, swap) }
                if (ideas.isNotEmpty()) {
                    Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ideas.forEach { q -> Pill(q, q == asked, { search(q) }) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                when {
                    searching -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EdityColors.Golden) }
                    error != null -> Column {
                        Text(error!!, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                        if (error == PhotoFinder.OFFLINE) TextAction("Try again", { val q = asked; asked = ""; query = q; asked = "$q " }, Modifier.offset(x = (-10).dp))
                    }
                    results.isNotEmpty() -> {
                        Tiles(4, gap = 6.dp) { w ->
                            results.forEach { p ->
                                val n = picked.indexOf(p)
                                WebPhoto(finder, p, n, w) {
                                    if (swap != null) onPick(listOf(p), asked.trim())
                                    else picked = if (n >= 0) picked - p else (picked + p).takeLast(3)
                                }
                            }
                        }
                        GroupNote("Free to use, from Openverse and Wikimedia Commons. If a photo asks for credit, tap it on the timeline to see whose it is.")
                    }
                }
                TextAction("Use one from my phone", { onDismiss(); onFromPhone() }, Modifier.offset(x = (-10).dp))
            }
            if (picked.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                GoldenButton(if (picked.size == 1) "Add this photo here" else "Add these ${picked.size} here", onClick = { onPick(picked, asked.trim()) })
            }
        }
    }
}

/** What to search for: what's said near the photo, or through the whole video. */
private fun ideas(plan: EditPlan, swap: Int?): List<String> {
    if (plan.words.isEmpty()) return emptyList()
    val words = Timeline(plan).words()
    val o = swap?.let { plan.overlays.getOrNull(it) }
    val near = if (o == null) words else words.filter { it.end > o.t - 1.5 && it.start < o.t + o.d + 0.5 }
    return near.mapNotNull { com.dawray.edity.extras.PhotoTopics.best(listOf(it))?.second }.filter { it.rank >= 2 }
        .flatMap { if (swap == null) it.queries.take(1) else it.queries }
        .distinct().take(8)
}

@Composable
private fun GroupsList(plan: EditPlan, dir: File, groups: List<com.dawray.edity.edit.PhotoGroup>, onGoTo: (Int) -> Unit) {
    val words = remember(plan.words, plan.segments) { Timeline(plan).words() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.forEach { g ->
            Column(Modifier.width(132.dp).press { onGoTo(g.first) }) {
                Row(Modifier.height(74.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(EdityColors.SurfaceHigh), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    g.members.forEach { k ->
                        val image = rememberSmallImage(File(dir, plan.overlays[k].file))
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                    }
                }
                Text(
                    words.filter { it.end > g.start && it.start < g.end }.joinToString(" ") { it.text }.ifBlank { com.dawray.edity.data.Format.time(g.start) },
                    style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun WebPhoto(finder: PhotoFinder, photo: StockPhotos.Photo, place: Int, width: androidx.compose.ui.unit.Dp, onTap: () -> Unit) {
    // Each one shows as soon as it's here, instead of waiting for the whole grid.
    val file by produceState<File?>(null, photo.id) { value = withContext(Dispatchers.IO) { runCatching { finder.thumb(photo) }.getOrNull() } }
    val image = rememberSmallImage(file)
    Box(
        Modifier
            .semantics { contentDescription = photo.title.ifBlank { "Photo" }; selected = place >= 0 }
            .press(scale = 0.94f, onClick = onTap)
            .size(width, width * 1.3f)
            .clip(RoundedCornerShape(12.dp))
            .background(EdityColors.SurfaceHigh)
            .then(if (place >= 0) Modifier.border(2.5.dp, EdityColors.Golden, RoundedCornerShape(12.dp)) else Modifier),
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (place >= 0) {
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(EdityColors.Golden), contentAlignment = Alignment.Center) {
                Text("${place + 1}", style = MaterialTheme.typography.labelMedium, color = EdityColors.Navy)
            }
        }
    }
}
