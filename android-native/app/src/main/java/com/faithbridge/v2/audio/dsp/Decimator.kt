package com.faithbridge.v2.audio.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reduce la frecuencia de muestreo por un factor entero con un filtro FIR pasa-bajos
 * (sinc con ventana de Blackman). Por defecto 48 kHz → 16 kHz con corte en 7 kHz, que
 * conserva toda la banda útil de la voz y atenúa el aliasing más de 60 dB.
 * Retardo del filtro: (taps − 1) / 2 muestras de entrada ≈ 0,65 ms.
 */
class Decimator(
    private val factor: Int = 3,
    taps: Int = 63,
    cutoffHz: Double = 7_000.0,
    inputRate: Int = 48_000,
) {
    init {
        require(factor >= 1) { "factor must be >= 1" }
        require(taps % 2 == 1) { "taps must be odd" }
    }

    private val coefficients: FloatArray = designLowPass(taps, cutoffHz / inputRate)
    private val history = FloatArray(taps - 1)
    private var work = FloatArray(0)
    private var phase = 0

    /** Devuelve cuántas muestras escribió en [output]. [output] necesita length / factor + 1. */
    fun process(input: FloatArray, length: Int, output: FloatArray): Int {
        val taps = coefficients.size
        val needed = taps - 1 + length
        if (work.size < needed) work = FloatArray(needed)
        System.arraycopy(history, 0, work, 0, taps - 1)
        System.arraycopy(input, 0, work, taps - 1, length)

        var written = 0
        var i = phase
        while (i < length) {
            val newest = taps - 1 + i
            var acc = 0f
            for (k in 0 until taps) acc += coefficients[k] * work[newest - k]
            output[written++] = acc
            i += factor
        }
        phase = i - length
        System.arraycopy(work, length, history, 0, taps - 1)
        return written
    }

    fun reset() {
        history.fill(0f)
        phase = 0
    }

    private companion object {
        fun designLowPass(taps: Int, normalizedCutoff: Double): FloatArray {
            val m = (taps - 1) / 2.0
            val h = DoubleArray(taps) { n ->
                val x = n - m
                val sinc = if (x == 0.0) 2 * normalizedCutoff else sin(2 * PI * normalizedCutoff * x) / (PI * x)
                val window = 0.42 - 0.5 * cos(2 * PI * n / (taps - 1)) + 0.08 * cos(4 * PI * n / (taps - 1))
                sinc * window
            }
            val sum = h.sum()
            return FloatArray(taps) { (h[it] / sum).toFloat() }
        }
    }
}
