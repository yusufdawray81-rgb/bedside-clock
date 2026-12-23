package com.dawray.edity.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.ui.components.backdrop
import com.dawray.edity.ui.components.glass
import com.dawray.edity.ui.components.rememberBackdrop
import com.dawray.edity.ui.components.press
import com.dawray.edity.ui.components.rememberTick
import com.dawray.edity.ui.screens.AiEditingScreen
import com.dawray.edity.ui.screens.NormalEditingScreen
import com.dawray.edity.ui.screens.ProjectsScreen
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.Motion

enum class Tab(val label: String, val icon: ImageVector) {
    Projects("Projects", Icons.Rounded.GridView),
    Ai("AI editing", Icons.Rounded.AutoAwesome),
    Normal("Normal editing", Icons.Rounded.ContentCut),
}

/** The three tabs, under a floating glass bar. */
@Composable
fun MainScreen(
    store: SettingsStore,
    onOpenProject: (String) -> Unit,
    onAiEdit: (List<String>, com.dawray.edity.plan.Kind?, com.dawray.edity.style.EditAnswers) -> Unit,
    onFindClips: (String, com.dawray.edity.style.EditAnswers) -> Unit,
    onSettings: () -> Unit,
    startTab: Tab = Tab.Projects,
    /** An AI edit that's still going, shown above the tabs. */
    editing: com.dawray.edity.edit.EditState = com.dawray.edity.edit.EditState.Idle,
    onEditing: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    val backdrop = rememberBackdrop()
    val barSpace = 84.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize().background(EdityColors.Navy)) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.985f)) togetherWith fadeOut(tween(90)) },
            label = "tab",
            modifier = Modifier.fillMaxSize().backdrop(backdrop).background(EdityColors.Navy),
        ) { shown ->
            when (shown) {
                Tab.Projects -> ProjectsScreen(store, onOpen = onOpenProject, onSettings = onSettings, bottomPadding = barSpace)
                Tab.Ai -> AiEditingScreen(store, onEditClips = onAiEdit, onFindClips = onFindClips, bottomPadding = barSpace, busy = editing is com.dawray.edity.edit.EditState.Running, onSeeEdit = onEditing)
                Tab.Normal -> NormalEditingScreen(onOpen = onOpenProject, bottomPadding = barSpace)
            }
        }
        // Content melts away under the bar instead of meeting a line.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(barSpace + 24.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, EdityColors.Navy.copy(alpha = 0.9f)))),
        )
        val line = when (editing) {
            is com.dawray.edity.edit.EditState.Running -> "Editing your video, ${(editing.progress * 100).toInt()}%"
            is com.dawray.edity.edit.EditState.Done -> "Your edit is ready"
            is com.dawray.edity.edit.EditState.Failed -> "That edit didn't work"
            else -> null
        }
        if (line != null) {
            Row(
                Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 20.dp, bottom = 90.dp).press(onClick = onEditing)
                    .height(46.dp).glass(backdrop, CircleShape).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = EdityColors.Golden, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(line, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
            }
        }
        TabBar(tab, onPick = { tab = it }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp).glass(backdrop, CircleShape))
    }
}

@Composable
private fun TabBar(tab: Tab, onPick: (Tab) -> Unit, modifier: Modifier) {
    val tick = rememberTick()
    BoxWithConstraints(modifier.fillMaxWidth().height(64.dp).padding(5.dp)) {
        val each = maxWidth / Tab.entries.size
        val x by animateDpAsState(each * tab.ordinal, Motion.smooth(), label = "bar")
        Box(Modifier.offset(x = x).width(each).fillMaxHeight().clip(CircleShape).background(Color.White.copy(alpha = 0.10f)))
        Row(Modifier.fillMaxSize()) {
            Tab.entries.forEach { t ->
                val on = t == tab
                val ink by animateColorAsState(if (on) EdityColors.Golden else EdityColors.Cream.copy(alpha = 0.72f), tween(160), label = "ink")
                Column(
                    Modifier.weight(1f).fillMaxHeight().selectable(selected = on, interactionSource = null, indication = null, role = Role.Tab) { if (!on) { tick(); onPick(t) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, contentDescription = null, tint = ink, modifier = Modifier.size(23.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
                }
            }
        }
    }
}
