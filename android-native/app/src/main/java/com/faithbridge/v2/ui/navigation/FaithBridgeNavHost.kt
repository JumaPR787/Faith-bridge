package com.faithbridge.v2.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.faithbridge.v2.ui.glossary.GlossaryScreen
import com.faithbridge.v2.ui.live.FullscreenScreen
import com.faithbridge.v2.ui.live.HomeScreen
import com.faithbridge.v2.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val FULLSCREEN = "fullscreen"
    const val SETTINGS = "settings"
    const val GLOSSARY = "glossary"
}

/** Grafo de navegación. El historial de sesiones se añade en el módulo 6. */
@Composable
fun FaithBridgeNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenFullscreen = { navController.navigate(Routes.FULLSCREEN) },
            )
        }
        composable(Routes.FULLSCREEN) {
            FullscreenScreen(onExit = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenGlossary = { navController.navigate(Routes.GLOSSARY) },
            )
        }
        composable(Routes.GLOSSARY) {
            GlossaryScreen(onBack = { navController.popBackStack() })
        }
    }
}
