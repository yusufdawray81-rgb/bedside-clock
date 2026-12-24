package com.dawray.edity.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.Imports
import com.dawray.edity.data.Reference
import com.dawray.edity.data.References
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A picture file on disk, loaded off the main thread. */
@Composable
fun rememberFileImage(file: File?): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, file?.path, file?.lastModified()) {
        value = file?.let { f ->
            withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() }
        }
    }
    return image
}

/** Small versions of pictures, kept while the app is open so rows of them scroll without a flash. */
private val small = android.util.LruCache<String, ImageBitmap>(160)

/** A picture file at thumbnail size. */
@Composable
fun rememberSmallImage(file: File?, side: Int = 240): ImageBitmap? {
    val k = "${file?.path}@$side@${file?.lastModified()}"
    val image by produceState(small.get(k), k) {
        if (value == null && file != null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, o)
                    var s = 1
                    while (minOf(o.outWidth, o.outHeight) / (s * 2) >= side) s *= 2
                    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
                }.getOrNull()
            }?.also { small.put(k, it) }
        }
    }
    return image
}

/** A 9:16 cover with rounded corners, or a plain tile while there's no picture. */
@Composable
fun Cover(file: File?, modifier: Modifier = Modifier) {
    val image = rememberFileImage(file)
    Box(modifier.aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp)).background(EdityColors.Surface)) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/**
 * Opens Edity's own gallery for videos, keeps access to them for later and makes sure they open.
 * [onPicked] gets the ones that do. If some don't, it says so and offers the phone's files instead.
 */
@Composable
fun rememberVideoPicker(single: Boolean = false, onPicked: (List<Uri>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by androidx.compose.runtime.rememberUpdatedState(onPicked)
    var opening by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    val check: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            opening = uris.size
            scope.launch {
                val r = withContext(Dispatchers.IO) { Imports(context).open(uris) }
                opening = 0
                problem = r.problem
                if (r.videos.isNotEmpty()) picked(r.videos.map(Uri::parse))
            }
        }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { check(it) }
    var gallery by rememberSaveable { mutableStateOf(false) }
    val fromFiles = {
        runCatching { files.launch(arrayOf("video/*")) }.onFailure { problem = "Your phone wouldn't open its files. Share the video to Edity from your gallery instead." }
        Unit
    }
    if (gallery) GalleryPicker(photos = false, single = single, onFiles = { gallery = false; fromFiles() }, onClose = { gallery = false }) { gallery = false; check(it) }
    // A quick check needs no words; a big video being copied does.
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(opening) {
        slow = false
        if (opening > 0) { kotlinx.coroutines.delay(400); slow = true }
    }
    if (slow) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
        Text(if (opening == 1) "Opening your video…" else "Opening your $opening videos…", style = MaterialTheme.typography.titleMedium, color = EdityColors.Cream)
    }
    problem?.let {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { problem = null },
            containerColor = EdityColors.Sheet,
            text = { Text(it, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextAction("Pick from files", { problem = null; fromFiles() }) },
            dismissButton = { TextAction("Not now", { problem = null }, color = EdityColors.Muted) },
        )
    }
    return { gallery = true }
}

/** One photo from the phone, from Edity's own gallery or the phone's files. */
@Composable
fun rememberPhotoPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val picked by androidx.compose.runtime.rememberUpdatedState(onPicked)
    var open by rememberSaveable { mutableStateOf(false) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(picked) }
    if (open) GalleryPicker(photos = true, single = true, onFiles = { open = false; runCatching { files.launch(arrayOf("image/*")) } }, onClose = { open = false }) { open = false; picked(it.first()) }
    return { open = true }
}

/**
 * The owner's reference videos in a row, with an add tile at the front.
 * With [onSelect], a tap picks one to copy and [selected] gets a gold ring.
 */
@Composable
fun ReferenceRow(modifier: Modifier = Modifier, selected: String? = null, onSelect: ((String) -> Unit)? = null, centred: Boolean = false, onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val store = remember { References(context) }
    var refs by remember { mutableStateOf(emptyList<Reference>()) }
    var adding by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { refs = withContext(Dispatchers.IO) { store.list() } }
    var failed by remember { mutableIntStateOf(0) }
    if (failed > 0) androidx.compose.material3.AlertDialog(
        onDismissRequest = { failed = 0 },
        containerColor = EdityColors.Sheet,
        text = { Text("I couldn't save ${if (failed == 1) "one of those videos" else "$failed of those videos"}. Your phone may be full: I keep a copy so it's still here if you delete the original.", style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextAction("OK", { failed = 0 }) },
    )
    val pick = rememberVideoPicker { uris ->
        adding = uris.size
        scope.launch {
            failed = withContext(Dispatchers.IO) {
                uris.count { uri -> !store.add(uri).also { adding-- } }
            }
            refs = withContext(Dispatchers.IO) { store.list() }
            adding = 0
            onChanged()
        }
    }

    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, if (centred) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        items(refs, key = { it.file.path }) { ref ->
            Box(Modifier.width(96.dp)) {
                val id = ref.file.nameWithoutExtension
                val on = id == selected
                Cover(
                    ref.cover,
                    Modifier
                        .then(if (onSelect != null) Modifier.press { onSelect(id) } else Modifier)
                        .width(96.dp)
                        .then(if (on) Modifier.border(2.5.dp, EdityColors.Golden, RoundedCornerShape(14.dp)) else Modifier)
                        .semantics {
                            contentDescription = if (on) "Reference video, being copied" else "Reference video"
                        },
                )
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(44.dp)
                        .press(scale = 0.88f) {
                            scope.launch {
                                withContext(Dispatchers.IO) { store.remove(ref) }
                                refs = refs - ref
                                onChanged()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(EdityColors.Navy.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = EdityColors.Cream, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
        item {
            Column(
                Modifier
                    .width(96.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(EdityColors.Surface)
                    .clickable(enabled = adding == 0) { pick() }
                    .padding(8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (adding > 0) {
                    CircularProgressIndicator(color = EdityColors.Golden, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Saving $adding…", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = EdityColors.Golden, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(4.dp))
                    Text("Add videos", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
                }
            }
        }
    }
}
