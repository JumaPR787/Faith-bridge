package com.faithbridge.v2.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class SessionRunState { IDLE, STARTING, RUNNING, FAILED }

enum class SessionFailure {
    /** Falta el permiso de micrófono. */
    PERMISSION,

    /** Android no permitió iniciar el servicio (por ejemplo, la app no estaba visible). */
    FOREGROUND_NOT_ALLOWED,

    /** No se pudo abrir el micrófono. */
    MICROPHONE,
}

/** Estado de la sesión en vivo, compartido entre el servicio y la interfaz. */
@Singleton
class LiveSessionStatus @Inject constructor() {
    private val _state = MutableStateFlow(SessionRunState.IDLE)
    val state: StateFlow<SessionRunState> = _state.asStateFlow()

    private val _lastFailure = MutableStateFlow<SessionFailure?>(null)
    val lastFailure: StateFlow<SessionFailure?> = _lastFailure.asStateFlow()

    /** Momento (System.currentTimeMillis) en que empezó la sesión actual. */
    private val _startedAtMillis = MutableStateFlow<Long?>(null)
    val startedAtMillis: StateFlow<Long?> = _startedAtMillis.asStateFlow()

    internal fun starting() {
        _lastFailure.value = null
        _state.value = SessionRunState.STARTING
    }

    internal fun running() {
        if (_startedAtMillis.value == null) _startedAtMillis.value = System.currentTimeMillis()
        _state.value = SessionRunState.RUNNING
    }

    internal fun failed(reason: SessionFailure) {
        _lastFailure.value = reason
        _startedAtMillis.value = null
        _state.value = SessionRunState.FAILED
    }

    internal fun idle() {
        _startedAtMillis.value = null
        _state.value = SessionRunState.IDLE
    }
}
