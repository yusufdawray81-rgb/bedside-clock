package com.dawray.edity.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.dawray.edity.ui.components.*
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

// ---------------- Text ----------------

/** Writing and styling text: the words, font, colour, background and alignment. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TextSheet(initial: Layer, onCancel: () -> Unit, onDone: (Layer) -> Unit) {
    var layer by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    EditySheet(onDismissRequest = onCancel) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
            SheetTitle(if (initial.text.isBlank()) "Add text" else "Edit text") { if (layer.text.isNotBlank()) onDone(layer) else onCancel() }
            Field(layer.text, { layer = layer.copy(text = it.take(200)) }, hint = "Type something", singleLine = false, minLines = 2, focus = focus)
            Text("Font", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerFonts.forEach { (id, name) ->
                    Pill(name, layer.font == id, { layer = layer.copy(font = id) }, fontFamily = fontFamilyFor(id))
                }
            }
            Text("Colour", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LayerColors.forEach { c ->
                    Box(
                        Modifier
                            .press(scale = 0.88f) { layer = layer.copy(color = c) }
                            .size(40.dp)
                            .border(2.5.dp, if (layer.color == c) EdityColors.Golden else Color.Transparent, CircleShape)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(hex(c)),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("shadow" to "Shadow", "box" to "Box", "outline" to "Outline", "none" to "Plain").forEach { (id, name) ->
                        Pill(name, layer.bg == id, { layer = layer.copy(bg = id) })
                    }
                }
                val alignIcon = when (layer.align) {
                    "left" -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                    "right" -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    else -> Icons.Rounded.FormatAlignCenter
                }
                RoundButton(alignIcon, "Align ${layer.align}", {
                    layer = layer.copy(align = when (layer.align) { "center" -> "left"; "left" -> "right"; else -> "center" })
                }, Modifier.padding(start = 8.dp))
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
    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Stickers")
            Tiles(6) { w ->
                Stickers.forEach { e ->
                    Box(
                        Modifier.press(scale = 0.88f) { onPick(e) }.size(w).clip(RoundedCornerShape(16.dp)).background(EdityColors.SurfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) { Text(e, fontSize = 30.sp) }
                }
            }
        }
    }
}

// ---------------- Sound effects ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SfxSheet(onDismiss: () -> Unit, onPreview: (String) -> Unit, onAdd: (String, String) -> Unit) {
    EditySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Sound FX", "Tap to hear one. Add puts it at the playhead.")
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                PresetLibrary.sfxGroups.forEach { group ->
                    Text(group, style = MaterialTheme.typography.titleSmall, color = EdityColors.Muted, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    PresetLibrary.sfx.filter { it.group == group }.forEach { fx ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPreview(fx.id) }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RoundButton(Icons.Rounded.PlayArrow, "Play ${fx.name}", { onPreview(fx.id) })
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(fx.name, style = MaterialTheme.typography.titleMedium)
                                Text("For ${fx.use}", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
                            }
                            TextAction("Add", { onAdd(fx.id, fx.name) })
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
    EditySheet(onDismissRequest = { onDone(g) }, dim = false) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Adjust", "Changes the whole video.") { onDone(g) }
            LabeledSlider("Brightness", g.brightness.toFloat(), -1f..1f) { set(g.copy(brightness = it.toDouble())) }
            LabeledSlider("Contrast", g.contrast.toFloat(), -1f..1f) { set(g.copy(contrast = it.toDouble())) }
            LabeledSlider("Saturation", g.saturation.toFloat(), -1f..1f) { set(g.copy(saturation = it.toDouble())) }
            LabeledSlider("Warmth", g.warmth.toFloat(), -1f..1f) { set(g.copy(warmth = it.toDouble())) }
            TextAction("Reset", { set(g.copy(brightness = 0.0, contrast = 0.0, saturation = 0.0, warmth = 0.0)) }, Modifier.offset(x = (-10).dp), color = EdityColors.Muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(initial: Grade, frame: androidx.compose.ui.graphics.ImageBitmap?, onChange: (Grade) -> Unit, onDone: (Grade) -> Unit) {
    var g by remember { mutableStateOf(initial) }
    fun set(next: Grade) { g = next; onChange(next) }
    EditySheet(onDismissRequest = { onDone(g) }, dim = false) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Filters") { onDone(g) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ColorGrade.filters.forEach { f ->
                    // Your own video in every filter, so you're choosing by eye and not by name.
                    val tint = remember(f.id) { filterMatrix(Grade(filter = f.id)) }
                    Column(
                        Modifier.press { set(g.copy(filter = f.id)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(68.dp, 92.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(EdityColors.SurfaceHigh)
                                .border(2.5.dp, if (g.filter == f.id) EdityColors.Golden else Color.Transparent, RoundedCornerShape(16.dp)),
                        ) {
                            if (frame != null) androidx.compose.foundation.Image(
                                frame, null, Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(tint),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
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

/** The export's own colour maths, for a picture on screen (which counts 0 to 255). */
private fun filterMatrix(g: Grade): androidx.compose.ui.graphics.ColorMatrix {
    val m = ColorGrade.rowMajor(g)
    return androidx.compose.ui.graphics.ColorMatrix(
        FloatArray(20) { i ->
            val row = m[i / 5]
            when (i % 5) {
                3 -> if (i / 5 == 3) 1f else 0f
                4 -> if (i / 5 == 3) 0f else (row[3] * 255).toFloat()
                else -> row[i % 5].toFloat()
            }
        },
    )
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
    val groups = remember(plan.words, plan.segments, plan.captions) { Captions.forStyle(Timeline(plan).words(), CaptionStyles.of(plan.captions)) }
    var editing by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var y by remember { mutableStateOf(plan.captions?.y ?: 0.66) }
    EditySheet(onDismissRequest = onDismiss, dim = false) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Captions", onDone = onDismiss)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (plan.captions?.look != null && PresetLibrary.captions.none { it.look == plan.captions?.look }) Pill("This video's", true, {})
                // Library styles carry a full look, so they show as picked when the look still matches.
                PresetLibrary.captions.forEach { p ->
                    Pill(p.name, plan.captions?.look == p.look, { onStyle(p.id) }, fontFamily = fontFamilyFor(p.look.font))
                }
                CaptionStyles.all.forEach { s -> Pill(s.name, plan.captions?.look == null && plan.captions?.preset == s.id, { onStyle(s.id) }) }
            }
            Spacer(Modifier.height(8.dp))
            LabeledSlider("Position", y.toFloat(), 0.15f..0.9f) { y = it.toDouble() }
            LaunchedEffect(y) { if (y != plan.captions?.y) onPosition(y) }
            Spacer(Modifier.height(8.dp))
            Text("Tap a word to fix it", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.flatMap { it.words }.forEach { w ->
                        Box(
                            Modifier.clip(RoundedCornerShape(10.dp)).background(EdityColors.SurfaceHigh).clickable { editing = w.index to w.text }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) { Text(w.text, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            TextAction("Turn captions off", onRemove, Modifier.offset(x = (-10).dp), color = EdityColors.Danger)
        }
    }
    editing?.let { (index, text) ->
        com.dawray.edity.ui.screens.NameDialog("Fix this word", text, onClose = { editing = null }, limit = 40) { onEditWord(index, it); editing = null }
    }
}

// ---------------- Busy card ----------------

/** Shown over the editor while a slow job runs. */
@Composable
fun BusyCard(line: String, progress: Float, modifier: Modifier = Modifier) {
    Column(
        modifier
            .padding(24.dp)
            .widthIn(max = 320.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(EdityColors.Sheet)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Edi(size = 88.dp)
        Spacer(Modifier.height(8.dp))
        Text(line, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        GoldBar(progress)
    }
}
