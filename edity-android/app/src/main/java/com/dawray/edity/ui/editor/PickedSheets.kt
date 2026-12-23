package com.dawray.edity.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dawray.edity.look.CaptionStyles
import com.dawray.edity.plan.CaptionLook
import com.dawray.edity.plan.Hook
import com.dawray.edity.presets.PresetLibrary
import com.dawray.edity.ui.components.*

/** The big title: its words, its look and its size. Changes show on the video straight away. */
@Composable
fun TitleSheet(initial: Hook, suggestion: String?, onChange: (Hook) -> Unit, onDone: (Hook) -> Unit, onCancel: () -> Unit) {
    var h by remember { mutableStateOf(initial) }
    fun set(next: Hook) { h = next; if (next.text.isNotBlank()) onChange(next) }
    EditySheet(onDismissRequest = { if (h.text.isBlank()) onCancel() else onDone(h) }, dim = false) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding()) {
            SheetTitle("Title") { if (h.text.isBlank()) onCancel() else onDone(h) }
            Field(h.text, { set(h.copy(text = it.replace('\n', ' ').take(70))) }, hint = "What's this video about?")
            if (suggestion != null && suggestion != h.text) TextAction("Use \u201C$suggestion\u201D", { set(h.copy(text = suggestion)) }, Modifier.offset(x = (-10).dp))
            Text("Look", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TitleLooks.forEach { (name, look) ->
                    Pill(name, h.look?.copy(size = look.size) == look, { set(h.copy(look = look.copy(size = h.look?.size ?: look.size), text = h.text)) }, fontFamily = fontFamilyFor(look.font))
                }
            }
            h.look?.let { look ->
                Spacer(Modifier.height(10.dp))
                LabeledSlider("Size", look.size.toFloat(), 0.04f..0.11f) { set(h.copy(look = look.copy(size = it.toDouble()))) }
            }
        }
    }
}

/** Title looks: your serif one first, then the caption library's, with nothing that moves or highlights. */
val TitleLooks: List<Pair<String, CaptionLook>> =
    listOf("My style" to com.dawray.edity.style.MyStyle.title.look) +
        PresetLibrary.captions.filter { it.name != "My style" }.map { it.name to it.look.copy(highlight = "none", animation = "pop", maxWords = 20, lines = 2, size = maxOf(it.look.size, 0.075)) }

/** How close one clip is framed. */
@Composable
fun FramingSheet(value: Double, onChange: (Double) -> Unit, onDone: (Double) -> Unit) {
    var v by remember { mutableStateOf(value.toFloat().coerceIn(1f, 1.8f)) }
    EditySheet(onDismissRequest = { onDone(v.toDouble()) }, dim = false) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Closer or wider", "Just this clip.") { onDone(v.toDouble()) }
            Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Wide" to 1f, "Closer" to 1.18f, "Close up" to 1.4f).forEach { (name, s) ->
                    Pill(name, kotlin.math.abs(v - s) < 0.02f, { v = s; onChange(s.toDouble()) })
                }
            }
            EditySlider(v, { v = it; onChange(it.toDouble()) }, 1f..1.8f)
        }
    }
}

/** "2×", "1.5×". */
internal fun speedLabel(v: Double): String = (if (v % 1.0 == 0.0) "%.0f" else if (v * 10 % 1.0 < 1e-6) "%.1f" else "%.2f").format(java.util.Locale.US, v) + "×"

/** How fast one clip (or every clip) plays. The timeline behind it shows the new length as you choose. */
@Composable
fun SpeedSheet(value: Double, seconds: Double, several: Boolean, onChange: (Double, Boolean) -> Unit, onDone: () -> Unit) {
    var v by remember { mutableStateOf(value.toFloat()) }
    var all by remember { mutableStateOf(false) }
    fun set(x: Float) { v = x; onChange(x.toDouble(), all) }
    EditySheet(onDismissRequest = onDone, dim = false) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            SheetTitle("Speed", "${speedLabel(v.toDouble())}. This clip lasts ${"%.1f".format(java.util.Locale.US, seconds / v)} seconds, and your voice keeps its normal pitch.", onDone)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f, 1f, 1.1f, 1.25f, 1.5f, 2f, 3f).forEach { s -> Pill(speedLabel(s.toString().toDouble()), kotlin.math.abs(v - s) < 0.005f, { set(s) }) }
            }
            // Steps of 0.05, so it lands on round numbers.
            EditySlider(v.coerceIn(0.5f, 3f), { x -> set(Math.round(x * 20) / 20f) }, 0.5f..3f)
            if (several) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Just this clip", !all, { all = false; onChange(v.toDouble(), false) })
                Pill("Every clip", all, { all = true; onChange(v.toDouble(), true) })
            }
        }
    }
}
