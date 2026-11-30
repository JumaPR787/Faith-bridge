package com.faithbridge.v2.audio

/** Formato de audio de toda la app. */
object AudioConstants {
    /** Frecuencia que reciben los motores de voz: 16 kHz, mono, PCM 16 bits little-endian. */
    const val OUTPUT_SAMPLE_RATE = 16_000

    /**
     * Frecuencia de captura preferida. 48 kHz es la nativa de casi todos los teléfonos
     * (no obliga a Android a remuestrear) y es la que exige RNNoise. Se reduce a 16 kHz
     * con un filtro FIR propio. Si el dispositivo no la acepta, se captura a 16 kHz directo.
     */
    const val CAPTURE_RATE_HIGH = 48_000
    const val CAPTURE_RATE_FALLBACK = OUTPUT_SAMPLE_RATE

    /** Cada lectura de AudioRecord: 10 ms (= un cuadro de RNNoise a 48 kHz). */
    const val READ_BLOCK_MS = 10

    /** Tamaño de los bloques enviados al motor de voz. Deepgram recomienda 20–100 ms. */
    const val FRAME_MS = 40
    val FRAME_MS_RANGE = 20..100

    /** Audio previo al inicio de la voz que se envía para no cortar la primera sílaba. */
    const val PRE_ROLL_MS = 240

    /** Tiempo de silencio tras la voz antes de declarar el fin del habla. */
    const val HANGOVER_MS = 480

    /** Frecuencia de actualización del medidor de nivel. */
    const val LEVEL_UPDATE_MS = 50

    fun samplesFor(ms: Int, sampleRate: Int): Int = sampleRate / 1000 * ms
}
