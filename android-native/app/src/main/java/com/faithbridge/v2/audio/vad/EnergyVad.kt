package com.faithbridge.v2.audio.vad

import com.faithbridge.v2.audio.dsp.SignalOps

/**
 * Respaldo si Silero no puede cargarse: compara la energía de cada ventana con un piso de
 * ruido que se adapta (baja rápido, sube despacio). Menos preciso con música o murmullo,
 * pero nunca deja la app sin detección de voz.
 */
class EnergyVad(
    override val windowSamples: Int = 512,
    private val windowMs: Float = 32f,
) : VoiceActivityDetector {

    override val name: String = "energy"
    private var noiseFloorDb = INITIAL_FLOOR_DB

    override fun speechProbability(window: FloatArray): Float {
        val db = SignalOps.toDb(SignalOps.rms(window, windowSamples))
        noiseFloorDb = if (db < noiseFloorDb) {
            noiseFloorDb + (db - noiseFloorDb) * FALL_RATE
        } else {
            noiseFloorDb + RISE_DB_PER_SECOND * windowMs / 1000f
        }.coerceIn(MIN_FLOOR_DB, MAX_FLOOR_DB)
        val snr = db - noiseFloorDb
        return ((snr - SNR_START_DB) / (SNR_FULL_DB - SNR_START_DB)).coerceIn(0f, 1f)
    }

    override fun reset() {
        noiseFloorDb = INITIAL_FLOOR_DB
    }

    override fun close() = Unit

    private companion object {
        const val INITIAL_FLOOR_DB = -60f
        const val MIN_FLOOR_DB = -90f
        const val MAX_FLOOR_DB = -20f
        const val FALL_RATE = 0.3f
        const val RISE_DB_PER_SECOND = 3f
        const val SNR_START_DB = 6f
        const val SNR_FULL_DB = 18f
    }
}
