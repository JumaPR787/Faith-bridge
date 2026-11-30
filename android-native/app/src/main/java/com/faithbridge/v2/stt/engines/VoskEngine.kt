package com.faithbridge.v2.stt.engines

import com.faithbridge.v2.audio.AudioFrame
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.stt.Hypothesis
import com.faithbridge.v2.stt.SpeechConfig
import com.faithbridge.v2.stt.SpeechEngine
import com.faithbridge.v2.stt.SpeechErrorKind
import com.faithbridge.v2.stt.SpeechException
import com.faithbridge.v2.stt.SpeechSession
import com.faithbridge.v2.stt.SpeechSessionListener
import com.faithbridge.v2.stt.offline.VoskModelManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Recognizer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Reconocimiento en el dispositivo con Vosk: funciona sin internet, con menos precisión. */
@Singleton
class VoskEngine @Inject constructor(
    private val models: VoskModelManager,
    private val json: Json,
) : SpeechEngine {

    override val id = SttProviderId.VOSK

    override fun supports(language: String) = language != Languages.AUTO && models.infoFor(language) != null

    override fun isUsable(config: SpeechConfig) = models.isReady(config.language)

    override fun createSession(config: SpeechConfig, listener: SpeechSessionListener): SpeechSession =
        VoskSession(models, json, config, listener)
}

private class VoskSession(
    private val models: VoskModelManager,
    private val json: Json,
    private val config: SpeechConfig,
    private val listener: SpeechSessionListener,
) : SpeechSession {

    /** Vosk no es seguro entre hilos: todo pasa por un único hilo propio. */
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "fb-vosk").apply { priority = Thread.NORM_PRIORITY + 1 } }
    private var recognizer: Recognizer? = null
    private var streamMs = 0L
    private var lastPartial = ""

    @Volatile
    private var closed = false

    override suspend fun connect() {
        val model = try {
            models.load(config.language)
        } catch (e: Exception) {
            throw SpeechException(SpeechErrorKind.CONFIG, "vosk model unavailable", e)
        }
        recognizer = Recognizer(model, 16_000f).apply { setWords(false) }
    }

    override fun sendAudio(frame: AudioFrame) {
        if (closed) return
        executor.execute {
            val rec = recognizer ?: return@execute
            streamMs += frame.durationMs
            if (rec.acceptWaveForm(frame.pcm, frame.pcm.size)) {
                emitFinal(rec.result)
            } else {
                val partial = field(rec.partialResult, "partial")
                if (partial.isNotEmpty() && partial != lastPartial) {
                    lastPartial = partial
                    listener.onHypothesis(Hypothesis(partial, isFinal = false, language = config.language, audioEndMs = streamMs))
                }
            }
        }
    }

    override fun endOfSpeech() {
        if (closed) return
        executor.execute { recognizer?.let { emitFinal(it.finalResult) } }
    }

    private fun emitFinal(resultJson: String) {
        lastPartial = ""
        val text = field(resultJson, "text")
        if (text.isNotEmpty()) listener.onHypothesis(Hypothesis(text, isFinal = true, language = config.language, audioEndMs = streamMs))
    }

    private fun field(raw: String, key: String): String =
        runCatching { json.parseToJsonElement(raw).jsonObject[key]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()

    override fun close() {
        if (closed) return
        closed = true
        executor.execute {
            recognizer?.close()
            recognizer = null
        }
        executor.shutdown()
        executor.awaitTermination(500, TimeUnit.MILLISECONDS)
    }
}
