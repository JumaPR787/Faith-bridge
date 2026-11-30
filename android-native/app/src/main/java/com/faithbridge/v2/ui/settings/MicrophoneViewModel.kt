package com.faithbridge.v2.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.audio.AudioCaptureEngine
import com.faithbridge.v2.audio.AudioLevel
import com.faithbridge.v2.audio.CaptureOwner
import com.faithbridge.v2.audio.CaptureState
import com.faithbridge.v2.audio.device.AudioInputDevice
import com.faithbridge.v2.audio.device.AudioInputDevices
import com.faithbridge.v2.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Selector de micrófono y prueba de nivel en Ajustes. */
@HiltViewModel
class MicrophoneViewModel @Inject constructor(
    private val engine: AudioCaptureEngine,
    private val settingsRepository: SettingsRepository,
    devices: AudioInputDevices,
) : ViewModel() {

    val devices: StateFlow<List<AudioInputDevice>> =
        devices.devices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), devices.current())

    val selectedKey: StateFlow<String?> = settingsRepository.settings
        .map { it.audio.preferredInputDeviceKey }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val level: StateFlow<AudioLevel> = engine.level
    val captureState: StateFlow<CaptureState> = engine.state
    val owner: StateFlow<CaptureOwner?> = engine.owner

    private var testJob: Job? = null

    fun selectDevice(key: String?) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(audio = it.audio.copy(preferredInputDeviceKey = key)) }
        }
    }

    /** Escucha el micrófono con los ajustes actuales, que se aplican en vivo mientras dura la prueba. */
    fun startTest() {
        if (testJob != null) return
        testJob = viewModelScope.launch {
            val audio = settingsRepository.settings.first().audio
            if (!engine.start(CaptureOwner.MIC_TEST, audio)) {
                testJob = null
                return@launch
            }
            settingsRepository.settings
                .map { it.audio }
                .distinctUntilChanged()
                .collect { if (engine.owner.value == CaptureOwner.MIC_TEST) engine.updateSettings(it) }
        }
    }

    fun stopTest() {
        testJob?.cancel()
        testJob = null
        engine.stop(CaptureOwner.MIC_TEST)
    }

    override fun onCleared() {
        stopTest()
        super.onCleared()
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
