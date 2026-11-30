package com.faithbridge.v2.stt

import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.metrics.LatencyStats
import com.faithbridge.v2.metrics.StreamTimeline
import com.faithbridge.v2.stt.engines.DeepgramEngine
import com.faithbridge.v2.stt.engines.OpenAiRealtimeEngine
import com.faithbridge.v2.stt.engines.Resampler16To24
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpeechSupportTest {

    @Test
    fun languagesMapToTheRightModels() {
        assertEquals(SpeechLanguages.DeepgramChoice("nova-3", "multi"), SpeechLanguages.deepgram(Languages.AUTO))
        assertEquals(SpeechLanguages.DeepgramChoice("nova-3", "es"), SpeechLanguages.deepgram("es"))
        assertEquals(SpeechLanguages.DeepgramChoice("nova-3", "pt"), SpeechLanguages.deepgram("pt-BR"))
        assertEquals(SpeechLanguages.DeepgramChoice("nova-2", "ko"), SpeechLanguages.deepgram("ko"))
        assertEquals(SpeechLanguages.DeepgramChoice("nova-2", "zh-CN"), SpeechLanguages.deepgram("zh"))
        assertNull(SpeechLanguages.deepgram("ht"))
        assertTrue(SpeechLanguages.openAiSupports("ht"))
        assertEquals("cmn-Hans-CN", SpeechLanguages.google("zh"))
        assertNull(SpeechLanguages.google(Languages.AUTO))
        assertNull(SpeechLanguages.google("ht"))
    }

    @Test
    fun deepgramQueryHasLowLatencySettingsAndKeytermsOnlyOnNova3() {
        val cfg = SpeechConfig("es", ConnectionMode.PROXY, "https://x", keyterms = listOf("Espíritu Santo"))
        val q = DeepgramEngine.query(cfg)
        assertTrue(q.contains("model=nova-3"))
        assertTrue(q.contains("interim_results=true"))
        assertTrue(q.contains("no_delay=true"))
        assertTrue(q.contains("keyterm=Esp%C3%ADritu%20Santo"))
        assertFalse(DeepgramEngine.query(cfg.copy(language = "ko")).contains("keyterm"))
    }

    @Test
    fun openAiSessionUpdateIsTranscriptionOnlyWithManualTurns() {
        val update = OpenAiRealtimeEngine.sessionUpdate(SpeechConfig("ht", ConnectionMode.DIRECT, "", farField = true))
        assertTrue(update.contains("\"type\":\"transcription\""))
        assertTrue(update.contains("\"language\":\"ht\""))
        assertTrue(update.contains("\"turn_detection\":null"))
        assertTrue(update.contains("\"far_field\""))
        assertTrue(update.contains("\"rate\":24000"))
    }

    @Test
    fun resamplerProducesOneAndAHalfTimesTheSamplesAndKeepsTheTone() {
        val r = Resampler16To24()
        var total = 0
        val out = ArrayList<Short>()
        repeat(25) { b ->
            val input = ShortArray(640) { (10000 * sin(2 * PI * 440 * (b * 640 + it) / 16000)).toInt().toShort() }
            val o = r.process(input)
            total += o.size
            out += o.toList()
        }
        assertTrue("total=$total", abs(total - 24000) <= 2)
        // El tono de 440 Hz debe seguir allí: comparar con el seno ideal a 24 kHz.
        var maxErr = 0
        for (i in 100 until 23000) {
            val ideal = (10000 * sin(2 * PI * 440 * i / 24000)).toInt()
            maxErr = maxOf(maxErr, abs(out[i] - ideal))
        }
        assertTrue("maxErr=$maxErr", maxErr < 200)
    }

    @Test
    fun timelineMapsStreamTimeToCaptureTime() {
        val t = StreamTimeline(capacity = 4)
        t.record(40, 1_000)
        t.record(40, 2_000)
        t.record(40, 3_000)
        assertEquals(1_000L, t.captureTimeAt(10))
        assertEquals(2_000L, t.captureTimeAt(80))
        assertEquals(3_000L, t.captureTimeAt(500))
        t.record(40, 4_000)
        t.record(40, 5_000)
        assertNull(t.captureTimeAt(10))
        assertEquals(5_000L, t.captureTimeAt(200))
    }

    @Test
    fun latencyStatsPercentiles() {
        val s = LatencyStats(window = 10)
        (1..20).forEach { s.add(it * 10L) }
        val snap = s.snapshot()!!
        assertEquals(10, snap.count)
        assertEquals(200L, snap.lastMs)
        assertEquals(150L, snap.p50Ms)
        assertEquals(190L, snap.p95Ms)
    }
}
