package com.faithbridge.v2.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.audio.AudioCaptureEngine
import com.faithbridge.v2.audio.CaptureOwner
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.metrics.LatencySnapshot
import com.faithbridge.v2.metrics.LatencyTracker
import com.faithbridge.v2.stt.SpeechRecognitionController
import com.faithbridge.v2.stt.SttStatus
import com.faithbridge.v2.stt.TranscriptState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Prueba de transcripción en Ajustes: abre el micrófono y el motor elegido sin iniciar una
 * sesión completa, para comprobar claves, servidor, idioma y latencia.
 */
@HiltViewModel
class TranscriptionTestViewModel @Inject constructor(
    private val engine: AudioCaptureEngine,
    private val speech: SpeechRecognitionController,
    private val settingsRepository: SettingsRepository,
    latency: LatencyTracker,
) : ViewModel() {
    val transcript: StateFlow<TranscriptState> = speech.transcript
    val status: StateFlow<SttStatus> = speech.status
    val latency: StateFlow<LatencySnapshot> = latency.snapshot
    val owner = engine.owner

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun start() {
        if (_running.value || engine.owner.value == CaptureOwner.SESSION) return
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            if (!engine.start(CaptureOwner.MIC_TEST, settings.audio)) return@launch
            speech.start(settings)
            _running.value = true
        }
    }

    fun stop() {
        if (!_running.value) return
        _running.value = false
        speech.stop()
        engine.stop(CaptureOwner.MIC_TEST)
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
