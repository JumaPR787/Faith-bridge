package com.faithbridge.v2.translate

import com.faithbridge.v2.bible.VerseLookup
import com.faithbridge.v2.bible.VerseText
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.EngineSettings
import com.faithbridge.v2.domain.model.LanguageSettings
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.domain.model.TranslationSettings
import com.faithbridge.v2.glossary.GlossaryPair
import com.faithbridge.v2.glossary.GlossarySource
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.metrics.LatencyTracker
import com.faithbridge.v2.net.NetworkState
import com.faithbridge.v2.stt.Utterance
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class TranslationControllerTest {

    /** Traductor falso: responde «EN(texto)» en dos fragmentos; las parciales pueden quedarse colgadas. */
    private class FakeTranslator(override val id: TranslationProviderId, private val failFinals: Boolean = false) : OfflineTranslator {
        val requests = CopyOnWriteArrayList<TranslationRequest>()
        val cancelled = CopyOnWriteArrayList<String>()
        var hangPartials = false
        var ready = true
        override fun supports(source: String?, target: String) = true
        override fun isUsable(config: TranslatorConfig) = true
        override suspend fun refreshModels() = Unit
        override fun isReadyFor(source: String?, target: String) = ready
        override fun translate(request: TranslationRequest, config: TranslatorConfig): Flow<String> = flow {
            requests += request
            if (failFinals && !request.partial) throw TranslationException(TranslationErrorKind.NETWORK, "down")
            val out = "EN(${request.text})"
            emit(out.take(out.length / 2))
            if (request.partial && hangPartials) {
                try {
                    CompletableDeferred<Unit>().await()
                } finally {
                    cancelled += request.id
                }
            }
            emit(out)
        }
    }

    private val updates = MutableSharedFlow<Utterance>(extraBufferCapacity = 64)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val latency = LatencyTracker()
    private val online = MutableStateFlow(true)
    private val glossary = object : GlossarySource {
        override fun pairs(source: String?, target: String) = listOf(GlossaryPair("Dios", "God"))
        override fun keyterms(source: String) = listOf("Dios")
    }
    private val verses = VerseResolver(VerseLookup { _, ref -> VerseText(ref, "KJV", "For God so loved the world") })

    private fun controller(cloud: FakeTranslator, offline: FakeTranslator? = null) = TranslationController(
        source = { updates },
        registry = TranslatorRegistry(mapOf(TranslationProviderId.CLAUDE to cloud), { cloud }, offline),
        glossary = glossary,
        verses = verses,
        connectivity = object : NetworkState { override val online: StateFlow<Boolean> = this@TranslationControllerTest.online },
        latency = latency,
        appScope = scope,
    ).apply { debounceMs = 10 }

    private fun settings(target: String = "en") = AppSettings(
        languages = LanguageSettings(source = "es", target = target),
        engines = EngineSettings(connectionMode = ConnectionMode.DIRECT, translationProvider = TranslationProviderId.CLAUDE, offlineFallback = true),
        translation = TranslationSettings(contextSentences = 3, bibleVersions = mapOf("en" to "kjv")),
    )

    private fun utterance(id: Long, text: String, final: Boolean, language: String? = "es") =
        Utterance(id, text, language, final, System.nanoTime(), 100)

    private fun until(what: String, ms: Long = 3000, cond: () -> Boolean) {
        val t0 = System.currentTimeMillis()
        while (!cond()) {
            if (System.currentTimeMillis() - t0 > ms) throw AssertionError("timeout: $what")
            Thread.sleep(5)
        }
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun translatesPartialsIncrementallyAndFinalsWithContextGlossaryAndVerses() {
        val cloud = FakeTranslator(TranslationProviderId.CLAUDE)
        val c = controller(cloud)
        c.start(settings())
        Thread.sleep(50)
        updates.tryEmit(utterance(1, "Como dice Juan 3:16", final = false))
        until("partial") { c.state.value.items.firstOrNull()?.text == "EN(Como dice Juan 3:16)" }
        assertTrue(cloud.requests.first().partial)
        assertTrue(cloud.requests.first().context.isEmpty())

        updates.tryEmit(utterance(1, "Como dice Juan 3:16, Dios amó al mundo.", final = true))
        until("final") { c.state.value.items.first().final }
        val final = cloud.requests.last()
        assertEquals(false, final.partial)
        assertEquals(listOf(GlossaryPair("Dios", "God")), final.glossary)
        assertEquals("For God so loved the world", final.verses.single().text)
        assertEquals("John 3:16", final.verses.single().reference)
        assertEquals("EN(Como dice Juan 3:16, Dios amó al mundo.)", c.state.value.items.first().stable)

        // La frase siguiente lleva la anterior como contexto.
        updates.tryEmit(utterance(2, "Amén.", final = true))
        until("second final") { c.state.value.items.size == 2 && c.state.value.items[1].final }
        assertEquals(listOf(ContextPair("Como dice Juan 3:16, Dios amó al mundo.", "EN(Como dice Juan 3:16, Dios amó al mundo.)")), cloud.requests.last().context)
        assertTrue(latency.snapshot.value[LatencyStage.TRANSLATION] != null)
    }

    @Test
    fun aNewerPartialCancelsTheOlderOneAndTinyChangesDoNotTriggerRequests() {
        val cloud = FakeTranslator(TranslationProviderId.CLAUDE).apply { hangPartials = true }
        val c = controller(cloud)
        c.start(settings())
        Thread.sleep(50)
        updates.tryEmit(utterance(1, "Porque de tal", final = false))
        until("first partial") { cloud.requests.size == 1 }
        updates.tryEmit(utterance(1, "Porque de tal manera", final = false)) // +1 palabra: no basta
        Thread.sleep(80)
        assertEquals(1, cloud.requests.size)
        updates.tryEmit(utterance(1, "Porque de tal manera amó Dios", final = false))
        until("second partial") { cloud.requests.size == 2 }
        until("first cancelled") { cloud.cancelled.contains("1-1") }
    }

    @Test
    fun sameLanguageIsShownAsIsAndNoTargetMeansNoWork() {
        val cloud = FakeTranslator(TranslationProviderId.CLAUDE)
        val c = controller(cloud)
        c.start(settings())
        Thread.sleep(50)
        updates.tryEmit(utterance(1, "Praise the Lord.", final = true, language = "en"))
        until("passthrough") { c.state.value.items.firstOrNull()?.stable == "Praise the Lord." }
        assertTrue(cloud.requests.isEmpty())

        c.start(settings(target = "none"))
        Thread.sleep(50)
        updates.tryEmit(utterance(2, "Hola.", final = true))
        Thread.sleep(80)
        assertTrue(cloud.requests.isEmpty())
        assertEquals(false, c.status.value.active)
    }

    @Test
    fun aFinalThatFailsInTheCloudFallsBackToTheDevice() {
        val cloud = FakeTranslator(TranslationProviderId.CLAUDE, failFinals = true)
        val offline = FakeTranslator(TranslationProviderId.MLKIT)
        val c = controller(cloud, offline)
        c.start(settings())
        Thread.sleep(50)
        updates.tryEmit(utterance(1, "Dios es fiel.", final = true))
        until("fallback") { c.state.value.items.firstOrNull()?.final == true }
        val item = c.state.value.items.first()
        assertEquals(TranslationProviderId.MLKIT, item.provider)
        assertEquals(false, item.failed)
        assertEquals("EN(Dios es fiel.)", item.text)
    }

    @Test
    fun withoutInternetTheDeviceTranslatorIsUsedDirectly() {
        online.value = false
        val cloud = FakeTranslator(TranslationProviderId.CLAUDE)
        val offline = FakeTranslator(TranslationProviderId.MLKIT)
        val c = controller(cloud, offline)
        c.start(settings())
        Thread.sleep(50)
        updates.tryEmit(utterance(1, "Gracia.", final = true))
        until("offline") { c.state.value.items.firstOrNull()?.final == true }
        assertTrue(cloud.requests.isEmpty())
        assertEquals(1, offline.requests.size)
        assertTrue(c.status.value.offline)
    }
}
