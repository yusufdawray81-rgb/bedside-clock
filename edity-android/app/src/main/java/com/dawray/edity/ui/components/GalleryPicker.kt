package com.dawray.edity.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dawray.edity.data.Gallery
import com.dawray.edity.data.GalleryItem
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val pictures = android.util.LruCache<Uri, ImageBitmap>(300)

/**
 * Every video (or photo) on the phone, inside Edity. It never waits on the
 * phone's own picker, which some phones don't show.
 */
@Composable
fun GalleryPicker(photos: Boolean, single: Boolean, onFiles: () -> Unit, onClose: () -> Unit, onPicked: (List<Uri>) -> Unit) {
    val context = LocalContext.current
    val gallery = remember { Gallery(context, photos) }
    val what = if (photos) "photos" else "videos"
    var access by remember { mutableStateOf(gallery.access()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        access = gallery.access()
        reload++
    }
    // Back from Settings, or from filming something new.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = gallery.access(); reload++ }
    val items by produceState<List<GalleryItem>?>(null, access, reload) {
        if (access != Gallery.Access.None) value = withContext(Dispatchers.IO) { runCatching { gallery.items() }.getOrDefault(emptyList()) }
    }
    val chosen = remember { mutableStateListOf<Uri>() }
    var album by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(items) { items?.let { all -> chosen.retainAll(all.map { it.uri }.toSet()) } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(EdityColors.Navy).systemBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Icons.Rounded.Close, "Close", onClose)
                    Text(
                        when { photos -> "Pick a photo"; single -> "Pick a video"; else -> "Pick your videos" },
                        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    TextAction("Files", onFiles)
                }
                val all = items
                when {
                    access == Gallery.Access.None -> Message(
                        "Let me see your $what",
                        if (asked) "Your phone is blocking this. Open Settings, tap Permissions, then Photos and videos, and choose Allow all."
                        else "Tap Allow all when your phone asks. Your $what stay on this phone.",
                        if (asked) "Open Settings" else "Show my $what",
                    ) {
                        if (asked) runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                        else ask.launch(gallery.permissions)
                    }
                    all == null -> Unit
                    all.isEmpty() && access == Gallery.Access.All -> Message("No $what here yet", "Film something, or look in your phone's files.", "Look in files", onFiles)
                    else -> {
                        if (access == Gallery.Access.Some) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("I can only see the ones you allowed.", style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted, modifier = Modifier.weight(1f))
                            TextAction("Allow all", { ask.launch(gallery.permissions) })
                        }
                        val albums = remember(all) { Gallery.albums(all.map { it.album }) }
                        if (albums.size > 1) Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Pill("Newest", album == null, { album = null })
                            albums.forEach { a -> Pill(a, album == a, { album = a }) }
                        }
                        val shown = remember(all, album) { all.filter { album == null || it.album == album } }
                        LazyVerticalGrid(
                            GridCells.Fixed(3),
                            Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(shown, key = { it.uri.toString() }) { item ->
                                Thumb(gallery, item, chosen.indexOf(item.uri) + 1) {
                                    when {
                                        single -> onPicked(listOf(item.uri))
                                        item.uri in chosen -> chosen.remove(item.uri)
                                        else -> chosen.add(item.uri)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (chosen.isNotEmpty()) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, EdityColors.Navy)))
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 16.dp),
            ) {
                GoldenButton(if (chosen.size == 1) "Use this video" else "Use these ${chosen.size}, in this order", { onPicked(chosen.toList()) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Message(title: String, note: String, button: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(title.lowercase(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(note, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        GoldenButton(button, onClick, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Thumb(gallery: Gallery, item: GalleryItem, order: Int, onClick: () -> Unit) {
    val picture by produceState(pictures.get(item.uri), item.uri) {
        if (value == null) value = withContext(Dispatchers.IO) { gallery.picture(item)?.let(Bitmap::asImageBitmap) }?.also { pictures.put(item.uri, it) }
    }
    val length = if (item.seconds > 0) "%d:%02d".format(item.seconds.toInt() / 60, item.seconds.toInt() % 60) else null
    Box(
        Modifier.aspectRatio(3f / 4f).background(EdityColors.Surface).press(onClick = onClick)
            .semantics { contentDescription = listOfNotNull(item.name, length, if (order > 0) "picked, number $order" else null).joinToString(", ") },
    ) {
        picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (order > 0) {
            Box(Modifier.fillMaxSize().background(EdityColors.Navy.copy(alpha = 0.35f)).border(3.dp, EdityColors.Golden, RoundedCornerShape(2.dp)))
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(26.dp).clip(CircleShape).background(EdityColors.Golden), contentAlignment = Alignment.Center) {
                Text("$order", style = MaterialTheme.typography.labelMedium, color = EdityColors.Navy)
            }
        }
        if (length != null) Text(
            length,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(EdityColors.Navy.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
