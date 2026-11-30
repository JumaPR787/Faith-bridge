package com.faithbridge.v2.audio

import android.media.AudioManager
import android.media.MediaRecorder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Elige la fuente de AudioRecord:
 * - UNPROCESSED: micrófono crudo, sin AGC ni filtros del fabricante (mejor para Modo Distancia,
 *   porque nuestro AGC y RNNoise hacen ese trabajo con más control).
 * - VOICE_RECOGNITION: afinada para reconocimiento de voz; disponible en todos los teléfonos.
 */
@Singleton
class AudioSourceSelector @Inject constructor(
    private val audioManager: AudioManager,
) {
    val unprocessedSupported: Boolean by lazy {
        audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    }

    /** Fuentes a probar, en orden. */
    fun candidates(preferUnprocessed: Boolean): List<Int> =
        if (preferUnprocessed && unprocessedSupported) {
            listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        } else {
            listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
        }

    companion object {
        fun nameOf(source: Int): String = when (source) {
            MediaRecorder.AudioSource.UNPROCESSED -> "UNPROCESSED"
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION"
            MediaRecorder.AudioSource.MIC -> "MIC"
            else -> source.toString()
        }
    }
}
