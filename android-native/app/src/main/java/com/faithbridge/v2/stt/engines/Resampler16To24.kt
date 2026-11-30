package com.faithbridge.v2.stt.engines

/**
 * 16 kHz → 24 kHz (lo que pide OpenAI Realtime) por interpolación lineal con estado entre
 * bloques. Para voz basta: la banda útil (< 8 kHz) no se altera de forma audible.
 */
class Resampler16To24 {
    private var previous: Short = 0
    /** Posición de la próxima salida, en muestras de entrada, relativa a [previous] (−1 = previous). */
    private var position = 0.0

    fun process(input: ShortArray): ShortArray {
        if (input.isEmpty()) return ShortArray(0)
        val out = ShortArray(((input.size - position) * 1.5).toInt() + 2)
        var count = 0
        var pos = position
        val step = 2.0 / 3.0
        // pos se mide desde input[0]; pos < 0 interpola entre previous e input[0].
        while (pos <= input.size - 1) {
            val i = kotlin.math.floor(pos).toInt()
            val frac = pos - i
            val a = if (i < 0) previous.toDouble() else input[i].toDouble()
            val b = input[(i + 1).coerceAtMost(input.size - 1)].toDouble()
            out[count++] = (a + (b - a) * frac).toInt().coerceIn(-32768, 32767).toShort()
            pos += step
        }
        previous = input[input.size - 1]
        position = pos - input.size
        return out.copyOf(count)
    }

    fun reset() {
        previous = 0
        position = 0.0
    }
}
