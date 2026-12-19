package com.dawray.edity.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.ApiKey
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.extras.Unsplash
import com.dawray.edity.ui.components.rememberFileImage
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Overlay: a photo from your phone, or a free stock photo from Unsplash (needs your Unsplash key). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlaySheet(
    onFromPhone: () -> Unit,
    onStock: (Unsplash.Photo, Unsplash) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val key = remember { SettingsStore(context).key(ApiKey.Unsplash) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Unsplash.Photo>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val api = remember(key) { if (key.isBlank()) null else Unsplash(key) }
    val thumbs = remember { File(context.cacheDir, "unsplash").apply { mkdirs() } }

    fun search() {
        val q = query.trim()
        if (q.isEmpty() || api == null || searching) return
        searching = true
        error = null
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    api.searchMany(q, 12).onEach { p -> runCatching { api.thumb(p, File(thumbs, "${p.id}.jpg")) } }
                }
            }
            searching = false
            found.onSuccess {
                results = it
                if (it.isEmpty()) error = "No photos for \u201C$q\u201D. Try a simpler word."
            }.onFailure { error = "Couldn't reach Unsplash. Check your internet and your key in Settings." }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = EdityColors.Surface,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding()) {
            Text("Overlay", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { onDismiss(); onFromPhone() }, modifier = Modifier.fillMaxWidth()) {
                Text("A photo from my phone", color = EdityColors.Golden)
            }
            Spacer(Modifier.height(16.dp))
            Text("Stock photos from Unsplash", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (api == null) {
                Text(
                    "Add your free Unsplash key in Settings (on the Projects tab) to search millions of free photos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EdityColors.Muted,
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    placeholder = { Text("Search, like \u201Ccoffee\u201D", color = EdityColors.Muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = EdityColors.Muted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EdityColors.Golden, unfocusedBorderColor = EdityColors.Line, cursorColor = EdityColors.Golden),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                when {
                    searching -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = EdityColors.Golden)
                    }
                    error != null -> Text(error!!, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(max = 360.dp),
                    ) {
                        items(results, key = { it.id }) { p ->
                            val image = rememberFileImage(File(thumbs, "${p.id}.jpg"))
                            Box(
                                Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(EdityColors.SurfaceHigh)
                                    .clickable { onDismiss(); onStock(p, api) },
                            ) {
                                image?.let { Image(it, contentDescription = "Photo by ${p.author}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            }
                        }
                    }
                }
                if (results.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Photos from Unsplash. The photographer is credited on the photo's layer.", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
                }
            }
        }
    }
}
