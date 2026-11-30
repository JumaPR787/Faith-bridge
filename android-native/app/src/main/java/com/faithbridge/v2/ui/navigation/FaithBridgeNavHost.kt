package com.faithbridge.v2.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.faithbridge.v2.ui.glossary.GlossaryScreen
import com.faithbridge.v2.ui.settings.SettingsScreen

object Routes {
    const val SETTINGS = "settings"
    const val GLOSSARY = "glossary"
}

/**
 * Grafo de navegación. En el módulo 5 se añaden la pantalla principal (destino inicial),
 * la pantalla completa, el historial y el glosario.
 */
@Composable
fun FaithBridgeNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.SETTINGS) {
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = if (navController.previousBackStackEntry != null) {
                    { navController.popBackStack() }
                } else {
                    null
                },
                onOpenGlossary = { navController.navigate(Routes.GLOSSARY) },
            )
        }
        composable(Routes.GLOSSARY) {
            GlossaryScreen(onBack = { navController.popBackStack() })
        }
    }
}
