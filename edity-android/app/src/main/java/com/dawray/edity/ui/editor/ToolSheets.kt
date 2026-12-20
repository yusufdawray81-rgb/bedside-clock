package com.dawray.edity.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawray.edity.look.CaptionStyles
import com.dawray.edity.look.Captions
import com.dawray.edity.look.ColorGrade
import com.dawray.edity.look.Timeline
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Grade
import com.dawray.edity.plan.Layer
import com.dawray.edity.presets.PresetLibrary
import com.dawray.edity.render.LayerColors
import com.dawray.edity.render.LayerFonts
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors

private fun hex(c: String) = Color(android.graphics.Color.parseColor(c))

/** The Compose font for a font id, so each font chip is written in its own font. */
fun fontFamilyFor(id: String): FontFamily? = when (id) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    "hand" -> FontFamily.Cursive
    "clean" -> FontFamily.SansSerif
    "montserrat", "classic" -> null
    else -> com.dawray.edity.render.fontRes(id)?.let { FontFamily(Font(it)) }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit, fontFamily: FontFamily? = null) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) EdityColors.Golden else EdityColors.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.let { if (fontFamily != null) it.copy(fontFamily = fontFamily) else it },
            color = if (selected) EdityColors.Navy else EdityColors.Cream,
        )
    }
}

@Composable
private fun SheetTitle(title: String, onDone: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (onDone != null) TextButton(onClick = onDone) { Text("Done", color = EdityColors.Golden, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted, modifier = Modifier.width(84.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = EdityColors.Golden, activeTrackColor = EdityColors.Golden, inactiveTrackColor = EdityColors.Line),
            modifier = Modifier.weight(1f),
        )
        Text("${(value * 100).toInt()}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(40.dp))
    }
}

// ---------------- Text ----------------

/** Writing and styling text: the words, font, colour, background and alignment. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TextSheet(initial: Layer, onCancel: () -> Unit, onDone: (Layer) -> Unit) {
    var layer by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = EdityColors.Surface,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancel", color = EdityColors.Muted) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { if (layer.text.isNotBlank()) onDone(layer) else onCancel() }) {
                    Text("Done", color = EdityColors.Golden, style = MaterialTheme.typography.labelLarge)
                }
            }
            OutlinedTextField(
                value = layer.text,
                onValueChange = { layer = layer.copy(text = it.take(200)) },
                placeholder = { Text("Type something") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).focusRequester(focus),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EdityColors.Golden, cursorColor = EdityColors.Golden),
            )
            Spacer(Modifier.height(12.dp))
            Text("Font", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerFonts.forEach { (id, name) ->
                    Chip(name, layer.font == id, { layer = layer.copy(font = id) }, fontFamilyFor(id))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Colour", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LayerColors.forEach { c ->
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(hex(c))
                            .border(if (layer.color == c) 3.dp else 1.dp, if (layer.color == c) EdityColors.Golden else EdityColors.Line, CircleShape)
                            .clickable { layer = layer.copy(color = c) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("shadow" to "Shadow", "box" to "Box", "outline" to "Outline", "none" to "Plain").forEach { (id, name) ->
                        Chip(name, layer.bg == id, { layer = layer.copy(bg = id) })
                    }
                }
                val alignIcon = when (layer.align) {
                    "left" -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                    "right" -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    else -> Icons.Rounded.FormatAlignCenter
                }
                IconButton(onClick = {
                    layer = layer.copy(align = when (layer.align) { "center" -> "left"; "left" -> "right"; else -> "center" })
                }) { Icon(alignIcon, contentDescription = "Align", tint = EdityColors.Cream) }
            }
        }
    }
}

// ---------------- Stickers ----------------

private val Stickers = listOf(
    "🔥", "😂", "😍", "🤯", "👀", "💯", "✨", "🚀", "👇", "👉", "✅", "❌",
    "⭐", "❤️", "💡", "🎯", "📈", "💰", "⏰", "🎉", "😎", "🤔", "🙌", "👏",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StickerSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = EdityColors.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Stickers")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Stickers.forEach { e ->
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(EdityColors.SurfaceHigh).clickable { onPick(e) },
                        contentAlignment = Alignment.Center,
                    ) { Text(e, fontSize = 28.sp) }
                }
            }
        }
    }
}

// ---------------- Sound effects ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SfxSheet(onDismiss: () -> Unit, onPreview: (String) -> Unit, onAdd: (String, String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = EdityColors.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Sound FX")
            Text("Built into Edity: free, offline, no credit needed. Added at the playhead.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                PresetLibrary.sfxGroups.forEach { group ->
                    Text(group, style = MaterialTheme.typography.labelMedium, color = EdityColors.Golden, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    PresetLibrary.sfx.filter { it.group == group }.forEach { fx ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPreview(fx.id) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { onPreview(fx.id) }) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${fx.name}", tint = EdityColors.Cream) }
                            Column(Modifier.weight(1f)) {
                                Text(fx.name, style = MaterialTheme.typography.titleMedium)
                                Text("For ${fx.use}", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
                            }
                            TextButton(onClick = { onAdd(fx.id, fx.name) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = EdityColors.Golden)
                                Text("Add", color = EdityColors.Golden)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Adjust and Filters ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdjustSheet(initial: Grade, onChange: (Grade) -> Unit, onDone: (Grade) -> Unit) {
    var g by remember { mutableStateOf(initial) }
    fun set(next: Grade) { g = next; onChange(next) }
    ModalBottomSheet(onDismissRequest = { onDone(g) }, containerColor = EdityColors.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Adjust") { onDone(g) }
            LabeledSlider("Brightness", g.brightness.toFloat(), -1f..1f) { set(g.copy(brightness = it.toDouble())) }
            LabeledSlider("Contrast", g.contrast.toFloat(), -1f..1f) { set(g.copy(contrast = it.toDouble())) }
            LabeledSlider("Saturation", g.saturation.toFloat(), -1f..1f) { set(g.copy(saturation = it.toDouble())) }
            LabeledSlider("Warmth", g.warmth.toFloat(), -1f..1f) { set(g.copy(warmth = it.toDouble())) }
            TextButton(onClick = { set(g.copy(brightness = 0.0, contrast = 0.0, saturation = 0.0, warmth = 0.0)) }) {
                Text("Reset", color = EdityColors.Muted)
            }
            Text("Applies to the whole video.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(initial: Grade, onChange: (Grade) -> Unit, onDone: (Grade) -> Unit) {
    var g by remember { mutableStateOf(initial) }
    fun set(next: Grade) { g = next; onChange(next) }
    ModalBottomSheet(onDismissRequest = { onDone(g) }, containerColor = EdityColors.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Filters") { onDone(g) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ColorGrade.filters.forEach { f ->
                    val swatch = ColorGrade.apply(Grade(filter = f.id), 0.85, 0.6, 0.45)
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp)).clickable { set(g.copy(filter = f.id)) }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(swatch[0].toFloat(), swatch[1].toFloat(), swatch[2].toFloat()))
                                .border(if (g.filter == f.id) 3.dp else 0.dp, EdityColors.Golden, RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(f.name, style = MaterialTheme.typography.labelMedium, color = if (g.filter == f.id) EdityColors.Golden else EdityColors.Muted)
                    }
                }
            }
            if (g.filter != "none") {
                Spacer(Modifier.height(12.dp))
                LabeledSlider("Strength", g.intensity.toFloat(), 0f..1f) { set(g.copy(intensity = it.toDouble())) }
            }
        }
    }
}

// ---------------- Captions ----------------

/** Caption look, position, and fixing words the speech model got wrong. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CaptionsSheet(
    plan: EditPlan,
    onStyle: (String) -> Unit,
    onPosition: (Double) -> Unit,
    onEditWord: (Int, String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = remember(plan.words, plan.segments, plan.captions) { Captions.groups(Timeline(plan).words(), CaptionStyles.of(plan.captions).maxWords, CaptionStyles.of(plan.captions).lines) }
    var editing by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var y by remember { mutableStateOf(plan.captions?.y ?: 0.66) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = EdityColors.Surface,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Captions", onDismiss)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (plan.captions?.look != null && PresetLibrary.caption(plan.captions?.preset ?: "")?.look != plan.captions?.look) Chip("Mine", true, {})
                CaptionStyles.all.forEach { s -> Chip(s.name, plan.captions?.look == null && plan.captions?.preset == s.id, { onStyle(s.id) }) }
                // Library styles carry a full look, so they show as picked when the look still matches.
                PresetLibrary.captions.forEach { p ->
                    Chip(p.name, plan.captions?.preset == p.id && plan.captions?.look == p.look, { onStyle(p.id) }, fontFamilyFor(p.look.font))
                }
            }
            Spacer(Modifier.height(8.dp))
            LabeledSlider("Position", y.toFloat(), 0.15f..0.9f) { y = it.toDouble() }
            LaunchedEffect(y) { if (y != plan.captions?.y) onPosition(y) }
            Spacer(Modifier.height(8.dp))
            Text("Tap a word to fix it", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.flatMap { it.words }.forEach { w ->
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp)).background(EdityColors.SurfaceHigh).clickable { editing = w.index to w.text }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) { Text(w.text, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onRemove) { Text("Turn captions off", color = EdityColors.Danger) }
        }
    }
    editing?.let { (index, text) ->
        var value by remember(index) { mutableStateOf(text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = EdityColors.Surface,
            title = { Text("Fix this word", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(40) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = EdityColors.Golden, cursorColor = EdityColors.Golden),
                )
            },
            confirmButton = { TextButton(onClick = { onEditWord(index, value); editing = null }) { Text("Save", color = EdityColors.Golden) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel", color = EdityColors.Muted) } },
        )
    }
}

// ---------------- Busy card ----------------

/** Shown over the editor while a slow job runs. */
@Composable
fun BusyCard(line: String, progress: Float, modifier: Modifier = Modifier) {
    Column(
        modifier
            .padding(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(EdityColors.Surface)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Edi(size = 72.dp)
        Spacer(Modifier.height(8.dp))
        Text(line, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = EdityColors.Golden,
            trackColor = EdityColors.Line,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
        )
    }
}
