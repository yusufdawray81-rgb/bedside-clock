package com.dawray.edity.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.dawray.edity.edit.Project
import com.dawray.edity.edit.Projects
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
fun HomeScreen(greeting: String, onNewVideo: () -> Unit, onSettings: () -> Unit, onOpenProject: (String) -> Unit) {
    val context = LocalContext.current
    val projects = remember { Projects(context) }
    val recent = remember { projects.recent() }
    val madeThisWeek = remember { projects.madeThisWeek() }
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
            StreakCard(madeThisWeek = madeThisWeek)

            Spacer(Modifier.height(24.dp))
            Text("Recent projects", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            if (recent.isEmpty()) {
                EmptyProjects()
            } else {
                recent.forEach { project ->
                    ProjectRow(project, onClick = { onOpenProject(project.id) })
                    Spacer(Modifier.height(10.dp))
                }
            }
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
private fun ProjectRow(project: Project, onClick: () -> Unit) {
    val context = LocalContext.current
    val firstUri = project.plan.sources.firstOrNull()?.uri
    val thumb by produceState<Bitmap?>(initialValue = null, firstUri) {
        value = firstUri?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(context, Uri.parse(uri))
                        r.getFrameAtTime(0)?.let { Bitmap.createScaledBitmap(it, 120, (it.height * 120 / it.width.coerceAtLeast(1)).coerceAtLeast(1), true) }
                    } finally {
                        r.release()
                    }
                }.getOrNull()
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(EdityColors.Surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 54.dp, height = 96.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(EdityColors.SurfaceHigh),
        ) {
            thumb?.let {
                Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(project.createdAt))
            Text(date, style = MaterialTheme.typography.titleMedium)
            val clips = project.plan.sources.size
            Text(
                "${"%.0f".format(project.plan.duration)} s · $clips clip${if (clips == 1) "" else "s"}" +
                    if (project.exportedAt != null) " · exported" else "",
                style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted,
            )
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
