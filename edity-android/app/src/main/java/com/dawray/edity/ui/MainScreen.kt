package com.dawray.edity.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.ui.screens.AiEditingScreen
import com.dawray.edity.ui.screens.NormalEditingScreen
import com.dawray.edity.ui.screens.ProjectsScreen
import com.dawray.edity.ui.theme.EdityColors

enum class Tab(val label: String, val icon: ImageVector) {
    Projects("Projects", Icons.Rounded.GridView),
    Ai("AI editing", Icons.Rounded.AutoAwesome),
    Normal("Normal editing", Icons.Rounded.ContentCut),
}

/** The three tabs, with a floating pill bar at the bottom. */
@Composable
fun MainScreen(
    store: SettingsStore,
    onOpenProject: (String) -> Unit,
    onAiEdit: (List<String>, com.dawray.edity.plan.Kind?, com.dawray.edity.style.EditAnswers) -> Unit,
    onFindClips: (String, com.dawray.edity.style.EditAnswers) -> Unit,
    onSettings: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Projects) }
    val barSpace = 88.dp
    Box(Modifier.fillMaxSize().background(EdityColors.Navy)) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            when (tab) {
                Tab.Projects -> ProjectsScreen(store, onOpen = onOpenProject, onSettings = onSettings, bottomPadding = barSpace)
                Tab.Ai -> AiEditingScreen(onEditClips = onAiEdit, onFindClips = onFindClips, bottomPadding = barSpace)
                Tab.Normal -> NormalEditingScreen(onOpen = onOpenProject, bottomPadding = barSpace)
            }
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(CircleShape)
                .background(EdityColors.Surface)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Tab.entries.forEach { t ->
                val selected = t == tab
                val bg by animateColorAsState(
                    if (selected) EdityColors.SurfaceHigh else EdityColors.Surface,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tab",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(bg)
                        .clickable { tab = t },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, contentDescription = null, tint = if (selected) EdityColors.Golden else EdityColors.Muted, modifier = Modifier.size(22.dp))
                    Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (selected) EdityColors.Cream else EdityColors.Muted, maxLines = 1)
                }
            }
        }
    }
}
