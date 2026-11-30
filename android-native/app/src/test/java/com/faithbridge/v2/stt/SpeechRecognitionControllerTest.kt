package com.faithbridge.v2.stt

import com.faithbridge.v2.audio.AudioEvent
import com.faithbridge.v2.audio.AudioEventSource
import com.faithbridge.v2.audio.AudioFrame
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.EngineSettings
import com.faithbridge.v2.domain.model.LanguageSettings
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.metrics.LatencyTracker
import com.faithbridge.v2.net.NetworkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class SpeechRecognitionControllerTest {

    private class FakeAudio : AudioEventSource {
        val flow = MutableSharedFlow<AudioEvent>(extraBufferCapacity = 1024)
        override val events: SharedFlow<AudioEvent> = flow
        private var seq = 0L
        fun frame() = flow.tryEmit(AudioEvent.Frame(AudioFrame(ShortArray(640), 16_000, seq++, System.nanoTime(), 1f)))
        fun end() = flow.tryEmit(AudioEvent.SpeechEnded(System.nanoTime()))
    }

    private class FakeNetwork : NetworkState {
        override val online: StateFlow<Boolean> = MutableStateFlow(true)
    }

    private class FakeSession(val config: SpeechConfig, val listener: SpeechSessionListener, private val failWith: SpeechException?) : SpeechSession {
        val frames = AtomicInteger()
        val ends = AtomicInteger()
        @Volatile var closed = false
        override suspend fun connect() { failWith?.let { throw it } }
        override fun sendAudio(frame: AudioFrame) { frames.incrementAndGet() }
        override fun endOfSpeech() { ends.incrementAndGet() }
        override fun close() { closed = true }
    }

    private class FakeEngine(
        override val id: SttProviderId,
        private val languages: Set<String>? = null,
        var usable: Boolean = true,
    ) : SpeechEngine {
        val sessions = CopyOnWriteArrayList<FakeSession>()
        /** Errores para los próximos connect(), en orden. */
        val connectFailures = ArrayDeque<SpeechException>()
        override fun supports(language: String) = languages?.contains(language) ?: true
        override fun isUsable(config: SpeechConfig) = usable
        override fun createSession(config: SpeechConfig, listener: SpeechSessionListener): SpeechSession =
            FakeSession(config, listener, synchronized(connectFailures) { connectFailures.removeFirstOrNull() }).also { sessions += it }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audio = FakeAudio()
    private val deepgram = FakeEngine(SttProviderId.DEEPGRAM, languages = setOf("es", "en"))
    private val openAi = FakeEngine(SttProviderId.OPENAI_REALTIME)
    private val google = FakeEngine(SttProviderId.GOOGLE_V2, usable = false)
    private val vosk = FakeEngine(SttProviderId.VOSK, languages = setOf("es"), usable = false)
    private val latency = LatencyTracker()
    private val controller = SpeechRecognitionController(
        audio, SpeechEngineRegistry(listOf(deepgram, openAi, google), vosk), FakeNetwork(), latency, scope,
    ).apply {
        baseBackoffMs = 10
        maxBackoffMs = 50
        probeIntervalMs = 20
    }

    private fun settings(source: String = "es", offline: Boolean = true) = AppSettings(
        languages = LanguageSettings(source = source, target = "en"),
        engines = EngineSettings(backendUrl = "https://example.com", offlineFallback = offline),
    )

    private fun until(message: String = "condition", ms: Long = 3000, cond: () -> Boolean) {
        val t0 = System.currentTimeMillis()
        while (!cond()) {
            if (System.currentTimeMillis() - t0 > ms) throw AssertionError("timeout waiting for $message")
            Thread.sleep(5)
        }
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun streamsAudioAndBuildsTheTranscript() {
        controller.start(settings())
        until("live") { controller.status.value.phase == SttPhase.LIVE }
        repeat(5) { audio.frame() }
        val s = deepgram.sessions.single()
        until("frames") { s.frames.get() == 5 }
        s.listener.onHypothesis(Hypothesis("Dios", false, "es", 200))
        until("partial") { controller.transcript.value.partial?.text == "Dios" }
        s.listener.onHypothesis(Hypothesis("Dios es amor.", true, "es", 200))
        until("final") { controller.transcript.value.finals.size == 1 }
        val t = controller.transcript.value
        assertEquals("Dios es amor.", t.finals[0].text)
        assertEquals(t.finals[0].id, 1L)
        assertEquals(null, t.partial)
        assertTrue(latency.snapshot.value[LatencyStage.STT] != null)
        audio.end()
        until("end of speech") { s.ends.get() == 1 }
    }

    @Test
    fun reconnectsAfterNetworkLossAndReplaysTheAudioCapturedMeanwhile() {
        controller.start(settings())
        until("live") { controller.status.value.phase == SttPhase.LIVE }
        val first = deepgram.sessions.single()
        first.listener.onHypothesis(Hypothesis("En el principio", false, "es", 100))
        until("partial") { controller.transcript.value.partial != null }
        deepgram.connectFailures += SpeechException(SpeechErrorKind.NETWORK, "down")
        first.listener.onFailure(SpeechException(SpeechErrorKind.NETWORK, "lost"))
        // Lo reconocido hasta el corte no se pierde.
        until("promoted") { controller.transcript.value.finals.map { it.text } == listOf("En el principio") }
        repeat(10) { audio.frame() }
        audio.end()
        until("reconnected") { deepgram.sessions.size == 3 && controller.status.value.phase == SttPhase.LIVE }
        val third = deepgram.sessions[2]
        until("replayed") { third.frames.get() == 10 && third.ends.get() == 1 }
        assertTrue(first.closed)
    }

    @Test
    fun usesAnotherEngineWhenThePreferredOneDoesNotKnowTheLanguage() {
        controller.start(settings(source = "ht"))
        until("live") { controller.status.value.phase == SttPhase.LIVE }
        assertEquals(SttProviderId.OPENAI_REALTIME, controller.status.value.engine)
        assertEquals(SttProviderId.DEEPGRAM, controller.status.value.requested)
        assertEquals(0, deepgram.sessions.size)
    }

    @Test
    fun refreshesTheDeviceTokenOnceAfterAuthError() {
        deepgram.connectFailures += SpeechException(SpeechErrorKind.AUTH, "401")
        controller.start(settings())
        until("live") { controller.status.value.phase == SttPhase.LIVE }
        assertEquals(listOf(false, true), deepgram.sessions.map { it.config.refreshCredentials })
    }

    @Test
    fun fallsBackToOfflineOnQuotaAndFailsWithoutAModel() {
        vosk.usable = true
        deepgram.connectFailures += SpeechException(SpeechErrorKind.QUOTA, "quota")
        openAi.connectFailures += SpeechException(SpeechErrorKind.QUOTA, "quota")
        controller.start(settings())
        until("offline") { controller.status.value.phase == SttPhase.OFFLINE }
        assertEquals(SttProviderId.VOSK, controller.status.value.engine)
        // Con la red disponible, la sonda vuelve a la nube en una pausa entre frases.
        until("back to cloud", ms = 5000) { controller.status.value.phase == SttPhase.LIVE }
        controller.stop()
        until("idle") { controller.status.value.phase == SttPhase.IDLE }

        vosk.usable = false
        deepgram.connectFailures += SpeechException(SpeechErrorKind.QUOTA, "quota")
        controller.start(settings())
        until("failed") { controller.status.value.phase == SttPhase.FAILED }
        assertEquals(SpeechErrorKind.QUOTA, controller.status.value.error)
    }

    @Test
    fun reportsFailureWhenNoEngineCanHelp() = runBlocking {
        openAi.usable = false
        controller.start(settings(source = "xx").let { it.copy(languages = it.languages.copy(custom = listOf(com.faithbridge.v2.domain.model.Language("xx", "X")))) })
        until("failed") { controller.status.value.phase == SttPhase.FAILED }
    }
}
