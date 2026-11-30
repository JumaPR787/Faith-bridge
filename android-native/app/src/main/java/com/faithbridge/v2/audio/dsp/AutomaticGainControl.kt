package com.faithbridge.v2.audio.dsp

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Control automático de ganancia para voz lejana.
 * - Lleva el nivel RMS hacia [targetDb] (−18 dBFS por defecto).
 * - Baja rápido (ataque) cuando la voz sube y sube despacio (liberación) cuando baja,
 *   para no "bombear" el ruido de la sala.
 * - Mantiene la ganancia cuando no hay voz o la señal está por debajo de [noiseGateDb]:
 *   así no amplifica el silencio hasta volverlo ruido.
 * La ganancia cambia en rampa dentro de cada bloque para evitar chasquidos.
 */
class AutomaticGainControl(
    private val sampleRate: Int,
    private val targetDb: Float = -18f,
    private val maxGainDb: Float = 30f,
    private val minGainDb: Float = -20f,
    private val attackMs: Float = 25f,
    private val releaseMs: Float = 900f,
    private val noiseGateDb: Float = -60f,
) {
    var currentGainDb: Float = 0f
        private set

    /** Procesa [length] muestras en sitio. [speechLikely] = la detección de voz cree que hay habla. */
    fun process(buffer: FloatArray, length: Int, speechLikely: Boolean) {
        if (length == 0) return
        var sum = 0.0
        for (i in 0 until length) sum += buffer[i] * buffer[i]
        val rms = sqrt(sum / length).toFloat()
        val inputDb = if (rms <= 1e-7f) -140f else 20f * log10(rms)

        val start = currentGainDb
        val target = if (speechLikely && inputDb > noiseGateDb) {
            (targetDb - inputDb).coerceIn(minGainDb, maxGainDb)
        } else {
            start
        }
        val blockMs = length * 1000f / sampleRate
        val timeMs = if (target < start) attackMs else releaseMs
        val alpha = 1f - exp(-blockMs / timeMs)
        val end = start + alpha * (target - start)

        val g0 = dbToLinear(start)
        val g1 = dbToLinear(end)
        val step = (g1 - g0) / length
        var g = g0
        for (i in 0 until length) {
            g += step
            buffer[i] *= g
        }
        currentGainDb = end
    }

    fun reset() {
        currentGainDb = 0f
    }

    companion object {
        fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
    }
}
