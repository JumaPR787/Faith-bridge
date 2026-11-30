package com.faithbridge.v2.audio.vad

import com.faithbridge.v2.audio.AudioEvent
import com.faithbridge.v2.audio.AudioFrame

/**
 * Decide qué bloques se envían al motor de voz.
 * - Empieza a hablar cuando la probabilidad llega a [threshold].
 * - Al empezar, reenvía los últimos [preRollFrames] bloques para no cortar la primera sílaba.
 * - Termina cuando la probabilidad queda bajo [threshold] − 0,15 durante [hangoverMs].
 * Con [enabled] = false todo es voz (se envía todo el audio).
 */
class VoiceGate(
    private val frameMs: Int,
    preRollMs: Int,
    private val hangoverMs: Int,
) {
    private val preRollFrames = (preRollMs + frameMs - 1) / frameMs
    private val preRoll = ArrayDeque<AudioFrame>(preRollFrames + 1)
    private var silenceMs = 0

    var speaking: Boolean = false
        private set

    fun process(
        frame: AudioFrame,
        probability: Float,
        enabled: Boolean,
        threshold: Float,
        emit: (AudioEvent) -> Unit,
    ) {
        if (!enabled) {
            if (!speaking) {
                speaking = true
                preRoll.clear()
                emit(AudioEvent.SpeechStarted(frame.captureTimeNanos))
            }
            silenceMs = 0
            emit(AudioEvent.Frame(frame))
            return
        }

        val releaseThreshold = (threshold - RELEASE_MARGIN).coerceAtLeast(MIN_RELEASE)
        if (speaking) {
            emit(AudioEvent.Frame(frame))
            if (probability < releaseThreshold) {
                silenceMs += frameMs
                if (silenceMs >= hangoverMs) {
                    speaking = false
                    silenceMs = 0
                    emit(AudioEvent.SpeechEnded(frame.captureTimeNanos))
                }
            } else {
                silenceMs = 0
            }
        } else if (probability >= threshold) {
            speaking = true
            silenceMs = 0
            val startTime = preRoll.firstOrNull()?.captureTimeNanos ?: frame.captureTimeNanos
            emit(AudioEvent.SpeechStarted(startTime))
            while (preRoll.isNotEmpty()) emit(AudioEvent.Frame(preRoll.removeFirst()))
            emit(AudioEvent.Frame(frame))
        } else {
            preRoll.addLast(frame)
            while (preRoll.size > preRollFrames) preRoll.removeFirst()
        }
    }

    /** Cierra la frase abierta, por ejemplo al detener la captura. */
    fun flush(timeNanos: Long, emit: (AudioEvent) -> Unit) {
        if (speaking) emit(AudioEvent.SpeechEnded(timeNanos))
        reset()
    }

    fun reset() {
        speaking = false
        silenceMs = 0
        preRoll.clear()
    }

    private companion object {
        const val RELEASE_MARGIN = 0.15f
        const val MIN_RELEASE = 0.05f
    }
}
