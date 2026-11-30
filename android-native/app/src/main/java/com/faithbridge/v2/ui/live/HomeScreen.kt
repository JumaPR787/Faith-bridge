package com.faithbridge.v2.ui.live

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.audio.device.InputKind
import com.faithbridge.v2.core.permissions.SessionPermissions
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.service.LiveSessionLauncher
import com.faithbridge.v2.service.SessionRunState
import com.faithbridge.v2.ui.components.KeepScreenOn
import com.faithbridge.v2.ui.components.LevelMeter

/**
 * Pantalla principal: idiomas, botón grande, transcripción original y traducción en vivo,
 * estado de conexión y latencia.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onOpenHistory: () -> Unit,
    viewModel: LiveViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val level by viewModel.level.collectAsStateWithLifecycle()
    val latency by viewModel.latency.collectAsStateWithLifecycle()
    val s = state.settings
    val available = s.languages.available

    KeepScreenOn(enabled = state.live && s.display.keepScreenOn)

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // El micrófono es imprescindible; sin notificaciones la sesión funciona igual.
        if (SessionPermissions.canRecord(context)) LiveSessionLauncher.start(context)
    }

    fun startOrStop() {
        if (state.live) {
            LiveSessionLauncher.stop(context)
            return
        }
        val needed = SessionPermissions.forSession().toMutableList()
        val usesBluetooth = s.audio.preferredInputDeviceKey?.startsWith(InputKind.BLUETOOTH.name) == true
        if (usesBluetooth) SessionPermissions.forBluetoothMic()?.let { needed += it }
        val missing = SessionPermissions.missing(context, needed)
        if (missing.isEmpty()) LiveSessionLauncher.start(context) else permissions.launch(missing.toTypedArray())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = viewModel::toggleTts) {
                        Icon(
                            if (s.speech.ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = stringResource(if (s.speech.ttsEnabled) R.string.tts_on else R.string.tts_off),
                        )
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Filled.History, contentDescription = stringResource(R.string.history_title))
                    }
                    IconButton(onClick = onOpenFullscreen) {
                        Icon(Icons.Filled.Fullscreen, contentDescription = stringResource(R.string.fullscreen))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(padding).padding(bottom = 12.dp),
        ) {
            LanguageBar(
                source = s.languages.source,
                target = s.languages.target,
                available = available,
                enabledSwap = s.languages.source != Languages.AUTO && s.languages.target != Languages.NONE,
                onSource = viewModel::setSource,
                onTarget = viewModel::setTarget,
                onSwap = viewModel::swapLanguages,
            )
            StatusRow(state, latency)
            if (state.live) LevelMeter(level, showDetails = false, modifier = Modifier.padding(horizontal = 16.dp))
            ProblemBanner(state)

            val transcriptSp = s.display.transcriptFontSp.sp
            val translationSp = s.display.translationFontSp.sp
            TranscriptPanel(
                transcript = transcript,
                fontSize = transcriptSp,
                modifier = Modifier.weight(if (state.translating) 0.8f else 2f).padding(horizontal = 12.dp),
            )
            if (state.translating) {
                TranslationPanel(
                    items = translations.items,
                    fontSize = translationSp,
                    onDisplayed = viewModel::onTranslationDisplayed,
                    emptyText = stringResource(R.string.panel_translation_empty),
                    modifier = Modifier.weight(1.2f).padding(horizontal = 12.dp),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                IconButton(onClick = { viewModel.changeFont(-2) }) {
                    Icon(Icons.Filled.TextDecrease, contentDescription = stringResource(R.string.font_smaller))
                }
                IconButton(onClick = { viewModel.changeFont(+2) }) {
                    Icon(Icons.Filled.TextIncrease, contentDescription = stringResource(R.string.font_larger))
                }
                Spacer(Modifier.width(8.dp))
                StartStopButton(
                    live = state.live,
                    starting = state.run == SessionRunState.STARTING,
                    onClick = { startOrStop() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Explica, en una línea, por qué algo no funciona y qué hacer. */
@Composable
private fun ProblemBanner(state: LiveUiState) {
    val message: Int? = when {
        state.run == SessionRunState.FAILED -> when (state.failure) {
            com.faithbridge.v2.service.SessionFailure.PERMISSION -> R.string.permission_mic_denied
            com.faithbridge.v2.service.SessionFailure.FOREGROUND_NOT_ALLOWED -> R.string.problem_foreground
            com.faithbridge.v2.service.SessionFailure.MICROPHONE, null -> R.string.capture_mic_unavailable
        }
        !state.live -> null
        state.stt.phase == com.faithbridge.v2.stt.SttPhase.FAILED -> when (state.stt.error) {
            com.faithbridge.v2.stt.SpeechErrorKind.QUOTA -> R.string.stt_error_quota
            com.faithbridge.v2.stt.SpeechErrorKind.SERVICE_UNAVAILABLE -> R.string.stt_error_service
            com.faithbridge.v2.stt.SpeechErrorKind.UNSUPPORTED_LANGUAGE -> R.string.stt_error_language
            com.faithbridge.v2.stt.SpeechErrorKind.AUTH -> R.string.stt_error_auth
            else -> R.string.stt_error_config
        }
        state.capture is com.faithbridge.v2.audio.CaptureState.Running && (state.capture as com.faithbridge.v2.audio.CaptureState.Running).silenced ->
            R.string.capture_silenced
        state.stt.phase == com.faithbridge.v2.stt.SttPhase.RECONNECTING -> R.string.stt_reconnecting
        state.stt.phase == com.faithbridge.v2.stt.SttPhase.OFFLINE -> R.string.stt_offline
        state.translating && state.translation.lastError != null -> when (state.translation.lastError) {
            com.faithbridge.v2.translate.TranslationErrorKind.QUOTA -> R.string.translation_error_quota
            com.faithbridge.v2.translate.TranslationErrorKind.SERVICE_UNAVAILABLE -> R.string.translation_error_service
            com.faithbridge.v2.translate.TranslationErrorKind.CONFIG,
            com.faithbridge.v2.translate.TranslationErrorKind.AUTH -> R.string.translation_error_config
            com.faithbridge.v2.translate.TranslationErrorKind.UNSUPPORTED -> R.string.translation_error_offline
            else -> R.string.translation_error_network
        }
        else -> null
    }
    if (message != null) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

