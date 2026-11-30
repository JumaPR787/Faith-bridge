package com.faithbridge.v2.ui.live

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.ui.components.KeepScreenOn
import kotlinx.coroutines.delay

/**
 * Pantalla completa para proyectar: solo la traducción (o la transcripción si no hay
 * traducción), letra grande, blanco sobre negro, sin barras del sistema y pantalla siempre
 * encendida. Un toque muestra los controles unos segundos.
 */
@Composable
fun FullscreenScreen(onExit: () -> Unit, viewModel: LiveViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(true) }

    KeepScreenOn(enabled = true)
    ImmersiveMode()
    LaunchedEffect(controls) {
        if (controls) {
            delay(CONTROLS_MS)
            controls = false
        }
    }

    val fontSp = (state.settings.display.translationFontSp * 1.4f).coerceAtLeast(32f).sp
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { controls = !controls },
    ) {
        if (state.translating) {
            TranslationPanel(
                items = translations.items,
                fontSize = fontSp,
                onDisplayed = viewModel::onTranslationDisplayed,
                background = Color.Black,
                textColor = Color.White,
                modifier = Modifier.fillMaxSize().padding(24.dp),
            )
        } else {
            TranscriptPanel(transcript, fontSp, Modifier.fillMaxSize().padding(24.dp))
        }
        AnimatedVisibility(visible = controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
            Row {
                FilledTonalIconButton(onClick = { viewModel.changeFont(-2) }) {
                    Icon(Icons.Filled.TextDecrease, contentDescription = stringResource(R.string.font_smaller))
                }
                FilledTonalIconButton(onClick = { viewModel.changeFont(+2) }) {
                    Icon(Icons.Filled.TextIncrease, contentDescription = stringResource(R.string.font_larger))
                }
                FilledTonalIconButton(onClick = onExit) {
                    Icon(Icons.Filled.FullscreenExit, contentDescription = stringResource(R.string.fullscreen_exit))
                }
            }
        }
    }
}

/** Oculta las barras del sistema mientras la pantalla está visible (deslizar las muestra un momento). */
@Composable
private fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private const val CONTROLS_MS = 3_000L
