package com.faithbridge.v2.audio

import kotlin.math.PI
import kotlin.math.sin

object TestSignals {
    fun sine(freqHz: Double, rate: Int, samples: Int, amplitude: Float = 0.5f, startSample: Int = 0) =
        FloatArray(samples) { (amplitude * sin(2 * PI * freqHz * (it + startSample) / rate)).toFloat() }

    fun sineShorts(freqHz: Double, rate: Int, samples: Int, amplitude: Float = 0.5f, startSample: Int = 0) =
        ShortArray(samples) { (amplitude * 32767 * sin(2 * PI * freqHz * (it + startSample) / rate)).toInt().toShort() }
}
