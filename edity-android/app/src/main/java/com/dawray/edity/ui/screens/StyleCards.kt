package com.dawray.edity.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import com.dawray.edity.data.AppPrefs
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EditySpace
import com.dawray.edity.ui.theme.Motion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.dawray.edity.ai.Brain
import com.dawray.edity.ai.BrainDownload
import com.dawray.edity.ai.JobState
import com.dawray.edity.ai.StyleLearning
import com.dawray.edity.data.Format
import com.dawray.edity.data.References
import com.dawray.edity.style.StyleLearner
import com.dawray.edity.style.StyleProfile
import com.dawray.edity.style.StyleStore
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Whose look AI edits get, the videos to copy from, and what Edi measured in them. */
@Composable
fun StyleSection(settings: SettingsStore) {
    val context = LocalContext.current
    val learning by StyleLearning.state.collectAsState()
    val version by StyleLearning.version.collectAsState()
    var refsVersion by remember { mutableIntStateOf(0) }
    var source by remember { mutableStateOf(settings.prefs.styleSource) }
    var profile by remember { mutableStateOf<StyleProfile?>(null) }
    var needsLearning by remember { mutableStateOf(false) }
    var refs by remember { mutableStateOf<List<String>>(emptyList()) }
    var open by rememberSaveable { mutableStateOf(false) }
    // Studied by itself once per choice; after a failure it waits for a tap.
    val tried = remember { mutableSetOf<String>() }

    fun choose(next: String) {
        source = next
        settings.prefs.styleSource = next
    }
    LaunchedEffect(version, refsVersion, source, learning is JobState.Running) {
        val chosen = source
        val list = withContext(Dispatchers.IO) { References(context).list().map { it.file.nameWithoutExtension } }
        refs = list
        // The copied video was removed: back to the built-in style.
        if (chosen.startsWith(AppPrefs.STYLE_REF) && chosen.removePrefix(AppPrefs.STYLE_REF) !in list || chosen == AppPrefs.STYLE_MIX && list.isEmpty()) {
            choose(AppPrefs.STYLE_HOUSE)
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val store = StyleStore(context, chosen)
            profile = store.load()
            needsLearning = store.needsLearning()
        }
        if (needsLearning && learning !is JobState.Running && tried.add("$chosen/${list.size}")) StyleLearning.start(context)
    }

    val copying = source.startsWith(AppPrefs.STYLE_REF)
    Column(Modifier.padding(horizontal = EditySpace.edge)) {
        GroupTitle("Style")
        Group {
            GroupRow(
                "My style",
                detail = "Tight cuts, three-word captions, a lowercase serif title and groups of real photos.",
                end = if (source == AppPrefs.STYLE_HOUSE) RowEnd.Check else RowEnd.Empty,
                onClick = { choose(AppPrefs.STYLE_HOUSE) },
            )
            RowLine()
            GroupRow(
                "Copy one video",
                detail = when {
                    refs.isEmpty() -> "Add a video below, then I can copy how it's edited."
                    copying -> "Copying the one with the gold ring. Tap another to switch."
                    else -> "Match one of the videos below as closely as I can."
                },
                end = if (copying) RowEnd.Check else RowEnd.Empty,
                enabled = refs.isNotEmpty(),
                titleColor = if (refs.isEmpty()) EdityColors.Muted else EdityColors.Cream,
                onClick = { if (!copying) choose(AppPrefs.STYLE_REF + refs.last()) },
            )
            RowLine()
            GroupRow(
                "Mix all my videos",
                detail = "An average of everything below.",
                end = if (source == AppPrefs.STYLE_MIX) RowEnd.Check else RowEnd.Empty,
                enabled = refs.isNotEmpty(),
                titleColor = if (refs.isEmpty()) EdityColors.Muted else EdityColors.Cream,
                onClick = { choose(AppPrefs.STYLE_MIX) },
            )
        }
        Spacer(Modifier.height(16.dp))
    }
    ReferenceRow(
        Modifier.fillMaxWidth(),
        selected = source.removePrefix(AppPrefs.STYLE_REF).takeIf { copying },
        onSelect = { choose(AppPrefs.STYLE_REF + it) },
        onChanged = { refsVersion++ },
    )
    Column(Modifier.padding(horizontal = EditySpace.edge)) {
        GroupNote("Videos whose editing you love. I study the captions, cuts, shot sizes, pictures, sound effects and colour, but not the music.")
        when (val s = learning) {
            is JobState.Running -> Panel { Progress(s.progress, s.line) }
            is JobState.Failed -> Panel {
                Text(s.message, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                QuietButton("Try again", onClick = { StyleLearning.start(context) })
            }
            JobState.Idle -> {}
        }
        profile?.takeIf { it.learned || it.builtIn }?.let { p ->
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(EditySpace.radius)).background(EdityColors.Surface).animateContentSize(Motion.smooth())) {
                Row(
                    Modifier.clickable { open = !open }.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("What this style does", style = MaterialTheme.typography.titleMedium)
                        Text(p.feel, style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted, modifier = Modifier.padding(top = 2.dp))
                    }
                    val turn by animateFloatAsState(if (open) 180f else 0f, Motion.smooth(), label = "chevron")
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (open) "Show less" else "Show more", tint = EdityColors.Muted, modifier = Modifier.padding(start = 12.dp).rotate(turn))
                }
                if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    StyleFacts(p)
                    if (!p.builtIn || p.fixes > 0) TextAction("Start over", { tried.clear(); StyleLearning.reset(context) }, Modifier.offset(x = (-10).dp), color = EdityColors.Danger)
                }
            }
        }
    }
}

@Composable
private fun StyleFacts(p: StyleProfile) {
    p.caption?.let { CaptionSample(it, p.captionY) }
    Fact("Cuts", "every ${fmt(p.introShot)} s at the start, ${fmt(p.middleShot)} s in the middle, ${fmt(p.outroShot)} s at the end")
    p.framing?.takeIf { f -> f.scales.any { it > 1.03 } }?.let { f -> Fact("Shot sizes", "wide and closer in turn, up to ${((f.scales.max() - 1) * 100).roundToInt()}% closer") }
    Fact("Slow zooms", if (p.zoomsPerMinute < 0.5) "none" else "${fmt(p.zoomsPerMinute)} a minute, ${((p.zoomScale - 1) * 100).roundToInt()}% in")
    Fact("Captions", p.caption?.let { captionFacts(it) } ?: "none")
    Fact(
        "Pictures",
        if (p.pictures.perMinute < 0.5) "none" else
            "${if (p.pictures.full) "full screen" else if (p.pictures.cluster > 1) "in groups of ${p.pictures.cluster}" else "as a card"}, ${fmt(p.pictures.seconds)} s each" +
                (if (p.pictures.labels.isNotEmpty()) " (${p.pictures.labels.take(3).joinToString(", ").lowercase()})" else ""),
    )
    Fact(
        "Transitions",
        p.transitions.share.filter { it.value >= 0.03 }.entries.sortedByDescending { it.value }.joinToString(", ") {
            "${com.dawray.edity.presets.PresetLibrary.transition(it.key).name.lowercase()} on ${(it.value * 100).roundToInt()}% of cuts"
        }.ifBlank { "plain cuts" },
    )
    Fact("Pop-up words", if (p.popups.perMinute < 0.5) "none" else "${fmt(p.popups.perMinute)} a minute, ${fmt(p.popups.seconds)} s each")
    Fact(
        "Sounds",
        if (!p.sfx.learned) "whoosh on zooms, pop on pictures" else
            p.sfx.rate.filter { it.value >= 0.1 }.entries.joinToString(", ") { (on, r) -> "${p.sfx.sound[on] ?: "pop"} on ${(r * 100).roundToInt()}% of ${on}s" }.ifBlank { "hardly any" },
    )
    Fact("Opening", p.title?.let { if (it.withHook) "a title while you say the hook" else "a title for ${fmt(it.seconds)} s" } ?: "straight in, no title")
    Fact("Ending", p.ending?.let { "\u201C${it.text}\u201D for the last ${fmt(it.seconds)} s" } ?: "no closing line")
    Fact("Colour", if (p.grade.isNeutral) "natural" else if (p.grade.filter != "none") p.grade.filter else "tuned")
    val from = listOfNotNull(
        if (p.builtIn) "the edit you showed me" else if (p.references > 0) "${p.references} video${if (p.references == 1) "" else "s"}" else null,
        if (p.fixes > 0) "${p.fixes} fix${if (p.fixes == 1) "" else "es"} of yours" else null,
    )
    if (from.isNotEmpty()) Fact("Learned from", from.joinToString(" and "))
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
    Panel(modifier) {
        when {
            ready -> {
                Text(
                    "Ready. It runs on your phone, so nothing you film or say leaves it. Edi uses it to write titles, pick photo moments, describe your style and understand what you ask.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EdityColors.Muted,
                )
                TextAction("Remove to free ${Brain.SIZE_LABEL}", { confirmDelete = true }, Modifier.offset(x = (-10).dp), color = EdityColors.Muted)
            }
            state is JobState.Running -> {
                Progress((state as JobState.Running).progress, "Downloading… keep Edity open")
                TextAction("Pause", { BrainDownload.pause() }, Modifier.offset(x = (-10).dp), color = EdityColors.Muted)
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
                QuietButton(if (partial > 0) "Carry on downloading (${Format.size(partial)} done)" else "Download Edi's brain", onClick = { confirm = true })
            }
        }
    }
    if (confirm) {
        val wifi = remember { onWifi(context) }
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = EdityColors.Sheet,
            title = { Text("Download ${Brain.SIZE_LABEL}?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    (if (wifi) "" else "You're not on Wi-Fi, so this will use your mobile data. ") +
                        "It comes from Hugging Face (Google's on-device model page), needs no account, and needs about 1.9 GB free. If it stops, it carries on where it left off.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextAction("Download", { confirm = false; BrainDownload.start(context) }) },
            dismissButton = { TextAction("Not now", { confirm = false }, color = EdityColors.Muted) },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = EdityColors.Sheet,
            title = { Text("Remove Edi's brain?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Frees ${Brain.SIZE_LABEL}. Your style and projects stay. You can download it again any time.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextAction("Remove", {
                    confirmDelete = false
                    brain.delete()
                    ready = false
                    partial = 0
                }, color = EdityColors.Danger)
            },
            dismissButton = { TextAction("Keep", { confirmDelete = false }, color = EdityColors.Muted) },
        )
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(EditySpace.radius))
            .background(EdityColors.Surface)
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, modifier = Modifier.width(104.dp))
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
    GoldBar(progress)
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
