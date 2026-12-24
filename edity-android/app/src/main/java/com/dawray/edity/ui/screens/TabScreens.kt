package com.dawray.edity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.Format
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.edit.ProjectCard
import com.dawray.edity.edit.Projects
import com.dawray.edity.plan.Kind
import com.dawray.edity.style.EditAnswers
import com.dawray.edity.ui.components.*
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** AI editing tab: one button that edits your clips, and whose look the edit gets. */
@Composable
fun AiEditingScreen(
    store: SettingsStore,
    onEditClips: (List<String>, Kind?, EditAnswers) -> Unit,
    onFindClips: (String, EditAnswers) -> Unit,
    bottomPadding: Dp,
    /** An edit is still going, and there's only room for one at a time. */
    busy: Boolean = false,
    onSeeEdit: () -> Unit = {},
) {
    var wait by remember { mutableStateOf(false) }
    if (wait) OneAtATime(onSee = { wait = false; onSeeEdit() }, onClose = { wait = false })
    var kind by remember { mutableStateOf<Kind?>(null) }
    val pick = rememberAiStart(busy, onSeeEdit) { clips, answers -> onEditClips(clips, kind, answers) }
    // The picked video waits here while the quick questions are answered.
    var pendingLong by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val pickLong = rememberVideoPicker(single = true) { uris -> uris.firstOrNull()?.let { pendingLong = it.toString() } }
    pendingLong?.let { video ->
        QuickQuestions(1, onCancel = { pendingLong = null }) { answers ->
            pendingLong = null
            onFindClips(video, answers)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp)) {
        Dawn(
            Modifier.fillMaxWidth().height(296.dp),
            behind = { Edi(Modifier.align(Alignment.BottomStart).offset(x = 28.dp, y = (-30).dp), size = 116.dp) },
        ) {
            Text(
                "pick your clips,\ni’ll do the rest",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.statusBarsPadding().padding(start = EditySpace.edge, top = 28.dp),
            )
        }
        Column(Modifier.padding(horizontal = EditySpace.edge)) {
            GoldenButton("Edit my clips", onClick = pick, modifier = Modifier.offset(y = (-12).dp))
            Text(
                "You read it through, fix what you like, and save. I learn from what you change.",
                style = MaterialTheme.typography.bodyMedium,
                color = EdityColors.Muted,
                modifier = Modifier.padding(bottom = 20.dp),
            )
            KindPicker(kind, onPick = { kind = it })
            Spacer(Modifier.height(20.dp))
            Group {
                GroupRow(
                    "Find the best clips",
                    detail = "Pick one long video. I find the 3 strongest moments and edit each one as a Short.",
                    icon = Icons.Rounded.ContentCut,
                    end = RowEnd.Chevron,
                    onClick = { if (busy) wait = true else pickLong() },
                )
            }
        }
        StyleSection(store)
        Column(Modifier.padding(horizontal = EditySpace.edge)) {
            GroupTitle("Edi's brain")
            BrainCard()
        }
    }
}

/**
 * Starts an AI edit from any screen: pick clips, answer a few taps, go.
 * While another edit is still running it says so instead.
 */
@Composable
fun rememberAiStart(busy: Boolean, onSeeEdit: () -> Unit, onGo: (List<String>, EditAnswers) -> Unit): () -> Unit {
    var wait by remember { mutableStateOf(false) }
    if (wait) OneAtATime(onSee = { wait = false; onSeeEdit() }, onClose = { wait = false })
    // Picked clips wait here while the quick questions are answered, even if the phone turns or Android closes us.
    var pending by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<List<String>?>(null) }
    val pick = rememberVideoPicker { uris -> if (uris.isNotEmpty()) pending = uris.map { it.toString() } }
    pending?.let { clips ->
        QuickQuestions(clips.size, onCancel = { pending = null }) { answers ->
            pending = null
            onGo(clips, answers)
        }
    }
    return { if (busy) wait = true else pick() }
}

/** Said instead of quietly ignoring new clips while an edit is still going. */
@Composable
fun OneAtATime(onSee: () -> Unit, onClose: () -> Unit) = androidx.compose.material3.AlertDialog(
    onDismissRequest = onClose,
    containerColor = EdityColors.Sheet,
    title = { Text("i’m still on your last edit", style = MaterialTheme.typography.titleLarge) },
    text = { Text("I can do one at a time. Wait for it to finish, or stop it, then pick your new videos.", color = EdityColors.Muted) },
    confirmButton = { com.dawray.edity.ui.components.TextAction("Show me", onSee) },
    dismissButton = { com.dawray.edity.ui.components.TextAction("OK", onClose, color = EdityColors.Muted) },
)

/** Talking to camera, voiceover or montage: Edi works it out, or you say. */
@Composable
private fun KindPicker(kind: Kind?, onPick: (Kind?) -> Unit) {
    val kinds = listOf(null, Kind.Talking, Kind.Voiceover, Kind.Montage)
    Column(Modifier.fillMaxWidth()) {
        Segmented(listOf("Auto", "Talking", "Voiceover", "Montage"), kinds.indexOf(kind), onSelect = { onPick(kinds[it]) })
        Text(
            when (kind) {
                null -> "I'll work out what kind of video it is."
                Kind.Talking -> "You talking to camera. Pauses, ums and retakes cut, closer shots on your face, captions clear of it."
                Kind.Voiceover -> "Your voice over other footage. Pauses cut, full-screen pictures over your voice."
                Kind.Montage -> "Little or no talking. Short pieces of every clip, cut to a song from your music folder."
            },
            style = MaterialTheme.typography.bodySmall,
            color = EdityColors.Muted,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
    }
}

/** Normal editing tab: jump back into the last project or start a fresh one by hand. */
@Composable
fun NormalEditingScreen(onOpen: (String) -> Unit, bottomPadding: Dp) {
    val context = LocalContext.current
    val projects = remember { Projects(context) }
    val scope = rememberCoroutineScope()
    var recent by remember { mutableStateOf<List<ProjectCard>>(emptyList()) }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { recent = withContext(Dispatchers.IO) { projects.cards().take(4) } }
    val pick = rememberVideoPicker { uris ->
        creating = true
        scope.launch {
            val made = withContext(Dispatchers.IO) { runCatching { projects.create(uris.map { it.toString() }) } }
            creating = false
            made.onSuccess(onOpen).onFailure { error = it.message ?: "I couldn't open those clips." }
        }
    }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp)) {
            LargeTitle("Normal editing")
            Column(Modifier.padding(horizontal = EditySpace.edge)) {
                recent.firstOrNull()?.let { card -> ContinueCard(card) { onOpen(card.id) } }
                    ?: Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Edi(size = 120.dp)
                        Spacer(Modifier.height(16.dp))
                        Text("you're the editor", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text("Cut, caption and score your clips by hand. I'm in the corner if you need me.", style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted, textAlign = TextAlign.Center)
                    }
                Spacer(Modifier.height(16.dp))
                GoldenButton("New edit", onClick = pick, enabled = !creating)
                if (recent.size > 1) {
                    GroupTitle("Recent")
                    Group {
                        recent.drop(1).forEachIndexed { i, card ->
                            if (i > 0) RowLine(start = 74.dp)
                            RecentRow(card) { onOpen(card.id) }
                        }
                    }
                }
            }
        }
        if (creating) Working("Lining up your clips…")
    }
    error?.let { Notice(it) { error = null } }
}

@Composable
private fun ContinueCard(card: ProjectCard, onOpen: () -> Unit) {
    Row(
        Modifier.press(scale = 0.98f, onClick = onOpen).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(EdityColors.Surface).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(card.cover, Modifier.width(104.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("Carry on with", style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted)
            Text(card.name.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(cardFacts(card), style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = EdityColors.Muted)
    }
}

@Composable
private fun RecentRow(card: ProjectCard, onOpen: () -> Unit) {
    Row(
        Modifier.press(scale = 0.985f, onClick = onOpen).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(card.cover, Modifier.width(44.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(card.name.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(cardFacts(card), style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = EdityColors.Muted)
    }
}

private fun cardFacts(card: ProjectCard) = "${Format.time(card.duration)} · ${Format.age(System.currentTimeMillis(), card.updatedAt)}"

/** First launch: say what it does, and offer to add reference videos (they can come later). */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().background(EdityColors.Navy).navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Dawn(
                Modifier.fillMaxWidth().height(400.dp),
                behind = { Edi(Modifier.align(Alignment.BottomCenter).offset(y = (-36).dp), size = 156.dp) },
            ) {
                Text(
                    "hi, i’m edi.\ni edit like you do.",
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.statusBarsPadding().padding(start = EditySpace.edge, top = 40.dp, end = EditySpace.edge),
                )
            }
            Text(
                "Your style is already built in: tight cuts, three-word captions, a serif title and groups of real photos. Everything happens on this phone.",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = EditySpace.edge),
            )
            Spacer(Modifier.height(32.dp))
            Text("Love how another video is edited?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = EditySpace.edge))
            Text("Add it, and I can copy its look too.", style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, modifier = Modifier.padding(start = EditySpace.edge, top = 2.dp, bottom = 14.dp))
            ReferenceRow(Modifier.fillMaxWidth())
        }
        GoldenButton("Start editing", onClick = onDone, modifier = Modifier.padding(horizontal = EditySpace.edge, vertical = 16.dp))
    }
}
