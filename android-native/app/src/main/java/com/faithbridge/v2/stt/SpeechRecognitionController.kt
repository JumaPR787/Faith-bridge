package com.faithbridge.v2.stt

import android.util.Log
import com.faithbridge.v2.audio.AudioEventSource
import com.faithbridge.v2.audio.AudioEvent
import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.metrics.LatencyTracker
import com.faithbridge.v2.metrics.StreamTimeline
import com.faithbridge.v2.net.NetworkState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/** Una frase reconocida. Mientras no es [final], su texto puede cambiar. */
data class Utterance(
    val id: Long,
    val text: String,
    val language: String?,
    val final: Boolean,
    /** Momento de captura del audio más reciente que cubre el texto (para latencias posteriores). */
    val captureTimeNanos: Long,
    val sttLatencyMs: Long?,
)

data class TranscriptState(val finals: List<Utterance> = emptyList(), val partial: Utterance? = null)

enum class SttPhase { IDLE, CONNECTING, LIVE, RECONNECTING, OFFLINE, FAILED }

data class SttStatus(
    val phase: SttPhase = SttPhase.IDLE,
    val engine: SttProviderId? = null,
    /** Se pidió este motor, pero no admite el idioma o no está disponible. */
    val requested: SttProviderId? = null,
    val error: SpeechErrorKind? = null,
    val detectedLanguage: String? = null,
)

/**
 * Orquesta la transcripción de una sesión:
 * - Mantiene una sola conexión abierta toda la sesión y le pasa el audio de la captura.
 * - Si la red cae, guarda hasta [MAX_BACKLOG_MS] de voz, reconecta con espera creciente y
 *   reenvía lo guardado: no se pierden palabras ni la sesión.
 * - Con «modo sin internet» activo, pasa a Vosk al perder la red y vuelve a la nube cuando
 *   regresa, en una pausa entre frases.
 * - Publica la transcripción (frases finales + parcial) y el estado de conexión.
 * Todo el estado vive en un único hilo lógico ([actor]): no hay carreras entre el audio,
 * los resultados y las reconexiones.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SpeechRecognitionController @Inject constructor(
    private val audio: AudioEventSource,
    private val registry: SpeechEngineRegistry,
    private val connectivity: NetworkState,
    private val latency: LatencyTracker,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val actor = Dispatchers.Default.limitedParallelism(1)

    /** Tiempos de reconexión (las pruebas los acortan). */
    internal var baseBackoffMs = 250L
    internal var maxBackoffMs = 5_000L
    internal var probeIntervalMs = 5_000L

    private val _transcript = MutableStateFlow(TranscriptState())
    val transcript: StateFlow<TranscriptState> = _transcript.asStateFlow()

    private val _updates = MutableSharedFlow<Utterance>(extraBufferCapacity = 256)

    /** Cada parcial y cada final, en orden: la traducción se suscribe aquí. */
    val updates: SharedFlow<Utterance> = _updates.asSharedFlow()

    private val _status = MutableStateFlow(SttStatus())
    val status: StateFlow<SttStatus> = _status.asStateFlow()

    // ── Estado confinado al actor ──
    private var audioJob: Job? = null
    private var reconnectJob: Job? = null
    private var probeJob: Job? = null
    private var config: SpeechConfig? = null
    private var preferred: SttProviderId = SttProviderId.DEEPGRAM
    private var offlineFallback = true
    private var session: SpeechSession? = null
    private var sessionEngine: SpeechEngine? = null
    private var cloudEngine: SpeechEngine? = null
    private var sessionToken = 0
    private var timeline = StreamTimeline()
    private val backlog = ArrayDeque<AudioEvent>()
    private var backlogMs = 0
    private var inSpeech = false
    private var nextUtteranceId = 1L
    private var reconnectAttempt = 0
    private var authRefreshed = false
    private val failedEngines = mutableSetOf<SttProviderId>()
    private var pendingCloudSwap: Triple<SpeechSession, SpeechEngine, SessionTag>? = null

    /** Empieza una sesión nueva (borra la transcripción anterior). */
    fun start(settings: AppSettings, keyterms: List<String> = emptyList()) {
        appScope.launch(actor) { startInternal(settings, keyterms, resetTranscript = true) }
    }

    /** Cambia idioma o motor sin borrar lo ya transcrito. */
    fun reconfigure(settings: AppSettings, keyterms: List<String> = emptyList()) {
        appScope.launch(actor) {
            if (audioJob != null) startInternal(settings, keyterms, resetTranscript = false)
        }
    }

    fun stop() {
        appScope.launch(actor) { stopInternal() }
    }

    private suspend fun startInternal(settings: AppSettings, keyterms: List<String>, resetTranscript: Boolean) {
        stopInternal()
        _status.value = SttStatus()
        if (resetTranscript) {
            _transcript.value = TranscriptState()
            nextUtteranceId = 1L
            latency.reset()
        }
        val cfg = SpeechConfig(
            language = settings.languages.source,
            connectionMode = settings.engines.connectionMode,
            backendUrl = settings.engines.backendUrl,
            keyterms = keyterms,
            farField = settings.audio.distanceMode,
        )
        config = cfg
        preferred = settings.engines.sttProvider
        offlineFallback = settings.engines.offlineFallback
        failedEngines.clear()
        reconnectAttempt = 0
        authRefreshed = false

        audioJob = appScope.launch(actor) { audio.events.collect { onAudio(it) } }

        val engine = if (preferred == SttProviderId.VOSK) {
            registry.offlineFor(cfg)
        } else {
            registry.resolveCloud(preferred, cfg) ?: registry.offlineFor(cfg).takeIf { offlineFallback }
        }
        if (engine == null) {
            val error = if (registry.cloud.none { it.supports(cfg.language) }) SpeechErrorKind.UNSUPPORTED_LANGUAGE else SpeechErrorKind.CONFIG
            _status.value = SttStatus(SttPhase.FAILED, requested = preferred, error = error)
            return
        }
        if (!engine.onDevice) cloudEngine = engine
        connect(engine, cfg)
    }

    private fun stopInternal() {
        audioJob?.cancel()
        audioJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        probeJob?.cancel()
        probeJob = null
        pendingCloudSwap?.first?.close()
        pendingCloudSwap = null
        sessionToken++
        session?.close()
        session = null
        sessionEngine = null
        cloudEngine = null
        backlog.clear()
        backlogMs = 0
        inSpeech = false
        promotePartial()
        if (_status.value.phase != SttPhase.FAILED) _status.value = SttStatus()
    }

    // ── Audio ────────────────────────────────────────────────────────────────

    private fun onAudio(event: AudioEvent) {
        when (event) {
            is AudioEvent.SpeechStarted -> inSpeech = true
            is AudioEvent.Frame -> {
                val s = session
                if (s != null) {
                    timeline.record(event.frame.durationMs, event.frame.captureTimeNanos)
                    s.sendAudio(event.frame)
                } else {
                    enqueue(event, event.frame.durationMs)
                }
            }
            is AudioEvent.SpeechEnded -> {
                inSpeech = false
                val s = session
                if (s != null) s.endOfSpeech() else enqueue(event, 0)
                pendingCloudSwap?.let { (cloud, engine, tag) ->
                    pendingCloudSwap = null
                    adopt(cloud, engine, tag)
                }
            }
        }
    }

    private fun enqueue(event: AudioEvent, ms: Int) {
        backlog.addLast(event)
        backlogMs += ms
        while (backlogMs > MAX_BACKLOG_MS && backlog.isNotEmpty()) {
            val dropped = backlog.removeFirst()
            if (dropped is AudioEvent.Frame) backlogMs -= dropped.frame.durationMs
        }
    }

    // ── Conexión ─────────────────────────────────────────────────────────────

    private suspend fun connect(engine: SpeechEngine, cfg: SpeechConfig) {
        val reconnecting = reconnectAttempt > 0
        _status.value = _status.value.copy(
            phase = if (reconnecting) SttPhase.RECONNECTING else SttPhase.CONNECTING,
            engine = engine.id,
            requested = preferred.takeIf { it != engine.id },
            error = null,
        )
        val tag = SessionTag()
        val token = ++sessionToken
        tag.token = token
        val s = engine.createSession(cfg, listenerFor(tag))
        try {
            s.connect()
        } catch (e: CancellationException) {
            s.close()
            throw e
        } catch (e: Exception) {
            s.close()
            if (token == sessionToken) onSessionError(engine, cfg, asSpeechException(e))
            return
        }
        if (token != sessionToken) {
            s.close()
            return
        }
        adopt(s, engine, tag)
    }

    /** Pone en uso una conexión abierta y le envía el audio guardado mientras no había conexión. */
    private fun adopt(s: SpeechSession, engine: SpeechEngine, tag: SessionTag) {
        // Los resultados de la conexión anterior se ignoran a partir de aquí.
        if (tag.token != sessionToken) tag.token = ++sessionToken
        if (session != null && session !== s) {
            session?.endOfSpeech()
            session?.close()
        }
        promotePartial()
        session = s
        sessionEngine = engine
        if (!engine.onDevice) {
            cloudEngine = engine
            probeJob?.cancel()
            probeJob = null
        }
        timeline = StreamTimeline()
        reconnectAttempt = 0
        authRefreshed = false
        _status.value = _status.value.copy(
            phase = if (engine.onDevice) SttPhase.OFFLINE else SttPhase.LIVE,
            engine = engine.id,
            requested = preferred.takeIf { it != engine.id },
            error = null,
        )
        while (backlog.isNotEmpty()) {
            when (val e = backlog.removeFirst()) {
                is AudioEvent.Frame -> {
                    timeline.record(e.frame.durationMs, e.frame.captureTimeNanos)
                    s.sendAudio(e.frame)
                }
                is AudioEvent.SpeechEnded -> s.endOfSpeech()
                is AudioEvent.SpeechStarted -> Unit
            }
        }
        backlogMs = 0
    }

    /** Identifica a qué conexión pertenece un resultado; se fija al ponerla en uso. */
    private class SessionTag {
        @Volatile
        var token: Int = -1
    }

    private fun listenerFor(tag: SessionTag) = object : SpeechSessionListener {
        override fun onHypothesis(hypothesis: Hypothesis) {
            appScope.launch(actor) { if (tag.token == sessionToken) onHypothesisInternal(hypothesis) }
        }

        override fun onFailure(error: SpeechException) {
            appScope.launch(actor) {
                if (tag.token != sessionToken) return@launch
                val engine = sessionEngine ?: return@launch
                session?.close()
                session = null
                onSessionError(engine, config ?: return@launch, error)
            }
        }
    }

    private fun onSessionError(engine: SpeechEngine, cfg: SpeechConfig, error: SpeechException) {
        Log.w(TAG, "${engine.id} error ${error.kind}: ${error.message}")
        promotePartial()
        when {
            error.kind == SpeechErrorKind.AUTH && !authRefreshed -> {
                authRefreshed = true
                reconnectJob = appScope.launch(actor) { connect(engine, cfg.copy(refreshCredentials = true)) }
            }
            error.kind == SpeechErrorKind.NETWORK -> scheduleReconnect(engine, cfg)
            engine.onDevice -> fail(error.kind)
            error.kind == SpeechErrorKind.CONFIG || error.kind == SpeechErrorKind.UNSUPPORTED_LANGUAGE -> {
                // Este motor no sirve (p. ej. el servidor no lo tiene): probar otro.
                failedEngines += engine.id
                val next = registry.resolveCloud(preferred, cfg, failedEngines)
                if (next != null) {
                    cloudEngine = next
                    reconnectJob = appScope.launch(actor) { connect(next, cfg) }
                } else if (!goOffline(cfg)) {
                    fail(error.kind)
                }
            }
            // Cuota, presupuesto o token rechazado otra vez: la nube no está disponible hoy.
            else -> if (!goOffline(cfg)) fail(error.kind)
        }
    }

    private fun scheduleReconnect(engine: SpeechEngine, cfg: SpeechConfig) {
        reconnectAttempt++
        _status.value = _status.value.copy(phase = SttPhase.RECONNECTING, error = SpeechErrorKind.NETWORK)
        val offlineNow = !connectivity.online.value
        if (!engine.onDevice && offlineFallback && (offlineNow || reconnectAttempt >= OFFLINE_AFTER_ATTEMPTS) && goOffline(cfg)) return
        val wait = min(baseBackoffMs shl (reconnectAttempt - 1).coerceAtMost(5), maxBackoffMs)
        reconnectJob = appScope.launch(actor) {
            if (offlineNow) {
                // Sin red no tiene sentido reintentar: se espera a que vuelva (o al plazo).
                withTimeoutOrNull(maxBackoffMs) { connectivity.online.first { it } }
            } else {
                delay(wait)
            }
            connect(engine, cfg)
        }
    }

    /** Pasa a Vosk si hay modelo; mientras, intenta volver a la nube cada pocos segundos. */
    private fun goOffline(cfg: SpeechConfig): Boolean {
        if (!offlineFallback) return false
        val vosk = registry.offlineFor(cfg) ?: return false
        reconnectJob = appScope.launch(actor) {
            connect(vosk, cfg)
            startCloudProbe(cfg)
        }
        return true
    }

    private fun startCloudProbe(cfg: SpeechConfig) {
        val cloud = cloudEngine ?: registry.resolveCloud(preferred, cfg, failedEngines) ?: return
        probeJob?.cancel()
        probeJob = appScope.launch(actor) {
            while (true) {
                connectivity.online.first { it }
                delay(probeIntervalMs)
                val tag = SessionTag()
                val probe = cloud.createSession(cfg, listenerFor(tag))
                val ok = try {
                    probe.connect()
                    true
                } catch (e: CancellationException) {
                    probe.close()
                    throw e
                } catch (_: Exception) {
                    probe.close()
                    false
                }
                if (!ok) continue
                // Se cambia en una pausa entre frases para no partir una frase en dos motores.
                if (inSpeech) pendingCloudSwap = Triple(probe, cloud, tag) else adopt(probe, cloud, tag)
                return@launch
            }
        }
    }

    private fun fail(kind: SpeechErrorKind) {
        session?.close()
        session = null
        _status.value = _status.value.copy(phase = SttPhase.FAILED, error = kind)
    }

    // ── Resultados ───────────────────────────────────────────────────────────

    private fun onHypothesisInternal(h: Hypothesis) {
        val captureNanos = timeline.captureTimeAt(h.audioEndMs ?: timeline.totalMs) ?: timeline.lastCaptureNanos
        val latencyMs = if (captureNanos > 0) (System.nanoTime() - captureNanos) / 1_000_000 else null
        latencyMs?.let { latency.record(LatencyStage.STT, it) }
        h.language?.let { if (it != _status.value.detectedLanguage) _status.value = _status.value.copy(detectedLanguage = it) }

        val current = _transcript.value
        val id = current.partial?.id ?: nextUtteranceId
        val utterance = Utterance(id, h.text, h.language, h.isFinal, captureNanos, latencyMs)
        _transcript.value = if (h.isFinal) {
            nextUtteranceId = id + 1
            current.copy(finals = current.finals + utterance, partial = null)
        } else {
            current.copy(partial = utterance)
        }
        _updates.tryEmit(utterance)
    }

    /** Si una conexión se corta a mitad de frase, lo ya reconocido queda como frase final. */
    private fun promotePartial() {
        val current = _transcript.value
        val partial = current.partial ?: return
        val final = partial.copy(final = true)
        nextUtteranceId = partial.id + 1
        _transcript.value = current.copy(finals = current.finals + final, partial = null)
        _updates.tryEmit(final)
    }

    private fun asSpeechException(e: Exception): SpeechException =
        e as? SpeechException ?: SpeechException(SpeechErrorKind.NETWORK, e.javaClass.simpleName, e)

    private companion object {
        const val TAG = "SpeechController"
        const val MAX_BACKLOG_MS = 15_000
        const val OFFLINE_AFTER_ATTEMPTS = 3
    }
}
