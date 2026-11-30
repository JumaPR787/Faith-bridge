package com.faithbridge.v2.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.faithbridge.v2.ui.history.HistoryDetailScreen
import com.faithbridge.v2.ui.history.HistoryDetailViewModel
import com.faithbridge.v2.ui.history.HistoryScreen
import com.faithbridge.v2.ui.glossary.GlossaryScreen
import com.faithbridge.v2.ui.live.FullscreenScreen
import com.faithbridge.v2.ui.live.HomeScreen
import com.faithbridge.v2.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val FULLSCREEN = "fullscreen"
    const val SETTINGS = "settings"
    const val GLOSSARY = "glossary"
    const val HISTORY = "history"
    const val HISTORY_DETAIL = "history/{${HistoryDetailViewModel.ARG_ID}}"

    fun historyDetail(id: Long) = "history/$id"
}

/** Grafo de navegación de la app. */
@Composable
fun FaithBridgeNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenFullscreen = { navController.navigate(Routes.FULLSCREEN) },
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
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
        composable(Routes.HISTORY) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onOpen = { navController.navigate(Routes.historyDetail(it)) },
            )
        }
        composable(
            Routes.HISTORY_DETAIL,
            arguments = listOf(navArgument(HistoryDetailViewModel.ARG_ID) { type = NavType.LongType }),
        ) {
            HistoryDetailScreen(onBack = { navController.popBackStack() })
        }
    }
}
