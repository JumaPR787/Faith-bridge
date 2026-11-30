package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.vad.VoiceGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceGateTest {

    private fun frame(seq: Long) = AudioFrame(ShortArray(640), 16_000, seq, seq * 40_000_000L, 0f)

    private fun runGate(probabilities: List<Float>, enabled: Boolean = true): List<String> {
        val gate = VoiceGate(frameMs = 40, preRollMs = 120, hangoverMs = 160)
        val events = mutableListOf<String>()
        probabilities.forEachIndexed { i, p ->
            gate.process(frame(i.toLong()), p, enabled, threshold = 0.5f) { e ->
                events += when (e) {
                    is AudioEvent.SpeechStarted -> "start"
                    is AudioEvent.Frame -> "f${e.frame.sequence}"
                    is AudioEvent.SpeechEnded -> "end"
                }
            }
        }
        return events
    }

    @Test
    fun silenceIsNotSent() {
        assertEquals(emptyList<String>(), runGate(List(20) { 0.1f }))
    }

    @Test
    fun onsetSendsPreRollThenSpeech() {
        val events = runGate(listOf(0.1f, 0.1f, 0.1f, 0.1f, 0.1f, 0.9f, 0.9f))
        assertEquals(listOf("start", "f2", "f3", "f4", "f5", "f6"), events)
    }

    @Test
    fun endsOnlyAfterHangoverAndIgnoresShortPauses() {
        val p = listOf(0.9f, 0.9f, 0.2f, 0.2f, 0.9f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f, 0.2f)
        val events = runGate(p)
        assertEquals(listOf("start", "f0", "f1", "f2", "f3", "f4", "f5", "f6", "f7", "f8", "end"), events)
    }

    @Test
    fun hysteresisKeepsSpeechBetweenThresholds() {
        val events = runGate(listOf(0.9f) + List(10) { 0.4f })
        assertTrue("end" !in events)
    }

    @Test
    fun disabledGateSendsEverything() {
        val events = runGate(List(3) { 0f }, enabled = false)
        assertEquals(listOf("start", "f0", "f1", "f2"), events)
    }
}
