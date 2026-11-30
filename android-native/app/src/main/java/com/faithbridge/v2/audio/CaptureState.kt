package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.device.AudioInputDevice

/** Quién usa el micrófono: una sesión en vivo o la prueba de micrófono de Ajustes. */
enum class CaptureOwner { SESSION, MIC_TEST }

enum class CaptureError {
    /** Falta el permiso de micrófono. */
    PERMISSION_DENIED,

    /** Ninguna combinación de fuente y frecuencia funcionó (otra app usa el micrófono, por ejemplo). */
    MIC_UNAVAILABLE,

    /** Error inesperado en el hilo de audio. */
    UNEXPECTED,
}

sealed interface CaptureState {
    data object Idle : CaptureState
    data object Starting : CaptureState

    data class Running(
        val owner: CaptureOwner,
        /** Micrófono por el que realmente entra el audio (null si Android no lo informa). */
        val device: AudioInputDevice?,
        /** Se pidió un micrófono concreto y no está conectado: se usa el predeterminado. */
        val preferredDeviceMissing: Boolean,
        val captureRate: Int,
        val audioSource: String,
        val aiNoiseSuppressionActive: Boolean,
        val aiNoiseSuppressionSupported: Boolean,
        val systemNoiseSuppressionActive: Boolean,
        /** "silero", "energy" o null si la detección de voz está apagada. */
        val vad: String?,
        /** Android silenció la grabación (otra app tomó el micrófono o el usuario lo bloqueó). */
        val silenced: Boolean,
    ) : CaptureState

    data class Failed(val error: CaptureError) : CaptureState
}
