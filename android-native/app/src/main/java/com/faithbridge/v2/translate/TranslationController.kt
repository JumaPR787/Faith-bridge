package com.faithbridge.v2.translate

import android.util.Log
import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.glossary.GlossarySource
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.metrics.LatencyTracker
import com.faithbridge.v2.net.NetworkState
import com.faithbridge.v2.stt.SpeechLanguages
import com.faithbridge.v2.stt.Utterance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Una frase con su traducción tal como se muestra. */
data class TranslatedUtterance(
    val id: Long,
    val sourceText: String,
    val stable: String,
    val tentative: String,
    val final: Boolean,
    val failed: Boolean = false,
    val provider: TranslationProviderId? = null,
    val latencyMs: Long? = null,
    /** Captura del audio de la frase: la interfaz mide con esto la latencia total voz → pantalla. */
    val captureTimeNanos: Long = 0,
) {
    val text: String get() = stable + tentative
}

data class TranslationState(val items: List<TranslatedUtterance> = emptyList())

data class TranslationStatus(
    val active: Boolean = false,
    val target: String? = null,
    val provider: TranslationProviderId? = null,
    val offline: Boolean = false,
    val lastError: TranslationErrorKind? = null,
)

/** Fuente de frases reconocidas (el controlador de voz o una falsa en pruebas). */
fun interface UtteranceSource {
    fun updates(): SharedFlow<Utterance>
}

/**
 * Traduce en paralelo a la transcripción, sin esperar a que termine la frase:
 * - Cada parcial nuevo (con al menos [MIN_NEW_WORDS] palabras más) lanza una traducción por
 *   streaming tras [DEBOUNCE_MS]; la anterior de esa frase se cancela.
 * - La frase final siempre se traduce con contexto (últimas 3–5 frases), glosario y versículos.
 * - [TranslationStabilizer] evita el parpadeo entre revisiones.
 * - Si no hay internet (o falla la nube en una final) y hay modelos de ML Kit, se traduce en el teléfono.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class TranslationController @Inject constructor(
    private val source: UtteranceSource,
    private val registry: TranslatorRegistry,
    private val glossary: GlossarySource,
    private val verses: VerseResolver,
    private val connectivity: NetworkState,
    private val latency: LatencyTracker,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val actor = Dispatchers.Default.limitedParallelism(1)

    private val _state = MutableStateFlow(TranslationState())
    val state: StateFlow<TranslationState> = _state.asStateFlow()

    private val _status = MutableStateFlow(TranslationStatus())
    val status: StateFlow<TranslationStatus> = _status.asStateFlow()

    internal var debounceMs = DEBOUNCE_MS

    private class Work(val id: Long) {
        val stabilizer = TranslationStabilizer()
        var debounce: Job? = null
        var partialJob: Job? = null
        var finalJob: Job? = null
        var lastRequestedWords = 0
        var revision = 0
        var firstChunkRecorded = false
        var latest: Utterance? = null
    }

    // ── Estado confinado al actor ──
    private var job: Job? = null
    private var settings: AppSettings? = null
    private var config = TranslatorConfig(com.faithbridge.v2.domain.model.ConnectionMode.PROXY, "")
    private val works = LinkedHashMap<Long, Work>()
    private val context = ArrayDeque<ContextPair>()

    fun start(settings: AppSettings) {
        appScope.launch(actor) { startInternal(settings, reset = true) }
    }

    /** Cambia idioma o proveedor sin borrar lo ya traducido. */
    fun reconfigure(settings: AppSettings) {
        appScope.launch(actor) { if (job != null) startInternal(settings, reset = false) }
    }

    fun stop() {
        appScope.launch(actor) { stopInternal() }
    }

    private fun startInternal(s: AppSettings, reset: Boolean) {
        stopInternal()
        if (reset) {
            _state.value = TranslationState()
            context.clear()
            verses.clear()
        }
        settings = s
        config = TranslatorConfig(s.engines.connectionMode, s.engines.backendUrl)
        val target = s.languages.target
        if (target == Languages.NONE) {
            _status.value = TranslationStatus(active = false)
            return
        }
        _status.value = TranslationStatus(active = true, target = target, provider = s.engines.translationProvider)
        appScope.launch { runCatching { registry.offline?.refreshModels() } }
        job = appScope.launch(actor) { source.updates().collect { onUtterance(it) } }
    }

    private fun stopInternal() {
        job?.cancel()
        job = null
        works.values.forEach { w ->
            w.debounce?.cancel()
            w.partialJob?.cancel()
            w.finalJob?.cancel()
        }
        works.clear()
        _status.value = _status.value.copy(active = false)
    }

    private fun onUtterance(u: Utterance) {
        val s = settings ?: return
        val work = works.getOrPut(u.id) { Work(u.id) }
        work.latest = u
        while (works.size > MAX_WORKS) works.remove(works.keys.first())
        upsert(u.id) {
            (it ?: TranslatedUtterance(u.id, u.text, "", "", final = false, captureTimeNanos = u.captureTimeNanos)).copy(sourceText = u.text)
        }

        if (u.final) {
            verses.remember(u.text)
            work.debounce?.cancel()
            work.partialJob?.cancel()
            work.finalJob?.cancel()
            work.finalJob = launchTranslation(work, u, partial = false)
            return
        }
        if (!s.translation.translateInterim) return
        work.debounce?.cancel()
        work.debounce = appScope.launch(actor) {
            delay(debounceMs)
            val latest = work.latest ?: return@launch
            if (latest.final) return@launch
            val words = wordCount(latest.text)
            if (words - work.lastRequestedWords < MIN_NEW_WORDS && !endsSentence(latest.text)) return@launch
            work.lastRequestedWords = words
            work.partialJob?.cancel()
            work.partialJob = launchTranslation(work, latest, partial = true)
        }
    }

    private fun launchTranslation(work: Work, u: Utterance, partial: Boolean): Job {
        val s = settings!!
        val revision = ++work.revision
        val requestId = "${u.id}-$revision"
        val target = s.languages.target
        val sourceLang = u.language ?: s.languages.source.takeIf { it != Languages.AUTO }

        // La persona habla ya en el idioma de destino: se muestra tal cual.
        if (sourceLang != null && SpeechLanguages.primary(sourceLang) == SpeechLanguages.primary(target)) {
            upsert(u.id) { it?.copy(stable = u.text, tentative = "", final = u.final) }
            return Job().apply { complete() }
        }

        return appScope.launch(Dispatchers.Default) {
            val custom = s.languages.custom
            val request = TranslationRequest(
                id = requestId,
                text = u.text,
                source = sourceLang,
                target = target,
                sourceName = sourceLang?.let { c -> custom.firstOrNull { it.code == c }?.nativeName },
                targetName = custom.firstOrNull { it.code == target }?.nativeName,
                partial = partial,
                context = if (partial) emptyList() else withContext(actor) { context.takeLast(s.translation.contextSentences) },
                glossary = if (s.translation.glossaryEnabled) glossary.pairs(sourceLang, target) else emptyList(),
                verses = verses.quotes(u.text, target, s.translation.bibleVersions[target]),
            )
            val translator = chooseTranslator(s, sourceLang, target)
            if (translator == null) {
                if (!partial) markFailed(u.id, TranslationErrorKind.CONFIG)
                return@launch
            }
            val ok = runWith(translator, request, work, u, partial)
            if (!ok && !partial) {
                // Una frase final no se queda sin traducir si hay modelos en el teléfono.
                val fallback = registry.offline?.takeIf { s.engines.offlineFallback && !translator.onDevice && it.isReadyFor(sourceLang, target) }
                if (fallback == null || !runWith(fallback, request, work, u, partial = false)) markFailed(u.id, _status.value.lastError)
            }
        }
    }

    private fun chooseTranslator(s: AppSettings, sourceLang: String?, target: String): Translator? {
        val offline = registry.offline
        val wantOffline = s.engines.translationProvider == TranslationProviderId.MLKIT ||
            (!connectivity.online.value && s.engines.offlineFallback)
        if (wantOffline && offline != null && offline.isReadyFor(sourceLang, target)) return offline
        return registry.resolveCloud(s.engines.translationProvider, config)
            ?: offline?.takeIf { it.isReadyFor(sourceLang, target) }
    }

    /** Corre una traducción y vuelca cada fragmento en pantalla. true si terminó bien. */
    private suspend fun runWith(translator: Translator, request: TranslationRequest, work: Work, u: Utterance, partial: Boolean): Boolean {
        var last = ""
        return try {
            translator.translate(request, config).collect { text ->
                last = text
                withContext(actor) {
                    if (!work.firstChunkRecorded) {
                        work.firstChunkRecorded = true
                        val ms = (System.nanoTime() - u.captureTimeNanos) / 1_000_000
                        latency.record(LatencyStage.TRANSLATION, ms)
                        upsert(u.id) { it?.copy(latencyMs = ms) }
                    }
                    // Una parcial vieja no pisa una traducción final ya en curso.
                    if (partial && works[u.id]?.finalJob != null) return@withContext
                    val display = work.stabilizer.onRevisionText(text)
                    upsert(u.id) { it?.copy(stable = display.stable, tentative = display.tentative, provider = translator.id) }
                }
            }
            withContext(actor) {
                if (partial) {
                    if (works[u.id]?.finalJob == null) {
                        val d = work.stabilizer.onRevisionDone(last)
                        upsert(u.id) { it?.copy(stable = d.stable, tentative = d.tentative) }
                    }
                } else {
                    val d = work.stabilizer.onFinal(last)
                    upsert(u.id) { it?.copy(stable = d.stable, tentative = "", final = true, failed = false, provider = translator.id) }
                    context.addLast(ContextPair(u.text, last))
                    while (context.size > MAX_CONTEXT) context.removeFirst()
                    _status.value = _status.value.copy(provider = translator.id, offline = translator.onDevice, lastError = null)
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: TranslationException) {
            Log.w(TAG, "${translator.id} ${if (partial) "partial" else "final"} failed: ${e.kind}")
            withContext(actor) { _status.value = _status.value.copy(lastError = e.kind) }
            false
        }
    }

    private suspend fun markFailed(id: Long, kind: TranslationErrorKind?) = withContext(actor) {
        upsert(id) { it?.copy(final = true, failed = true) }
        _status.value = _status.value.copy(lastError = kind)
    }

    /** Actualiza (o crea) la entrada [id] conservando el orden de las frases. */
    private fun upsert(id: Long, transform: (TranslatedUtterance?) -> TranslatedUtterance?) {
        val items = _state.value.items
        val index = items.indexOfLast { it.id == id }
        val updated = transform(if (index >= 0) items[index] else null) ?: return
        _state.value = TranslationState(
            if (index >= 0) items.toMutableList().also { it[index] = updated }
            else (items + updated).sortedBy { it.id },
        )
    }

    companion object {
        private const val TAG = "Translation"
        const val DEBOUNCE_MS = 120L
        const val MIN_NEW_WORDS = 2
        const val MAX_CONTEXT = 5
        const val MAX_WORKS = 64

        fun wordCount(text: String): Int {
            val t = text.trim()
            if (t.isEmpty()) return 0
            // Sin espacios (chino, japonés): cada 2 caracteres cuentan como una «palabra».
            return if (t.contains(' ')) t.split(Regex("""\s+""")).size else (t.length + 1) / 2
        }

        fun endsSentence(text: String): Boolean = text.trimEnd().lastOrNull()?.let { it in ".!?;:。！？" } == true
    }
}
