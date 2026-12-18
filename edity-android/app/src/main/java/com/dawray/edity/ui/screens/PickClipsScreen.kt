package com.dawray.edity.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.ClipOrder
import com.dawray.edity.data.EdiLines
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.StylePresets
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.EdiSays
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickClipsScreen(store: SettingsStore, onBack: () -> Unit, onEdit: (clips: List<String>, styleId: String) -> Unit) {
    val context = LocalContext.current
    var clips by rememberSaveable(
        saver = listSaver(save = { it.value }, restore = { mutableStateOf(it.toList()) }),
    ) { mutableStateOf(listOf<String>()) }
    var styleId by rememberSaveable { mutableStateOf(store.defaultStyleId) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        // Keep access so the project can be reopened and exported later.
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        clips = ClipOrder.add(clips, uris.map(Uri::toString))
    }
    val openPicker = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }

    // Open the gallery straight away the first time, so it's one tap from Home.
    LaunchedEffect(Unit) {
        if (!askedOnce) {
            askedOnce = true
            openPicker()
        }
    }

    Scaffold(
        containerColor = EdityColors.Navy,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Pick clips", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = EdityColors.Navy,
                    navigationIconContentColor = EdityColors.Cream,
                ),
            )
        },
        bottomBar = {
            Column(
                Modifier
                    .background(EdityColors.Navy)
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    "Style",
                    style = MaterialTheme.typography.labelMedium,
                    color = EdityColors.Muted,
                    modifier = Modifier.padding(start = 20.dp, bottom = 6.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(StylePresets, key = { it.id }) { preset ->
                        FilterChip(
                            selected = preset.id == styleId,
                            onClick = {
                                styleId = preset.id
                                store.defaultStyleId = preset.id // last-used style is preselected next time
                            },
                            label = { Text(preset.name, style = MaterialTheme.typography.labelMedium) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = EdityColors.Surface,
                                labelColor = EdityColors.Cream,
                                selectedContainerColor = EdityColors.Golden,
                                selectedLabelColor = EdityColors.Navy,
                            ),
                            border = null,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                GoldenButton(
                    text = "Edit it, Edi",
                    enabled = clips.isNotEmpty(),
                    onClick = { onEdit(clips, styleId) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (clips.isEmpty()) Edi(size = 120.dp)
                    EdiSays(if (clips.isEmpty()) EdiLines.pickEmpty else EdiLines.pickReady)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(clips, key = { it }) { uri ->
                    ClipTile(
                        uri = uri,
                        number = ClipOrder.numberOf(clips, uri) ?: 0,
                        onRemove = { clips = ClipOrder.remove(clips, uri) },
                    )
                }
                item(key = "add") { AddTile(onClick = openPicker) }
            }
        }
    }
}

@Composable
private fun ClipTile(uri: String, number: Int, onRemove: () -> Unit) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().run {
                    try {
                        setDataSource(context, Uri.parse(uri))
                        getFrameAtTime(0)?.let { frame ->
                            val w = 240
                            val h = (frame.height * w / frame.width.coerceAtLeast(1)).coerceAtLeast(1)
                            Bitmap.createScaledBitmap(frame, w, h, true)
                        }
                    } finally {
                        release()
                    }
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(16.dp))
            .background(EdityColors.Surface),
    ) {
        thumb?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Clip $number",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .padding(6.dp)
                .size(28.dp)
                .background(EdityColors.Golden, CircleShape)
                .align(Alignment.TopStart),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.labelMedium, color = EdityColors.Navy)
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier.align(Alignment.TopEnd).size(40.dp),
        ) {
            Box(
                Modifier.size(26.dp).background(EdityColors.Navy.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove clip $number", tint = EdityColors.Cream, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    Box(
        Modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(16.dp))
            .background(EdityColors.Surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = EdityColors.Golden, modifier = Modifier.size(36.dp))
            Text("Add clips", style = MaterialTheme.typography.labelMedium, color = EdityColors.Golden)
        }
    }
}
