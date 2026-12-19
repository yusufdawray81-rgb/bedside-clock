package com.dawray.edity.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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

/** A 9:16 cover with rounded corners, or a plain tile while there's no picture. */
@Composable
fun Cover(file: File?, modifier: Modifier = Modifier) {
    val image = rememberFileImage(file)
    Box(modifier.aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp)).background(EdityColors.Surface)) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Opens the gallery for videos and keeps access to them for later. */
@Composable
fun rememberVideoPicker(onPicked: (List<Uri>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        if (uris.isNotEmpty()) onPicked(uris)
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
}

/** The owner's reference videos in a row, with an add tile at the end. */
@Composable
fun ReferenceRow(modifier: Modifier = Modifier, onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val store = remember { References(context) }
    var refs by remember { mutableStateOf(emptyList<Reference>()) }
    var adding by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { refs = withContext(Dispatchers.IO) { store.list() } }
    val pick = rememberVideoPicker { uris ->
        adding = uris.size
        scope.launch {
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    store.add(uri)
                    adding--
                }
            }
            refs = withContext(Dispatchers.IO) { store.list() }
            adding = 0
            onChanged()
        }
    }

    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(refs, key = { it.file.path }) { ref ->
            Box(Modifier.width(96.dp)) {
                Cover(ref.cover, Modifier.width(96.dp))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(EdityColors.Navy.copy(alpha = 0.75f))
                        .clickable {
                            scope.launch {
                                withContext(Dispatchers.IO) { store.remove(ref) }
                                refs = refs - ref
                                onChanged()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = EdityColors.Cream, modifier = Modifier.size(16.dp))
                }
            }
        }
        item {
            Column(
                Modifier
                    .width(96.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, EdityColors.Line, RoundedCornerShape(12.dp))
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
