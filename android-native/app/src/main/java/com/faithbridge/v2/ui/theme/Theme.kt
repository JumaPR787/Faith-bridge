package com.faithbridge.v2.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.faithbridge.v2.domain.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = NavyLight,
    onPrimaryContainer = Navy,
    secondary = GoldDark,
    onSecondary = Color.White,
    secondaryContainer = Gold,
    onSecondaryContainer = Color(0xFF261A00),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    error = ErrorLight,
)

private val DarkColors = darkColorScheme(
    primary = NavyLight,
    onPrimary = Navy,
    primaryContainer = Navy,
    onPrimaryContainer = NavyLight,
    secondary = Gold,
    onSecondary = Color(0xFF261A00),
    secondaryContainer = GoldDark,
    onSecondaryContainer = Gold,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    error = ErrorDark,
)

/** Colores propios de Faith Bridge que Material 3 no define. */
@Immutable
data class LiveColors(val interimText: Color)

val LocalLiveColors = staticCompositionLocalOf { LiveColors(interimText = InterimLight) }

@Composable
fun FaithBridgeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(
        LocalLiveColors provides LiveColors(interimText = if (dark) InterimDark else InterimLight),
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = FaithBridgeTypography,
            content = content,
        )
    }
}
