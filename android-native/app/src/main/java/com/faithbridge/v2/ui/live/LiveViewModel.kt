package com.faithbridge.v2.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.audio.AudioCaptureEngine
import com.faithbridge.v2.audio.AudioLevel
import com.faithbridge.v2.audio.CaptureOwner
import com.faithbridge.v2.audio.CaptureState
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.domain.model.SettingsLimits
import com.faithbridge.v2.metrics.LatencySnapshot
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.metrics.LatencyTracker
import com.faithbridge.v2.net.NetworkState
import com.faithbridge.v2.service.LiveSessionStatus
import com.faithbridge.v2.service.SessionFailure
import com.faithbridge.v2.service.SessionRunState
import com.faithbridge.v2.stt.SpeechRecognitionController
import com.faithbridge.v2.stt.SttStatus
import com.faithbridge.v2.stt.TranscriptState
import com.faithbridge.v2.translate.TranslatedUtterance
import com.faithbridge.v2.translate.TranslationController
import com.faithbridge.v2.translate.TranslationState
import com.faithbridge.v2.translate.TranslationStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Todo lo que muestran la pantalla principal y la pantalla completa. */
data class LiveUiState(
    val settings: AppSettings = AppSettings(),
    val run: SessionRunState = SessionRunState.IDLE,
    val failure: SessionFailure? = null,
    val sessionOwnsMic: Boolean = false,
    val capture: CaptureState = CaptureState.Idle,
    val stt: SttStatus = SttStatus(),
    val translation: TranslationStatus = TranslationStatus(),
    val online: Boolean = true,
) {
    val live: Boolean get() = run == SessionRunState.RUNNING || run == SessionRunState.STARTING
    val translating: Boolean get() = settings.languages.target != Languages.NONE
}

@HiltViewModel
class LiveViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val sessionStatus: LiveSessionStatus,
    private val engine: AudioCaptureEngine,
    speech: SpeechRecognitionController,
    translation: TranslationController,
    private val latencyTracker: LatencyTracker,
    network: NetworkState,
) : ViewModel() {

    private data class Session(val run: SessionRunState, val failure: SessionFailure?, val owner: CaptureOwner?, val capture: CaptureState)

    private val session = combine(sessionStatus.state, sessionStatus.lastFailure, engine.owner, engine.state) { run, failure, owner, capture ->
        Session(run, failure, owner, capture)
    }

    val state: StateFlow<LiveUiState> = combine(
        settingsRepository.settings, session, speech.status, translation.status, network.online,
    ) { settings, s, stt, tr, online ->
        LiveUiState(settings, s.run, s.failure, s.owner == CaptureOwner.SESSION, s.capture, stt, tr, online)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), LiveUiState())

    val transcript: StateFlow<TranscriptState> = speech.transcript
    val translations: StateFlow<TranslationState> = translation.state
    val level: StateFlow<AudioLevel> = engine.level
    val latency: StateFlow<LatencySnapshot> = latencyTracker.snapshot

    private val displayed = HashSet<Long>()

    fun setSource(code: String) = update { it.copy(languages = it.languages.withSource(code)) }

    fun setTarget(code: String) = update { it.copy(languages = it.languages.withTarget(code)) }

    /** Intercambia origen y destino (con detección automática no hay nada que intercambiar). */
    fun swapLanguages() = update { s ->
        val l = s.languages
        if (l.source == Languages.AUTO || l.target == Languages.NONE) s
        else s.copy(languages = l.copy(source = l.target, target = l.source))
    }

    fun changeFont(deltaSp: Int) = update { s ->
        val d = s.display
        s.copy(
            display = d.copy(
                transcriptFontSp = (d.transcriptFontSp + deltaSp).coerceIn(SettingsLimits.FONT_SP),
                translationFontSp = (d.translationFontSp + deltaSp).coerceIn(SettingsLimits.FONT_SP),
            ),
        )
    }

    fun toggleTts() = update { it.copy(speech = it.speech.copy(ttsEnabled = !it.speech.ttsEnabled)) }

    /**
     * La traducción de una frase apareció en pantalla (tras dibujarse el cuadro).
     * Es la latencia total: voz captada → texto traducido visible.
     */
    fun onTranslationDisplayed(item: TranslatedUtterance) {
        if (item.captureTimeNanos <= 0 || !displayed.add(item.id)) return
        latencyTracker.record(LatencyStage.UI, (System.nanoTime() - item.captureTimeNanos) / 1_000_000)
        if (displayed.size > 500) displayed.clear()
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
