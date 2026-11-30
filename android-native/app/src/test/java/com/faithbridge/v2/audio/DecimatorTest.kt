package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.dsp.Decimator
import com.faithbridge.v2.audio.dsp.SignalOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecimatorTest {

    /** Pasa un tono por bloques de 10 ms y devuelve la amplitud RMS de la salida estable. */
    private fun outputRms(freq: Double): Float {
        val d = Decimator()
        val block = 480
        val out = FloatArray(block / 3 + 1)
        val collected = ArrayList<Float>()
        for (b in 0 until 50) {
            val input = TestSignals.sine(freq, 48_000, block, amplitude = 0.5f, startSample = b * block)
            val n = d.process(input, block, out)
            if (b >= 5) for (i in 0 until n) collected += out[i]
        }
        return SignalOps.rms(collected.toFloatArray(), collected.size)
    }

    @Test
    fun outputsOneThirdOfTheSamplesAcrossUnevenBlocks() {
        val d = Decimator()
        val out = FloatArray(1000)
        var total = 0
        for (len in intArrayOf(100, 7, 480, 1, 2, 410)) total += d.process(FloatArray(len), len, out)
        assertEquals(1000 / 3 + 1, total)
    }

    @Test
    fun keepsSpeechBandAndRejectsAliasing() {
        val inputRms = 0.5f / kotlin.math.sqrt(2f)
        val pass = outputRms(1_000.0) / inputRms
        val stop = outputRms(12_000.0) / inputRms
        assertEquals(1f, pass, 0.02f)
        assertTrue("12 kHz attenuation was ${SignalOps.toDb(stop)} dB", SignalOps.toDb(stop) < -60f)
    }
}
