package com.faithbridge.v2.audio.dsp

/** Supresor de ruido por IA que trabaja en cuadros fijos (RNNoise: 480 muestras a 48 kHz). */
interface AiNoiseSuppressor : AutoCloseable {
    val sampleRate: Int
    val frameSize: Int

    /**
     * Limpia un cuadro en sitio (valores −1..1). Devuelve la probabilidad de voz que
     * estima el propio modelo (0..1).
     */
    fun process(frame: FloatArray): Float
}

/** Crea el supresor o devuelve null si la librería nativa no está disponible. */
fun interface AiNoiseSuppressorFactory {
    fun create(): AiNoiseSuppressor?
}
