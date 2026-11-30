package com.faithbridge.v2.stt.engines

import com.faithbridge.v2.audio.AudioFrame
import com.faithbridge.v2.core.config.ApiKeys
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.net.Endpoint
import com.faithbridge.v2.net.ProviderEndpoints
import com.faithbridge.v2.stt.SpeechConfig
import com.faithbridge.v2.stt.SpeechEngine
import com.faithbridge.v2.stt.SpeechLanguages
import com.faithbridge.v2.stt.SpeechSession
import com.faithbridge.v2.stt.SpeechSessionListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** Deepgram Nova-3 / Nova-2 por streaming. Resultados parciales cada ~100–300 ms. */
@Singleton
class DeepgramEngine @Inject constructor(
    private val client: OkHttpClient,
    private val endpoints: ProviderEndpoints,
    private val apiKeys: ApiKeys,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) : SpeechEngine {

    override val id = SttProviderId.DEEPGRAM

    override fun supports(language: String) = SpeechLanguages.deepgram(language) != null

    override fun isUsable(config: SpeechConfig) = when (config.connectionMode) {
        ConnectionMode.PROXY -> BackendUrl.isValid(config.backendUrl)
        ConnectionMode.DIRECT -> apiKeys.hasDirectKey(id)
    }

    override fun createSession(config: SpeechConfig, listener: SpeechSessionListener): SpeechSession =
        DeepgramSession(client, endpoints, json, scope, config, listener)

    companion object {
        /** Parámetros de la conexión. Afinados para baja latencia con voz de sermón. */
        fun query(config: SpeechConfig): String {
            val choice = requireNotNull(SpeechLanguages.deepgram(config.language)) { "unsupported language" }
            val params = mutableListOf(
                "model" to choice.model,
                "language" to choice.language,
                "encoding" to "linear16",
                "sample_rate" to "16000",
                "channels" to "1",
                "interim_results" to "true",
                "punctuate" to "true",
                "smart_format" to "true",
                // Sin no_delay, smart_format retiene texto hasta 3 s para formatear números.
                "no_delay" to "true",
                "endpointing" to "300",
                "utterance_end_ms" to "1000",
                "vad_events" to "false",
            )
            // Keyterms (glosario) solo existen en Nova-3.
            if (choice.model == "nova-3") config.keyterms.take(MAX_KEYTERMS).forEach { params += "keyterm" to it }
            return params.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8").replace("+", "%20")}" }
        }

        private const val MAX_KEYTERMS = 50
    }
}

private class DeepgramSession(
    client: OkHttpClient,
    private val endpoints: ProviderEndpoints,
    json: Json,
    private val scope: CoroutineScope,
    private val config: SpeechConfig,
    listener: SpeechSessionListener,
) : WebSocketSpeechSession(client, listener) {

    private val assembler = DeepgramTranscriptAssembler(json, config.language.takeIf { it != Languages.AUTO })
    private var keepAlive: Job? = null

    @Volatile
    private var lastAudioAt = System.currentTimeMillis()

    override suspend fun endpoint(): Endpoint = endpoints.forProvider(
        SttProviderId.DEEPGRAM, config.connectionMode, config.backendUrl, DeepgramEngine.query(config), config.refreshCredentials,
    )

    override fun onOpened() {
        markReady()
        // Deepgram cierra a los 10 s sin audio; con la detección de voz los silencios no se envían.
        keepAlive = scope.launch {
            while (isActive) {
                delay(KEEPALIVE_CHECK_MS)
                if (System.currentTimeMillis() - lastAudioAt > KEEPALIVE_AFTER_MS) sendText(KEEPALIVE)
            }
        }
    }

    override fun onText(text: String) {
        assembler.onMessage(text)?.let(listener::onHypothesis)
    }

    override fun sendAudio(frame: AudioFrame) {
        lastAudioAt = System.currentTimeMillis()
        sendBytes(frame.toLittleEndianBytes())
    }

    override fun endOfSpeech() {
        sendText(FINALIZE)
    }

    override fun beforeClose() {
        keepAlive?.cancel()
        sendText(CLOSE_STREAM)
    }

    private companion object {
        const val KEEPALIVE = """{"type":"KeepAlive"}"""
        const val FINALIZE = """{"type":"Finalize"}"""
        const val CLOSE_STREAM = """{"type":"CloseStream"}"""
        const val KEEPALIVE_CHECK_MS = 1_000L
        const val KEEPALIVE_AFTER_MS = 4_000L
    }
}
