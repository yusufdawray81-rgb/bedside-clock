package com.dawray.edity

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dawray.edity.data.SettingsStore
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dawray.edity.edit.EditJob
import com.dawray.edity.ui.screens.EditingScreen
import com.dawray.edity.ui.screens.HomeScreen
import com.dawray.edity.ui.screens.PreviewScreen
import com.dawray.edity.ui.screens.PickClipsScreen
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
                val greeting = remember { com.dawray.edity.data.EdiLines.greetings.random() }
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            greeting = greeting,
                            onOpenProject = { id -> nav.navigate("preview/$id") },
                            onNewVideo = { nav.navigate("pick") },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("pick") {
                        PickClipsScreen(
                            store = store,
                            onBack = { nav.popBackStack() },
                            onEdit = { clips, styleId ->
                                editJob.start(clips, styleId)
                                nav.navigate("editing")
                            },
                        )
                    }
                    composable("editing") {
                        EditingScreen(
                            job = editJob,
                            onDone = { id ->
                                editJob.reset()
                                nav.navigate("preview/$id") { popUpTo("home") }
                            },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable("preview/{id}") { entry ->
                        PreviewScreen(
                            projectId = entry.arguments?.getString("id").orEmpty(),
                            store = store,
                            onBack = { nav.popBackStack() },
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
