package com.faithbridge.v2.audio.vad

/** Detector de voz que analiza ventanas fijas de audio a 16 kHz. */
interface VoiceActivityDetector : AutoCloseable {
    /** Nombre corto para diagnóstico ("silero", "energy"). */
    val name: String
    val windowSamples: Int

    /** Probabilidad de voz (0..1) de una ventana de exactamente [windowSamples] muestras (−1..1). */
    fun speechProbability(window: FloatArray): Float

    /** Olvida el estado interno (al cambiar de micrófono o reiniciar la captura). */
    fun reset()
}

fun interface VoiceActivityDetectorFactory {
    fun create(): VoiceActivityDetector
}

/**
 * Agrupa bloques de cualquier tamaño en ventanas del detector y recuerda la probabilidad
 * más alta vista desde la última consulta.
 */
class VadWindower(private val detector: VoiceActivityDetector) {
    private val window = FloatArray(detector.windowSamples)
    private var filled = 0
    private var maxSinceRead = 0f

    /** Última probabilidad calculada (0 si aún no hay ninguna). */
    var lastProbability: Float = 0f
        private set

    fun feed(samples: FloatArray, length: Int) {
        var offset = 0
        while (offset < length) {
            val n = minOf(window.size - filled, length - offset)
            System.arraycopy(samples, offset, window, filled, n)
            filled += n
            offset += n
            if (filled == window.size) {
                lastProbability = detector.speechProbability(window)
                if (lastProbability > maxSinceRead) maxSinceRead = lastProbability
                filled = 0
            }
        }
    }

    /** Máximo desde la última llamada; si no se completó ninguna ventana, la última conocida. */
    fun takeMax(): Float {
        val value = maxOf(maxSinceRead, lastProbability)
        maxSinceRead = 0f
        return value
    }

    fun reset() {
        filled = 0
        maxSinceRead = 0f
        lastProbability = 0f
        detector.reset()
    }
}
