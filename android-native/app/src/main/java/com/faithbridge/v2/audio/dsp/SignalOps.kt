package com.faithbridge.v2.audio.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.math.tanh

/** Operaciones simples sobre bloques de audio en coma flotante (−1..1). */
object SignalOps {
    private const val SHORT_SCALE = 32768f
    private const val LIMIT_KNEE = 0.9f

    fun shortsToFloats(input: ShortArray, length: Int, output: FloatArray) {
        for (i in 0 until length) output[i] = input[i] / SHORT_SCALE
    }

    fun floatsToShorts(input: FloatArray, offset: Int, length: Int, output: ShortArray, outOffset: Int) {
        for (i in 0 until length) {
            val v = (input[offset + i] * SHORT_SCALE).toInt().coerceIn(-32768, 32767)
            output[outOffset + i] = v.toShort()
        }
    }

    fun applyGain(buffer: FloatArray, length: Int, linearGain: Float) {
        if (linearGain == 1f) return
        for (i in 0 until length) buffer[i] *= linearGain
    }

    /**
     * Limitador suave: no toca la señal por debajo de 0,9 y comprime con tanh por encima,
     * de modo que nunca pasa de 1,0 (sin recorte digital duro aunque la ganancia sea alta).
     */
    fun softLimit(buffer: FloatArray, length: Int) {
        val headroom = 1f - LIMIT_KNEE
        for (i in 0 until length) {
            val x = buffer[i]
            val a = abs(x)
            if (a > LIMIT_KNEE) {
                val limited = LIMIT_KNEE + headroom * tanh((a - LIMIT_KNEE) / headroom)
                buffer[i] = if (x < 0) -limited else limited
            }
        }
    }

    fun peak(buffer: FloatArray, length: Int): Float {
        var p = 0f
        for (i in 0 until length) {
            val a = abs(buffer[i])
            if (a > p) p = a
        }
        return p
    }

    fun rms(buffer: FloatArray, length: Int): Float {
        if (length == 0) return 0f
        var sum = 0.0
        for (i in 0 until length) sum += buffer[i] * buffer[i]
        return sqrt(sum / length).toFloat()
    }

    fun toDb(linear: Float, floorDb: Float = -90f): Float =
        if (linear <= 0f) floorDb else (20f * log10(linear)).coerceAtLeast(floorDb)
}
