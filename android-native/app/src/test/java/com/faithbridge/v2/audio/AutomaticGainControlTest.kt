package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.dsp.AutomaticGainControl
import com.faithbridge.v2.audio.dsp.SignalOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticGainControlTest {

    private fun run(agc: AutomaticGainControl, amplitude: Float, seconds: Int, speech: Boolean = true): Float {
        var last = 0f
        repeat(seconds * 100) { b ->
            val block = TestSignals.sine(300.0, 16_000, 160, amplitude, startSample = b * 160)
            agc.process(block, 160, speech)
            last = SignalOps.toDb(SignalOps.rms(block, 160))
        }
        return last
    }

    @Test
    fun raisesDistantVoiceTowardsTarget() {
        val agc = AutomaticGainControl(16_000)
        val outDb = run(agc, amplitude = 0.01f, seconds = 6) // ≈ −43 dBFS de entrada
        assertEquals(-18f, outDb, 1.5f)
    }

    @Test
    fun lowersLoudVoiceQuickly() {
        val agc = AutomaticGainControl(16_000)
        val outDb = run(agc, amplitude = 0.9f, seconds = 1)
        assertEquals(-18f, outDb, 1.5f)
    }

    @Test
    fun neverExceedsMaxGain() {
        val agc = AutomaticGainControl(16_000, maxGainDb = 20f)
        run(agc, amplitude = 0.0002f, seconds = 10)
        assertTrue(agc.currentGainDb <= 20f + 1e-3f)
    }

    @Test
    fun holdsGainWhenThereIsNoSpeech() {
        val agc = AutomaticGainControl(16_000)
        run(agc, amplitude = 0.01f, seconds = 6)
        val before = agc.currentGainDb
        run(agc, amplitude = 0.001f, seconds = 3, speech = false)
        assertEquals(before, agc.currentGainDb, 1e-3f)
    }
}
