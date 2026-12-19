package com.dawray.edity

import android.os.Bundle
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
import com.dawray.edity.ui.MainScreen
import com.dawray.edity.ui.editor.EditorScreen
import com.dawray.edity.ui.screens.EditingScreen
import com.dawray.edity.ui.screens.OnboardingScreen
import com.dawray.edity.ui.screens.SettingsScreen
import com.dawray.edity.ui.theme.EdityTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore(applicationContext)
        setContent {
            EdityTheme {
                val editJob: EditJob = viewModel()
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = if (store.prefs.onboarded) "main" else "onboarding") {
                    composable("onboarding") {
                        OnboardingScreen(onDone = {
                            store.prefs.onboarded = true
                            nav.navigate("main") { popUpTo("onboarding") { inclusive = true } }
                        })
                    }
                    composable("main") {
                        MainScreen(
                            store = store,
                            onOpenProject = { id -> nav.navigate("editor/$id") },
                            onAiEdit = { clips ->
                                // Phase 3 replaces the preset with the style learned from the reference videos.
                                editJob.start(clips, StylePresets.first().id)
                                nav.navigate("ai-run")
                            },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("ai-run") {
                        EditingScreen(
                            job = editJob,
                            onDone = { id ->
                                editJob.reset()
                                nav.navigate("editor/$id") { popUpTo("main") }
                            },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable("editor/{id}") { entry ->
                        EditorScreen(
                            projectId = entry.arguments?.getString("id").orEmpty(),
                            onClose = { nav.popBackStack() },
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
