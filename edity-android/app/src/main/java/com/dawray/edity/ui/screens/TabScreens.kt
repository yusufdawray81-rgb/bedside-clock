package com.dawray.edity.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.dawray.edity.data.Format
import com.dawray.edity.edit.ProjectCard
import com.dawray.edity.edit.Projects
import com.dawray.edity.plan.Kind
import com.dawray.edity.ui.components.Cover
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.EdiSays
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.components.QuietButton
import com.dawray.edity.ui.components.ReferenceRow
import com.dawray.edity.ui.components.rememberVideoPicker
import com.dawray.edity.ui.theme.EdityColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** AI editing tab: your reference videos, what Edi learned from them, and one button that edits your clips. */
@Composable
fun AiEditingScreen(
    onEditClips: (List<String>, Kind?, com.dawray.edity.style.EditAnswers) -> Unit,
    onFindClips: (String, com.dawray.edity.style.EditAnswers) -> Unit,
    bottomPadding: Dp,
) {
    var kind by remember { mutableStateOf<Kind?>(null) }
    // Picked clips wait here while the quick questions are answered.
    var pendingClips by remember { mutableStateOf<List<String>?>(null) }
    var pendingLong by remember { mutableStateOf<String?>(null) }
    val pick = rememberVideoPicker { uris -> if (uris.isNotEmpty()) pendingClips = uris.map { it.toString() } }
    val pickLong = rememberVideoPicker { uris -> uris.firstOrNull()?.let { pendingLong = it.toString() } }
    pendingClips?.let { clips ->
        QuickQuestions(clips.size, onCancel = { pendingClips = null }) { answers ->
            pendingClips = null
            onEditClips(clips, kind, answers)
        }
    }
    pendingLong?.let { video ->
        QuickQuestions(1, onCancel = { pendingLong = null }) { answers ->
            pendingLong = null
            onFindClips(video, answers)
        }
    }
    var refsVersion by remember { mutableStateOf(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp),
    ) {
        Text("AI editing", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp))
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Edi(size = 72.dp)
                Spacer(Modifier.width(8.dp))
                EdiSays("Pick your clips and I'll edit them in your style. Then fix anything you like on the timeline, and I'll learn from it.", Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            KindPicker(kind, onPick = { kind = it })
            Spacer(Modifier.height(12.dp))
            GoldenButton("Edit my clips", onClick = pick)
            Spacer(Modifier.height(8.dp))
            QuietButton("Find the best clips in a long video", onClick = pickLong)
            Text(
                "Pick one long video (like your weekly YouTube video). I find the 3 moments most likely to do well as Shorts and edit each one.",
                style = MaterialTheme.typography.bodyMedium,
                color = EdityColors.Muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Text(
            "Your style",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 20.dp, top = 24.dp),
        )
        Text(
            "Videos whose editing you love. I study exactly how they are made: the captions (font, size, colour, outline, animation), cuts, zooms, transitions, pictures, pop-up words, sound effects and colour. Not the music. All on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = EdityColors.Muted,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        )
        ReferenceRow(Modifier.fillMaxWidth(), onChanged = { refsVersion++ })
        Spacer(Modifier.height(16.dp))
        StyleCard(refsVersion, Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(12.dp))
        BrainCard(Modifier.padding(horizontal = 20.dp))
    }
}

/** Talking to camera, voiceover or montage: Edi works it out, or you say. */
@Composable
private fun KindPicker(kind: Kind?, onPick: (Kind?) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KindPill("Auto", kind == null, Modifier.weight(1f)) { onPick(null) }
            KindPill("Talking", kind == Kind.Talking, Modifier.weight(1f)) { onPick(Kind.Talking) }
            KindPill("Voiceover", kind == Kind.Voiceover, Modifier.weight(1.2f)) { onPick(Kind.Voiceover) }
            KindPill("Montage", kind == Kind.Montage, Modifier.weight(1.1f)) { onPick(Kind.Montage) }
        }
        Text(
            when (kind) {
                null -> "I'll work out if it's you talking to camera, a voiceover or a montage, and edit it to suit."
                Kind.Talking -> "You talking to camera: pauses and ums cut, zooms on your face, captions clear of it."
                Kind.Voiceover -> "Your voice over other footage: pauses cut, no face zooms, full-screen pictures over your voice."
                Kind.Montage -> "Little or no talking: short pieces of every clip, cut to the beat of a song from your music folder."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = EdityColors.Muted,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun KindPill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) EdityColors.Golden else EdityColors.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) EdityColors.Navy else EdityColors.Cream, maxLines = 1)
    }
}

/** Normal editing tab: jump back into the last project or start a fresh one by hand. */
@Composable
fun NormalEditingScreen(onOpen: (String) -> Unit, bottomPadding: Dp) {
    val context = LocalContext.current
    val projects = remember { Projects(context) }
    val scope = rememberCoroutineScope()
    var last by remember { mutableStateOf<ProjectCard?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { last = withContext(Dispatchers.IO) { projects.cards().firstOrNull() } }
    val pick = rememberVideoPicker { uris ->
        creating = true
        scope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { projects.create(uris.map { it.toString() }) }.getOrNull() }
            creating = false
            id?.let(onOpen)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = bottomPadding + 16.dp),
    ) {
        Text("Normal editing", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp, bottom = 16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Edi(size = 72.dp)
            Spacer(Modifier.width(8.dp))
            EdiSays("Let's edit. Pick up where you left off, or start fresh.", Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
        last?.let { card ->
            Text("Continue", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EdityColors.Surface)
                    .clickable { onOpen(card.id) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(card.cover, Modifier.width(72.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(card.name.ifBlank { "New project" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${Format.time(card.duration)} · edited ${Format.age(System.currentTimeMillis(), card.updatedAt)} ago",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EdityColors.Muted,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        GoldenButton(if (creating) "Lining up your clips…" else "New edit", onClick = pick, enabled = !creating)
    }
}

/** First launch: ask for reference videos. They can be added later from the AI editing tab too. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    Box(Modifier.fillMaxSize().background(EdityColors.Navy).safeDrawingPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Edi(size = 140.dp)
            Spacer(Modifier.height(16.dp))
            Text("Show me how you like it edited", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                "Add a few videos whose editing you love, from your gallery. I'll keep them here and learn their captions, cuts, zooms and music.",
                style = MaterialTheme.typography.bodyLarge,
                color = EdityColors.Muted,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(24.dp))
            ReferenceRow(Modifier.fillMaxWidth())
            Spacer(Modifier.height(32.dp))
            Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GoldenButton("Continue", onClick = onDone)
                TextButton(onClick = onDone) { Text("Skip for now", color = EdityColors.Muted) }
            }
        }
    }
}
