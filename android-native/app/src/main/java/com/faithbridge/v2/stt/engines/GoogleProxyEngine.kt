package com.faithbridge.v2.stt.engines

import com.faithbridge.v2.audio.AudioFrame
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.domain.model.ConnectionMode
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
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** Google Cloud Speech-to-Text v2 a través del servidor (que habla gRPC con Google). */
@Singleton
class GoogleProxyEngine @Inject constructor(
    private val client: OkHttpClient,
    private val endpoints: ProviderEndpoints,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) : SpeechEngine {

    override val id = SttProviderId.GOOGLE_V2

    override fun supports(language: String) = SpeechLanguages.google(language) != null

    override fun isUsable(config: SpeechConfig) =
        config.connectionMode == ConnectionMode.PROXY && BackendUrl.isValid(config.backendUrl)

    override fun createSession(config: SpeechConfig, listener: SpeechSessionListener): SpeechSession =
        GoogleSession(client, endpoints, json, scope, config, listener)
}

private class GoogleSession(
    client: OkHttpClient,
    private val endpoints: ProviderEndpoints,
    json: Json,
    private val scope: CoroutineScope,
    private val config: SpeechConfig,
    listener: SpeechSessionListener,
) : WebSocketSpeechSession(client, listener) {

    private val languageCode = requireNotNull(SpeechLanguages.google(config.language)) { "unsupported language" }
    private val assembler = GoogleTranscriptAssembler(json, languageCode)
    private var finalizeTimeout: Job? = null

    override suspend fun endpoint(): Endpoint = endpoints.forProvider(
        SttProviderId.GOOGLE_V2, config.connectionMode, config.backendUrl,
        "language=" + URLEncoder.encode(languageCode, "UTF-8"), config.refreshCredentials,
    )

    // Se queda listo al recibir {"type":"ready"} del servidor.
    override fun onOpened() = Unit

    override fun onText(text: String) {
        if (assembler.isReady(text)) {
            markReady()
            return
        }
        assembler.onMessage(text)?.let {
            if (it.isFinal) finalizeTimeout?.cancel()
            listener.onHypothesis(it)
        }
    }

    override fun sendAudio(frame: AudioFrame) {
        sendBytes(frame.toLittleEndianBytes())
    }

    override fun endOfSpeech() {
        assembler.onFinalizeSent()
        sendText(FINALIZE)
        finalizeTimeout?.cancel()
        finalizeTimeout = scope.launch {
            delay(FINALIZE_TIMEOUT_MS)
            assembler.flushIfFinalizing()?.let(listener::onHypothesis)
        }
    }

    override fun beforeClose() {
        finalizeTimeout?.cancel()
        sendText(CLOSE)
    }

    private companion object {
        const val FINALIZE = """{"type":"finalize"}"""
        const val CLOSE = """{"type":"close"}"""
        const val FINALIZE_TIMEOUT_MS = 1_500L
    }
}
