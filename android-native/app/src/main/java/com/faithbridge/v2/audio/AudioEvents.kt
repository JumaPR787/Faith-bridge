package com.faithbridge.v2.audio

/**
 * Bloque de audio listo para el motor de voz.
 * [captureTimeNanos] = System.nanoTime() del último sample del bloque, para medir la latencia
 * de cada etapa (captura → STT → traducción → pantalla).
 */
class AudioFrame(
    val pcm: ShortArray,
    val sampleRate: Int,
    val sequence: Long,
    val captureTimeNanos: Long,
    val speechProbability: Float,
) {
    val durationMs: Int get() = pcm.size * 1000 / sampleRate

    /** PCM 16 bits little-endian, el formato que piden Deepgram, OpenAI y Google. */
    fun toLittleEndianBytes(): ByteArray {
        val out = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val v = pcm[i].toInt()
            out[2 * i] = (v and 0xFF).toByte()
            out[2 * i + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }
}

/**
 * Lo que produce la captura. Con la detección de voz activa solo se emiten bloques con voz
 * (más un poco de audio previo), y los motores reciben SpeechEnded para cerrar la frase al
 * instante en lugar de esperar a que el proveedor detecte el silencio.
 */
sealed interface AudioEvent {
    data class SpeechStarted(val timeNanos: Long) : AudioEvent
    class Frame(val frame: AudioFrame) : AudioEvent
    data class SpeechEnded(val timeNanos: Long) : AudioEvent
}

/** Fuente de eventos de audio (la captura real o una falsa en pruebas). */
interface AudioEventSource {
    val events: kotlinx.coroutines.flow.SharedFlow<AudioEvent>
}

/** Nivel para el medidor. dBFS: 0 = máximo digital, −60 ≈ silencio. */
data class AudioLevel(
    val rmsDb: Float,
    val peakDb: Float,
    /** La señal llegó saturada desde el micrófono (antes de la ganancia). */
    val inputClipping: Boolean,
    val speech: Boolean,
    /** Ganancia total aplicada ahora (manual + AGC), en dB. */
    val appliedGainDb: Float,
) {
    companion object {
        const val FLOOR_DB = -90f
        val SILENT = AudioLevel(FLOOR_DB, FLOOR_DB, inputClipping = false, speech = false, appliedGainDb = 0f)
    }
}
