package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.dsp.AiNoiseSuppressor
import com.faithbridge.v2.audio.dsp.AiNoiseSuppressorFactory
import com.faithbridge.v2.audio.vad.VoiceActivityDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioProcessingChainTest {

    /** VAD falso: voz cuando la ventana tiene energía. */
    private class FakeVad : VoiceActivityDetector {
        override val name = "fake"
        override val windowSamples = 512
        var closed = false
        override fun speechProbability(window: FloatArray): Float =
            if (window.any { kotlin.math.abs(it) > 0.05f }) 0.95f else 0.0f
        override fun reset() = Unit
        override fun close() { closed = true }
    }

    private class CountingDenoiser : AiNoiseSuppressor {
        override val sampleRate = 48_000
        override val frameSize = 480
        var frames = 0
        override fun process(frame: FloatArray): Float { frames++; return 0.5f }
        override fun close() = Unit
    }

    private val params = ProcessingParams(
        distanceMode = false, gainDb = 0, agcEnabled = false,
        aiNoiseSuppression = false, vadEnabled = true, vadThreshold = 0.5f,
    )

    private fun feed(chain: AudioProcessingChain, blocks: List<ShortArray>, p: ProcessingParams): List<AudioEvent> {
        val events = mutableListOf<AudioEvent>()
        blocks.forEachIndexed { i, b -> chain.process(b, b.size, i * 10_000_000L, p) { events += it } }
        return events
    }

    private fun tone(rate: Int, blocks: Int, amp: Float, start: Int = 0) =
        List(blocks) { TestSignals.sineShorts(440.0, rate, rate / 100, amp, startSample = (start + it) * rate / 100) }

    @Test
    fun capturesAt48kAndEmits16kFramesOfFortyMs() {
        val chain = AudioProcessingChain(48_000, { null }, vad = null)
        val events = feed(chain, tone(48_000, 100, 0.3f), params.copy(vadEnabled = false))
        val frames = events.filterIsInstance<AudioEvent.Frame>().map { it.frame }
        assertTrue(events.first() is AudioEvent.SpeechStarted)
        assertEquals(25, frames.size)
        assertTrue(frames.all { it.pcm.size == 640 && it.sampleRate == 16_000 && it.durationMs == 40 })
        assertEquals((0L until 25L).toList(), frames.map { it.sequence })
    }

    @Test
    fun silenceIsGatedAndSpeechIsSentWithEndEvent() {
        val vad = FakeVad()
        val chain = AudioProcessingChain(16_000, { null }, vad)
        val blocks = List(50) { ShortArray(160) } + tone(16_000, 100, 0.3f) + List(100) { ShortArray(160) }
        val events = feed(chain, blocks, params)
        val kinds = events.map { it::class.simpleName }
        assertEquals("SpeechStarted", kinds.first())
        assertEquals("SpeechEnded", kinds.last())
        val frames = events.count { it is AudioEvent.Frame }
        // 1 s de voz = 25 bloques, más audio previo y la cola de silencio; nunca los 6,25 s completos.
        assertTrue("frames=$frames", frames in 25..45)
        chain.close()
        assertTrue(vad.closed)
    }

    @Test
    fun distanceModeRaisesLevelOfQuietVoice() {
        val quiet = tone(16_000, 300, 0.01f)
        val off = AudioProcessingChain(16_000, { null }, null)
        val on = AudioProcessingChain(16_000, { null }, null)
        var levelOff = AudioLevel.SILENT
        var levelOn = AudioLevel.SILENT
        val pOff = params.copy(vadEnabled = false)
        val pOn = pOff.copy(distanceMode = true, gainDb = 12, agcEnabled = true)
        quiet.forEachIndexed { i, b ->
            levelOff = off.process(b, b.size, i.toLong(), pOff) {}
            levelOn = on.process(b, b.size, i.toLong(), pOn) {}
        }
        assertTrue("off=${levelOff.rmsDb} on=${levelOn.rmsDb}", levelOn.rmsDb - levelOff.rmsDb > 15f)
        assertTrue(levelOn.appliedGainDb > 12f)
        assertFalse(levelOn.inputClipping)
    }

    @Test
    fun aiNoiseSuppressionRunsOnlyInDistanceModeAt48k() {
        val denoiser = CountingDenoiser()
        val chain = AudioProcessingChain(48_000, AiNoiseSuppressorFactory { denoiser }, null)
        val p = params.copy(vadEnabled = false, aiNoiseSuppression = true)
        feed(chain, tone(48_000, 10, 0.2f), p)
        assertEquals(0, denoiser.frames)
        feed(chain, tone(48_000, 10, 0.2f), p.copy(distanceMode = true))
        assertEquals(10, denoiser.frames)
        assertTrue(chain.aiNoiseSuppressionActive)
    }

    @Test
    fun missingNativeLibraryDisablesAiNoiseSuppression() {
        val chain = AudioProcessingChain(48_000, { null }, null)
        feed(chain, tone(48_000, 2, 0.2f), params.copy(distanceMode = true, aiNoiseSuppression = true))
        assertFalse(chain.aiNoiseSuppressionActive)
        assertFalse(chain.aiNoiseSuppressionSupported)
    }

    @Test
    fun clippingIsReported() {
        val chain = AudioProcessingChain(16_000, { null }, null)
        val level = chain.process(ShortArray(160) { 32767 }, 160, 0, params.copy(vadEnabled = false)) {}
        assertTrue(level.inputClipping)
    }
}
