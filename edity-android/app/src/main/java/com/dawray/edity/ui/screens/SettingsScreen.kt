package com.dawray.edity.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.ApiKey
import com.dawray.edity.data.EdiLines
import com.dawray.edity.data.ExportFps
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.StylePresets
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    val keys = remember {
        mutableStateMapOf<ApiKey, String>().apply { ApiKey.entries.forEach { put(it, store.key(it)) } }
    }
    var styleId by remember { mutableStateOf(store.defaultStyleId) }
    var musicFolder by remember { mutableStateOf(store.prefs.musicFolderUri) }
    var fps by remember { mutableStateOf(store.prefs.exportFps) }
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Keep read access after the phone restarts.
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            musicFolder = uri.toString()
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = EdityColors.Navy,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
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
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Section("API keys") {
                Text(
                    "Stored encrypted on this phone only.",
                    style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted,
                )
                ApiKey.entries.forEach { k ->
                    Spacer(Modifier.height(12.dp))
                    KeyField(k, keys[k].orEmpty()) { keys[k] = it }
                }
            }

            Spacer(Modifier.height(16.dp))
            Section("Default style") {
                StylePresets.forEach { preset ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { styleId = preset.id }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = styleId == preset.id,
                            onClick = { styleId = preset.id },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = EdityColors.Golden,
                                unselectedColor = EdityColors.Muted,
                            ),
                        )
                        Column {
                            Text(preset.name, style = MaterialTheme.typography.titleMedium)
                            Text(preset.blurb, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Section("Music library") {
                Text(
                    "Pick the folder where you keep royalty-free tracks (for example from the YouTube Audio Library). Edity uses them from Phase 4.",
                    style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    musicFolder?.let { folderName(it) } ?: "No folder picked yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (musicFolder == null) EdityColors.Muted else EdityColors.Cream,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { folderPicker.launch(null) },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, EdityColors.Golden),
                ) {
                    Text(if (musicFolder == null) "Choose folder" else "Change folder", color = EdityColors.Golden)
                }
            }

            Spacer(Modifier.height(16.dp))
            Section("Export") {
                Text(
                    "Videos export as 1080p H.264 MP4 to your gallery.",
                    style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted,
                )
                ExportFps.entries.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { fps = option }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = fps == option,
                            onClick = { fps = option },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = EdityColors.Golden,
                                unselectedColor = EdityColors.Muted,
                            ),
                        )
                        Text(option.label, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            GoldenButton(
                text = "Save",
                onClick = {
                    store.saveKeys(keys.toMap())
                    store.defaultStyleId = styleId
                    store.prefs.musicFolderUri = musicFolder
                    store.prefs.exportFps = fps
                    scope.launch { snackbar.showSnackbar(EdiLines.keysSaved) }
                },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** "content://.../tree/primary%3AMusic%2FEdity" -> "Music/Edity" */
private fun folderName(uri: String): String =
    Uri.decode(uri.substringAfterLast("/tree/")).substringAfter(':').ifBlank { "Selected folder" }

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(EdityColors.Surface, RoundedCornerShape(20.dp))
            .padding(18.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun KeyField(key: ApiKey, value: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(if (key.optional) "${key.label} (optional)" else key.label) },
        supportingText = { Text(key.hint) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Hide key" else "Show key",
                )
            }
        },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EdityColors.Golden,
            unfocusedBorderColor = EdityColors.SurfaceHigh,
            focusedLabelColor = EdityColors.Golden,
            unfocusedLabelColor = EdityColors.Muted,
            cursorColor = EdityColors.Golden,
            focusedTextColor = EdityColors.Cream,
            unfocusedTextColor = EdityColors.Cream,
            focusedSupportingTextColor = EdityColors.Muted,
            unfocusedSupportingTextColor = EdityColors.Muted,
            focusedTrailingIconColor = EdityColors.Muted,
            unfocusedTrailingIconColor = EdityColors.Muted,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
