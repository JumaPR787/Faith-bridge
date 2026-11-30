package com.faithbridge.v2.stt.engines

import com.faithbridge.v2.audio.AudioFrame
import com.faithbridge.v2.core.config.ApiKeys
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.net.Endpoint
import com.faithbridge.v2.net.ProviderEndpoints
import com.faithbridge.v2.stt.SpeechConfig
import com.faithbridge.v2.stt.SpeechEngine
import com.faithbridge.v2.stt.SpeechLanguages
import com.faithbridge.v2.stt.SpeechSession
import com.faithbridge.v2.stt.SpeechSessionListener
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OpenAI Realtime en modo transcripción (gpt-4o-transcribe). El texto llega al hacer
 * «commit» de cada trozo de audio, así que se hace commit al final de cada frase y cada
 * [COMMIT_EVERY_MS] mientras la persona sigue hablando. Sus parciales son por eso más
 * espaciados que los de Deepgram, pero cubre idiomas que Deepgram no tiene (criollo haitiano).
 */
@Singleton
class OpenAiRealtimeEngine @Inject constructor(
    private val client: OkHttpClient,
    private val endpoints: ProviderEndpoints,
    private val apiKeys: ApiKeys,
    private val json: Json,
) : SpeechEngine {

    override val id = SttProviderId.OPENAI_REALTIME

    override fun supports(language: String) = SpeechLanguages.openAiSupports(language)

    override fun isUsable(config: SpeechConfig) = when (config.connectionMode) {
        ConnectionMode.PROXY -> BackendUrl.isValid(config.backendUrl)
        ConnectionMode.DIRECT -> apiKeys.hasDirectKey(id)
    }

    override fun createSession(config: SpeechConfig, listener: SpeechSessionListener): SpeechSession =
        OpenAiSession(client, endpoints, json, config, listener)

    companion object {
        const val MODEL = "gpt-4o-transcribe"
        const val COMMIT_EVERY_MS = 2_500
        const val MIN_COMMIT_MS = 120
        const val SAMPLE_RATE = 24_000

        fun sessionUpdate(config: SpeechConfig): String = buildJsonObject {
            put("type", "session.update")
            putJsonObject("session") {
                put("type", "transcription")
                putJsonObject("audio") {
                    putJsonObject("input") {
                        putJsonObject("format") {
                            put("type", "audio/pcm")
                            put("rate", SAMPLE_RATE)
                        }
                        putJsonObject("noise_reduction") { put("type", if (config.farField) "far_field" else "near_field") }
                        putJsonObject("transcription") {
                            put("model", MODEL)
                            SpeechLanguages.openAi(config.language)?.let { put("language", it) }
                            if (config.keyterms.isNotEmpty()) {
                                put("prompt", "Vocabulario: " + config.keyterms.take(40).joinToString(", "))
                            }
                        }
                        // La detección de voz de la app decide cuándo termina cada frase.
                        put("turn_detection", JsonNull)
                    }
                }
            }
        }.toString()
    }
}

private class OpenAiSession(
    client: OkHttpClient,
    private val endpoints: ProviderEndpoints,
    json: Json,
    private val config: SpeechConfig,
    listener: SpeechSessionListener,
) : WebSocketSpeechSession(client, listener) {

    private val assembler = OpenAiTranscriptAssembler(json, SpeechLanguages.openAi(config.language))
    private val resampler = Resampler16To24()
    private val encoder = Base64.getEncoder()
    private var streamMs = 0L
    private var sinceCommitMs = 0

    override suspend fun endpoint(): Endpoint = endpoints.forProvider(
        SttProviderId.OPENAI_REALTIME, config.connectionMode, config.backendUrl, "", config.refreshCredentials,
    )

    override fun onOpened() {
        sendText(OpenAiRealtimeEngine.sessionUpdate(config))
        markReady()
    }

    override fun onText(text: String) {
        assembler.onMessage(text)?.let(listener::onHypothesis)
    }

    @Synchronized
    override fun sendAudio(frame: AudioFrame) {
        val pcm24 = resampler.process(frame.pcm)
        val bytes = ByteArray(pcm24.size * 2)
        for (i in pcm24.indices) {
            val v = pcm24[i].toInt()
            bytes[2 * i] = (v and 0xFF).toByte()
            bytes[2 * i + 1] = ((v shr 8) and 0xFF).toByte()
        }
        sendText("""{"type":"input_audio_buffer.append","audio":"${encoder.encodeToString(bytes)}"}""")
        streamMs += frame.durationMs
        sinceCommitMs += frame.durationMs
        if (sinceCommitMs >= OpenAiRealtimeEngine.COMMIT_EVERY_MS) commit()
    }

    @Synchronized
    override fun endOfSpeech() {
        val committed = commit()
        assembler.onEndOfSpeech(committed)?.let(listener::onHypothesis)
    }

    private fun commit(): Boolean {
        if (sinceCommitMs < OpenAiRealtimeEngine.MIN_COMMIT_MS) return false
        assembler.onCommitSent(streamMs)
        sendText(COMMIT)
        sinceCommitMs = 0
        return true
    }

    private companion object {
        const val COMMIT = """{"type":"input_audio_buffer.commit"}"""
    }
}
