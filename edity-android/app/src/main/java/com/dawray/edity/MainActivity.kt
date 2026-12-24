package com.dawray.edity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.dawray.edity.data.Imports
import com.dawray.edity.edit.Projects
import com.dawray.edity.ui.screens.ShareChoice
import com.dawray.edity.ui.screens.ShareDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.StylePresets
import com.dawray.edity.edit.EditJob
import com.dawray.edity.edit.EditState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.dawray.edity.ui.MainScreen
import com.dawray.edity.ui.editor.EditorScreen
import com.dawray.edity.ui.screens.EditingScreen
import com.dawray.edity.ui.screens.OnboardingScreen
import com.dawray.edity.ui.screens.SettingsScreen
import com.dawray.edity.ui.theme.EdityTheme

class MainActivity : ComponentActivity() {
    /** Videos shared into Edity from another app, waiting for "what shall we do?". */
    private var shared by mutableStateOf<List<Uri>?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Imports.fromIntent(intent)?.let { shared = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) shared = Imports.fromIntent(intent)
        // Tidy copies of shared videos that no project uses any more.
        Thread {
            runCatching {
                val used = Projects(applicationContext).recent().flatMap { p -> p.plan.sources.map { it.uri } }.toSet()
                Imports(applicationContext).cleanUp(used)
            }
        }.start()
        val store = SettingsStore(applicationContext)
        setContent {
            EdityTheme {
                val editJob: EditJob = viewModel()
                val nav = rememberNavController()
                val scope = rememberCoroutineScope()
                // An edit you left running (or that finished while you were away) is the first thing to see.
                LaunchedEffect(Unit) { if (store.prefs.onboarded && editJob.state.value !is EditState.Idle) nav.navigate("ai-run") }
                var wait by androidx.compose.runtime.remember { mutableStateOf(false) }
                if (wait) com.dawray.edity.ui.screens.OneAtATime(onSee = { wait = false; nav.navigate("ai-run") { launchSingleTop = true } }, onClose = { wait = false })
                shared?.let { uris ->
                    ShareDialog(
                        uris = uris,
                        onDismiss = { shared = null },
                        onChoice = { choice, kept ->
                            if (choice != ShareChoice.Normal && editJob.state.value is EditState.Running) {
                                wait = true
                                return@ShareDialog
                            }
                            shared = null
                            store.prefs.onboarded = true
                            when (choice) {
                                ShareChoice.Ai -> { editJob.start(kept, StylePresets.first().id); nav.navigate("ai-run") }
                                ShareChoice.Clips -> { editJob.startClips(kept.first()); nav.navigate("ai-run") }
                                ShareChoice.Normal -> scope.launch {
                                    val id = withContext(Dispatchers.IO) { runCatching { Projects(applicationContext).create(kept) }.getOrNull() }
                                    if (id != null) nav.navigate("editor/$id")
                                }
                            }
                        },
                    )
                }
                NavHost(navController = nav, startDestination = if (store.prefs.onboarded) "main" else "onboarding") {
                    composable("onboarding") {
                        OnboardingScreen(onDone = {
                            store.prefs.onboarded = true
                            nav.navigate("main") { popUpTo("onboarding") { inclusive = true } }
                        })
                    }
                    composable("main") {
                        val editing by editJob.state.collectAsState()
                        MainScreen(
                            editing = editing,
                            onEditing = { nav.navigate("ai-run") { launchSingleTop = true } },
                            store = store,
                            onOpenProject = { id -> nav.navigate("editor/$id") },
                            onAiEdit = { clips, kind, answers ->
                                // The style learned from the reference videos wins over the preset when there is one.
                                editJob.start(clips, StylePresets.first().id, kind, answers)
                                nav.navigate("ai-run")
                            },
                            onFindClips = { video, answers ->
                                editJob.startClips(video, answers = answers)
                                nav.navigate("ai-run")
                            },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("ai-run") {
                        EditingScreen(
                            job = editJob,
                            onDone = { id, count ->
                                editJob.reset()
                                nav.navigate("editor/$id?made=$count") { popUpTo("main") }
                            },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable(
                        "editor/{id}?made={made}",
                        arguments = listOf(navArgument("made") { type = NavType.IntType; defaultValue = 0 }),
                    ) { entry ->
                        EditorScreen(
                            projectId = entry.arguments?.getString("id").orEmpty(),
                            onClose = { nav.popBackStack() },
                            clipsMade = entry.arguments?.getInt("made") ?: 0,
                        )
                    }
                    composable("settings") {
                        SettingsScreen(store = store, onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}
