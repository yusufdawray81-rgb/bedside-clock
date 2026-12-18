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
import com.dawray.edity.ui.screens.HomeScreen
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
                val nav = rememberNavController()
                val greeting = remember { com.dawray.edity.data.EdiLines.greetings.random() }
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            greeting = greeting,
                            onNewVideo = { nav.navigate("pick") },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("pick") {
                        PickClipsScreen(store = store, onBack = { nav.popBackStack() })
                    }
                    composable("settings") {
                        SettingsScreen(store = store, onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}
