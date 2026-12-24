package com.dawray.edity.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawray.edity.edit.Check
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.ui.components.GoldBar
import com.dawray.edity.ui.components.GoldenButton
import com.dawray.edity.ui.components.RoundButton
import com.dawray.edity.ui.components.TextAction
import com.dawray.edity.ui.components.dawnSky
import com.dawray.edity.ui.components.press
import com.dawray.edity.ui.components.rememberSmallImage
import com.dawray.edity.ui.components.rememberTick
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace
import com.dawray.edity.ui.theme.Serif
import java.io.File
import kotlin.math.roundToInt

/** What the quick check can ask the editor to do. */
class CheckActions(
    val close: () -> Unit,
    val play: () -> Unit,
    val seek: (Double) -> Unit,
    val undo: () -> Unit,
    val commit: (EditPlan) -> Unit,
    val fixWord: (Int) -> Unit,
    val title: () -> Unit,
    val swapPhoto: (Int) -> Unit,
    val addPhoto: () -> Unit,
    val editMore: () -> Unit,
    val save: () -> Unit,
)

/**
 * After an AI edit: read it, fix what's wrong with a tap, save it. The words
 * are the video, in order. Cut words are crossed out where they were said, and
 * photos sit after the word they show with.
 */
@Composable
fun QuickCheck(
    plan: EditPlan,
    dir: File,
    time: () -> Double,
    playing: Boolean,
    canUndo: Boolean,
    note: String?,
    actions: CheckActions,
    preview: @Composable (Modifier) -> Unit,
) {
    val script = remember(plan.words, plan.segments, plan.overlays) { Check.read(plan) }
    var picked by remember(script) { mutableStateOf<Check.Piece?>(null) }
    var photo by remember(script) { mutableStateOf<Int?>(null) }
    val now by remember(script) { derivedStateOf { Check.wordAt(script, time()) } }
    val list = rememberLazyListState()
    val tick = rememberTick()
    // Read along while it plays, unless a finger is on the list.
    val line by remember(script) { derivedStateOf { script.indexOfFirst { l -> l.any { it === now } } } }
    LaunchedEffect(line, playing) { if (playing && line >= 0 && !list.isScrollInProgress) list.animateScrollToItem(line) }
    val flagged = remember(script) { script.flatten().filterIsInstance<Check.Said>().filter { it.look != null } }

    fun pick(p: Check.Piece, k: Int? = null) {
        tick()
        if (picked === p && photo == k) { picked = null; photo = null } else {
            picked = p
            photo = k
            actions.seek(p.at + 0.01)
        }
    }

    Column(Modifier.fillMaxSize().background(EdityColors.Navy)) {
        Column(Modifier.fillMaxWidth().dawnSky().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 10.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.Close, "Close", actions.close, filled = false)
                Spacer(Modifier.weight(1f))
                if (canUndo) RoundButton(Icons.AutoMirrored.Rounded.Undo, "Undo", actions.undo, filled = false)
                TextAction("Edit more", actions.editMore, color = EdityColors.Cream)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = EditySpace.edge).padding(top = 4.dp, bottom = 20.dp)) {
                Box(Modifier.width(153.dp).height(272.dp)) {
                    preview(Modifier.fillMaxSize())
                    // The whole picture plays and pauses here; nothing on it can be dragged by accident.
                    Box(Modifier.fillMaxSize().press(scale = 1f, onClick = actions.play).semantics { contentDescription = if (playing) "Pause the video" else "Play the video" }, contentAlignment = Alignment.Center) {
                        if (!playing) Box(Modifier.size(52.dp).clip(CircleShape).background(EdityColors.Navy.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = EdityColors.Cream, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f).height(272.dp)) {
                    val title = plan.hook?.text?.takeIf { it.isNotBlank() }
                    Text(
                        title?.lowercase() ?: "no title",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (title == null) EdityColors.Muted else EdityColors.Cream,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.press(scale = 0.98f, onClick = actions.title).semantics { contentDescription = "Change the title" },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("${Check.rawSeconds(plan).roundToInt()} s cut to ${plan.duration.roundToInt()} s", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        note ?: when {
                            script.isEmpty() -> "No words in this one. Watch it through, then save it."
                            flagged.isEmpty() -> "Read it through. Tap any word or photo to change it."
                            flagged.size == 1 -> "I underlined one word worth a look. Tap any word or photo to change it."
                            else -> "I underlined ${flagged.size} words worth a look. Tap any word or photo to change it."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = EdityColors.Cream.copy(alpha = 0.86f),
                    )
                }
            }
        }

        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = EditySpace.edge - 4.dp, end = EditySpace.edge, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(script) { _, sentence ->
                Sentence(sentence, plan, dir, now, picked, photo, playing, ::pick)
            }
        }

        // One bar: what you picked, or play and save.
        Column(Modifier.fillMaxWidth().background(EdityColors.Surface).navigationBarsPadding().padding(horizontal = EditySpace.edge).padding(top = 12.dp, bottom = 12.dp)) {
            when (val p = picked) {
                null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", actions.play)
                        Spacer(Modifier.width(14.dp))
                        val length = plan.duration.coerceAtLeast(0.1)
                        GoldBar((time() / length).toFloat(), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    GoldenButton("Looks good, save it", actions.save)
                }
                is Check.Said -> Picked(p.look ?: "\u201C${p.text}\u201D", { picked = null }) {
                    TextAction("Cut it", {
                        val next = Check.cut(plan, p)
                        if (next !== plan) actions.commit(next)
                    })
                    if (plan.captions != null) TextAction("Fix the word", { actions.fixWord(p.index) })
                    TextAction("Add photos", { actions.addPhoto() })
                }
                is Check.Gone -> Picked(
                    when (p.reason) {
                        "retake" -> "You said this line again, so I kept the better take."
                        "stumble" -> "You said these words twice in a row."
                        "filler" -> "A filler word."
                        else -> "You cut this."
                    },
                    { picked = null },
                ) { TextAction("Put it back", { actions.commit(Check.restore(plan, p)) }) }
                is Check.Pictures -> {
                    val i = photo ?: p.group.first
                    val o = plan.overlays.getOrNull(i)
                    Picked(o?.query?.takeIf { it.isNotBlank() }?.let { "A photo of \u201C$it\u201D" } ?: "A photo", { picked = null; photo = null }) {
                        TextAction("Swap it", { actions.swapPhoto(i) })
                        TextAction("Remove", { actions.commit(com.dawray.edity.edit.PhotoOps.remove(plan, i)) })
                        if (p.group.members.size > 1) TextAction("Remove all ${p.group.members.size}", { actions.commit(com.dawray.edity.edit.PhotoOps.removeGroup(plan, i)) })
                    }
                }
            }
        }
    }
}

/** What's picked, why it's like that, and what you can do about it. */
@Composable
private fun Picked(line: String, onClose: () -> Unit, buttons: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(line, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        RoundButton(Icons.Rounded.Close, "Done with this", onClose, filled = false, tint = EdityColors.Muted)
    }
    Row(Modifier.fillMaxWidth().height(52.dp).offset(x = (-10).dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
}

private val Read = TextStyle(fontFamily = Serif, fontSize = 27.sp, lineHeight = 32.sp, color = EdityColors.Cream)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sentence(
    pieces: List<Check.Piece>,
    plan: EditPlan,
    dir: File,
    now: Check.Said?,
    picked: Check.Piece?,
    photo: Int?,
    playing: Boolean,
    onPick: (Check.Piece, Int?) -> Unit,
) {
    val pick by rememberUpdatedState(onPick)
    FlowRow(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        pieces.forEach { p ->
            when (p) {
                is Check.Said -> Text(
                    p.text,
                    style = Read,
                    color = if (playing && p === now) EdityColors.Golden else EdityColors.Cream,
                    modifier = Modifier
                        .press { pick(p, null) }
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (p === picked) EdityColors.SurfaceTop else EdityColors.Navy)
                        .then(if (p.look == null) Modifier else Modifier.drawBehind {
                            drawRect(EdityColors.Golden, Offset(4.dp.toPx(), size.height - 6.dp.toPx()), Size(size.width - 8.dp.toPx(), 2.dp.toPx()))
                        })
                        .padding(horizontal = 4.dp, vertical = 5.dp),
                )
                // Word by word, so a long take wraps like the rest of the text.
                is Check.Gone -> p.text.split(' ').forEach { w ->
                    Text(
                        w,
                        style = Read,
                        color = EdityColors.Muted.copy(alpha = if (p === picked) 1f else 0.62f),
                        textDecoration = TextDecoration.LineThrough,
                        modifier = Modifier.press { pick(p, null) }.clip(RoundedCornerShape(8.dp)).background(if (p === picked) EdityColors.SurfaceTop else EdityColors.Navy).padding(horizontal = 4.dp, vertical = 5.dp),
                    )
                }
                is Check.Pictures -> Row(Modifier.padding(horizontal = 4.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    p.group.members.forEachIndexed { n, i ->
                        val o = plan.overlays[i]
                        val image = rememberSmallImage(File(dir, o.file))
                        val on = p === picked && photo == i
                        Box(
                            Modifier.press(scale = 0.92f) { pick(p, i) }.size(38.dp).clip(RoundedCornerShape(8.dp)).background(EdityColors.SurfaceHigh)
                                .then(if (on) Modifier.border(2.dp, EdityColors.Golden, RoundedCornerShape(8.dp)) else Modifier)
                                .semantics { contentDescription = "Photo ${n + 1}" + if (o.query.isBlank()) "" else ", ${o.query}" },
                        ) { image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
                    }
                }
            }
        }
    }
}
