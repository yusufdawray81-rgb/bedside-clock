package com.dawray.edity.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.dawray.edity.ui.components.Edi
import com.dawray.edity.ui.components.EdiSays
import com.dawray.edity.ui.theme.EdityColors

@Composable
fun HomeScreen(greeting: String, onNewVideo: () -> Unit, onSettings: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(EdityColors.Navy)
            .safeDrawingPadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 140.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Edity", style = MaterialTheme.typography.headlineMedium, color = EdityColors.Golden)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = EdityColors.Muted)
                }
            }

            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Edi(size = 170.dp)
                Spacer(Modifier.height(8.dp))
                EdiSays(greeting)
            }

            Spacer(Modifier.height(24.dp))
            StreakCard(madeThisWeek = 0)

            Spacer(Modifier.height(24.dp))
            Text("Recent projects", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            EmptyProjects()
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FloatingActionButton(
                onClick = onNewVideo,
                shape = CircleShape,
                containerColor = EdityColors.Golden,
                contentColor = EdityColors.Navy,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                modifier = Modifier.size(88.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New video", modifier = Modifier.size(48.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("New video", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
        }
    }
}

@Composable
private fun StreakCard(madeThisWeek: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(EdityColors.Surface, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("This week", style = MaterialTheme.typography.labelMedium, color = EdityColors.Muted)
            Text(
                if (madeThisWeek == 1) "1 video made" else "$madeThisWeek videos made",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(7) { day ->
                Box(
                    Modifier
                        .size(14.dp)
                        .background(
                            if (day < madeThisWeek) EdityColors.Golden else EdityColors.SurfaceHigh,
                            CircleShape,
                        ),
                )
            }
        }
    }
}

@Composable
private fun EmptyProjects() {
    Column(
        Modifier
            .fillMaxWidth()
            .background(EdityColors.Surface, RoundedCornerShape(20.dp))
            .padding(vertical = 32.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.VideoLibrary, contentDescription = null,
            tint = EdityColors.Muted, modifier = Modifier.size(40.dp).alpha(0.8f),
        )
        Spacer(Modifier.height(10.dp))
        Text("No videos yet", style = MaterialTheme.typography.titleMedium)
        Text(
            "Your edits will show up here.",
            style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted,
        )
    }
}
