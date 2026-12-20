package com.dawray.edity.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dawray.edity.ai.Brain
import com.dawray.edity.ai.BrainDownload
import com.dawray.edity.ai.JobState
import com.dawray.edity.ai.StyleLearning
import com.dawray.edity.data.Format
import com.dawray.edity.data.References
import com.dawray.edity.look.CaptionStyles
import com.dawray.edity.style.StyleLearner
import com.dawray.edity.style.StyleProfile
import com.dawray.edity.style.StyleStore
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What Edi learned from your reference videos and fixes, and the button to (re)learn it. */
@Composable
fun StyleCard(refsVersion: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val learning by StyleLearning.state.collectAsState()
    val version by StyleLearning.version.collectAsState()
    var profile by remember { mutableStateOf<StyleProfile?>(null) }
    var needsLearning by remember { mutableStateOf(false) }
    var refCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(version, refsVersion, learning is JobState.Running) {
        withContext(Dispatchers.IO) {
            val store = StyleStore(context)
            profile = store.load()?.takeIf { it.learned }
            needsLearning = store.needsLearning()
            refCount = References(context).list().size
        }
    }
    Card(modifier) {
        Text("What I've learned", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val p = profile
        if (p == null) {
            Text(
                if (refCount == 0) "Add a few videos above, then I'll study how they're edited." else "Tap below and I'll study your videos. It takes a minute or two each.",
                style = MaterialTheme.typography.bodyMedium,
                color = EdityColors.Muted,
            )
        } else {
            Text(p.feel, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            p.caption?.let { CaptionSample(it, p.captionY) }
            Fact("Mood", p.mood.ifBlank { "steady" })
            Fact("Cuts", "every ${fmt(p.introShot)} s at the start, ${fmt(p.middleShot)} s in the middle, ${fmt(p.outroShot)} s at the end")
            Fact("Zooms", if (p.zoomsPerMinute < 0.5) "none" else "${fmt(p.zoomsPerMinute)} a minute, ${((p.zoomScale - 1) * 100).roundToInt()}% in")
            Fact("Captions", p.caption?.let { captionFacts(it) } ?: "none")
            Fact(
                "Pictures",
                if (p.pictures.perMinute < 0.5) "none" else
                    "${fmt(p.pictures.perMinute)} a minute, ${if (p.pictures.full) "full screen" else "as a card"}, ${fmt(p.pictures.seconds)} s each" +
                        (if (p.pictures.labels.isNotEmpty()) " (${p.pictures.labels.take(3).joinToString(", ").lowercase()})" else ""),
            )
            p.captionPreset?.let { id -> com.dawray.edity.presets.PresetLibrary.caption(id)?.let { Fact("Closest preset", it.name) } }
            Fact(
                "Transitions",
                p.transitions.share.filter { it.value >= 0.03 }.entries.sortedByDescending { it.value }.joinToString(", ") {
                    "${com.dawray.edity.presets.PresetLibrary.transition(it.key).name.lowercase()} on ${(it.value * 100).roundToInt()}% of cuts"
                }.ifBlank { "plain cuts" },
            )
            Fact("Pop-up words", if (p.popups.perMinute < 0.5) "none" else "${fmt(p.popups.perMinute)} a minute, ${fmt(p.popups.seconds)} s each")
            Fact(
                "Sound effects",
                if (!p.sfx.learned) "my usual (whoosh on zooms, pop on pictures)" else
                    p.sfx.rate.filter { it.value >= 0.1 }.entries.joinToString(", ") { (on, r) -> "${p.sfx.sound[on] ?: "pop"} on ${(r * 100).roundToInt()}% of ${on}s" }.ifBlank { "hardly any" },
            )
            Fact("Opening", if (p.title != null) "a title for ${fmt(p.title.seconds)} s" else "straight in, no title")
            Fact("Ending", p.ending?.let { "\u201C${it.text}\u201D for the last ${fmt(it.seconds)} s" } ?: "no closing line")
            Fact("Colour", if (p.grade.isNeutral) "natural" else if (p.grade.filter != "none") p.grade.filter else "tuned")
            Fact("Learned from", "${p.references} video${if (p.references == 1) "" else "s"} and ${p.fixes} fix${if (p.fixes == 1) "" else "es"}")
        }
        Spacer(Modifier.height(16.dp))
        when (val s = learning) {
            is JobState.Running -> Progress(s.progress, s.line)
            else -> {
                if (s is JobState.Failed) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Danger)
                    Spacer(Modifier.height(8.dp))
                }
                if (refCount > 0 && (needsLearning || p == null)) {
                    OutlinedButton(onClick = { StyleLearning.start(context) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (p == null) "Learn my style" else "Update my style", color = EdityColors.Golden)
                    }
                } else if (p != null) {
                    TextButton(onClick = { StyleLearning.reset(context) }) { Text("Start learning over", color = EdityColors.Muted) }
                }
            }
        }
    }
}

/** Edi's brain: download it once to let Edi write titles, pick photos and understand requests. */
@Composable
fun BrainCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by BrainDownload.state.collectAsState()
    val brain = remember { Brain(context) }
    var ready by remember { mutableStateOf(brain.isReady) }
    var partial by remember { mutableStateOf(brain.partialBytes) }
    var confirm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        ready = brain.isReady
        partial = brain.partialBytes
    }
    Card(modifier) {
        Text("Edi's brain", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        when {
            ready -> {
                Text(
                    "Ready. It runs on your phone, so nothing you film or say leaves it. Edi uses it to write titles, pick photo moments, describe your style and understand what you ask.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EdityColors.Muted,
                )
                TextButton(onClick = { confirmDelete = true }) { Text("Remove to free ${Brain.SIZE_LABEL}", color = EdityColors.Muted) }
            }
            state is JobState.Running -> {
                Progress((state as JobState.Running).progress, "Downloading… keep Edity open")
                TextButton(onClick = { BrainDownload.pause() }) { Text("Pause", color = EdityColors.Muted) }
            }
            else -> {
                Text(
                    "An open AI model (Qwen 2.5, free, ${Brain.SIZE_LABEL}) that runs on your phone. Download it once on Wi-Fi. Edity works without it, Edi is just smarter with it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EdityColors.Muted,
                )
                (state as? JobState.Failed)?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it.message, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Danger)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (partial > 0) "Carry on downloading (${Format.size(partial)} done)" else "Download Edi's brain", color = EdityColors.Golden)
                }
            }
        }
    }
    if (confirm) {
        val wifi = remember { onWifi(context) }
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = EdityColors.Surface,
            title = { Text("Download ${Brain.SIZE_LABEL}?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    (if (wifi) "" else "You're not on Wi-Fi, so this will use your mobile data. ") +
                        "It comes from Hugging Face (Google's on-device model page), needs no account, and needs about 1.9 GB free. If it stops, it carries on where it left off.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { confirm = false; BrainDownload.start(context) }) { Text("Download", color = EdityColors.Golden) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Not now", color = EdityColors.Muted) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = EdityColors.Surface,
            title = { Text("Remove Edi's brain?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Frees ${Brain.SIZE_LABEL}. Your style and projects stay. You can download it again any time.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    brain.delete()
                    ready = false
                    partial = 0
                }) { Text("Remove", color = EdityColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep", color = EdityColors.Muted) } },
        )
    }
}

@Composable
private fun Card(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EdityColors.Surface)
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * The learned captions, drawn by the same painter as the preview and export
 * (font, weight, outline, shadow, highlight and how they come in), on a
 * small phone-shaped frame, playing on a loop.
 */
@Composable
private fun CaptionSample(look: com.dawray.edity.plan.CaptionLook, y: Double) {
    val context = LocalContext.current
    val painter = remember(look, y) {
        val said = listOf("This", "is", "how", "your", "captions", "look", "every", "time")
        val words = said.mapIndexed { i, w -> com.dawray.edity.plan.Word("s", 0.1 + i * 0.32, 0.28, w) }
        val plan = com.dawray.edity.plan.EditPlan(
            sources = listOf(com.dawray.edity.plan.Source("s", "", 3.0)),
            segments = listOf(com.dawray.edity.plan.Segment("s", 0.0, 3.0)),
            words = words,
            captions = com.dawray.edity.plan.Captions(look = look, y = y),
        )
        com.dawray.edity.render.OverlayPainter(context, plan)
    }
    val loop = androidx.compose.animation.core.rememberInfiniteTransition(label = "caption")
    val t by loop.animateFloat(
        0f, 2.8f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2800, easing = androidx.compose.animation.core.LinearEasing)),
        label = "t",
    )
    androidx.compose.foundation.Canvas(
        Modifier
            .padding(bottom = 12.dp)
            .width(140.dp)
            .height(249.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF5A6B80), Color(0xFF2A3140)))),
    ) {
        drawIntoCanvas { c -> painter.draw(c.nativeCanvas, t.toDouble(), size.width.toInt(), size.height.toInt()) }
    }
}

@Composable
private fun Progress(progress: Float, line: String) {
    Text(line, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        color = EdityColors.Golden,
        trackColor = EdityColors.Line,
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
    )
}

/** The caption look in plain words: font, weight, colours, outline or shadow, how many words, how they come in. */
private fun captionFacts(c: com.dawray.edity.plan.CaptionLook): String {
    val parts = mutableListOf("${StyleLearner.fontName(c.font)} ${com.dawray.edity.style.FontMatch.weightName(c.weight)}")
    parts += StyleLearner.colourName(c.text) + when (c.highlight) {
        "color" -> if (c.active != c.text) ", said word ${StyleLearner.colourName(c.active)}" else ""
        "box" -> ", ${StyleLearner.colourName(c.activeBox ?: c.active)} box on the said word"
        "scale" -> ", said word bigger"
        else -> ""
    }
    if (c.outline && c.stroke > 0) parts += "${StyleLearner.colourName(c.strokeColor)} outline"
    else if (c.shadow > 0.15) parts += "soft shadow"
    if (c.box != null) parts += "on a ${StyleLearner.colourName(c.box)} box"
    parts += "${c.maxWords} word${if (c.maxWords == 1) "" else "s"}${if (c.lines >= 2) " on 2 lines" else ""}"
    if (c.uppercase) parts += "capitals"
    parts += when (c.animation) {
        "word" -> "one word at a time"
        "pop" -> "pop in"
        "fade" -> "fade in"
        "slide" -> "slide up"
        else -> "no animation"
    }
    return parts.joinToString(", ")
}

private fun fmt(x: Double) = if (x >= 10) x.roundToInt().toString() else "%.1f".format(x)

private fun onWifi(context: Context): Boolean = runCatching {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
    caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
}.getOrDefault(false)
