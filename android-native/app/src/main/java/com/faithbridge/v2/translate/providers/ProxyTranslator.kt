package com.faithbridge.v2.translate.providers

import android.util.Log
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.net.DeviceRegistrationException
import com.faithbridge.v2.net.DeviceTokenProvider
import com.faithbridge.v2.translate.TranslationErrorKind
import com.faithbridge.v2.translate.TranslationException
import com.faithbridge.v2.translate.TranslationRequest
import com.faithbridge.v2.translate.Translator
import com.faithbridge.v2.translate.TranslatorConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Traducción a través del servidor Faith Bridge (sin claves en el teléfono).
 * Un solo WebSocket (/v2/translate) abierto durante la sesión; las peticiones se
 * multiplexan por id y una parcial que ya no sirve se cancela en el servidor.
 */
@Singleton
class ProxyTranslator @Inject constructor(
    private val client: OkHttpClient,
    private val tokens: DeviceTokenProvider,
    private val json: Json,
) {
    private sealed interface Event {
        data class Delta(val text: String) : Event
        data class Done(val text: String) : Event
        data class Failed(val kind: TranslationErrorKind, val code: String) : Event
    }

    private val mutex = Mutex()

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var socketBase: String? = null
    private val pending = ConcurrentHashMap<String, Channel<Event>>()

    private val providers = TranslationProviderId.entries.filter { !it.onDevice }.associateWith { ProviderTranslator(it) }

    fun forProvider(id: TranslationProviderId): Translator = providers.getValue(id)

    private inner class ProviderTranslator(override val id: TranslationProviderId) : Translator {
        override fun supports(source: String?, target: String) = true

        override fun isUsable(config: TranslatorConfig) =
            config.connectionMode == ConnectionMode.PROXY && BackendUrl.isValid(config.backendUrl)

        override fun translate(request: TranslationRequest, config: TranslatorConfig): Flow<String> = flow {
            val ws = try {
                ensureSocket(config.backendUrl, refresh = false)
            } catch (e: TranslationException) {
                if (e.kind != TranslationErrorKind.AUTH) throw e
                ensureSocket(config.backendUrl, refresh = true)
            }
            val channel = Channel<Event>(Channel.UNLIMITED)
            pending[request.id] = channel
            var finished = false
            try {
                if (!ws.send(message(id, request))) throw TranslationException(TranslationErrorKind.NETWORK, "send failed")
                val sb = StringBuilder()
                for (event in channel) {
                    when (event) {
                        is Event.Delta -> {
                            sb.append(event.text)
                            emit(sb.toString())
                        }
                        is Event.Done -> {
                            finished = true
                            emit(event.text)
                            return@flow
                        }
                        is Event.Failed -> {
                            finished = true
                            throw TranslationException(event.kind, event.code)
                        }
                    }
                }
            } finally {
                pending.remove(request.id)
                if (!finished) socket?.send("""{"type":"cancel","id":${jsonString(request.id)}}""")
            }
        }
    }

    private fun jsonString(s: String) = kotlinx.serialization.json.JsonPrimitive(s).toString()

    private fun message(provider: TranslationProviderId, r: TranslationRequest): String = buildJsonObject {
        put("type", "translate")
        put("id", r.id)
        put("provider", when (provider) {
            TranslationProviderId.CLAUDE -> "claude"
            TranslationProviderId.GEMINI -> "gemini"
            TranslationProviderId.OPENAI -> "openai"
            TranslationProviderId.MLKIT -> error("on-device")
        })
        r.source?.let { put("source", it) }
        put("target", r.target)
        r.sourceName?.let { put("sourceName", it) }
        r.targetName?.let { put("targetName", it) }
        put("text", r.text)
        put("partial", r.partial)
        putJsonArray("context") { r.context.forEach { c -> addJsonObject { put("source", c.source); put("target", c.target) } } }
        putJsonArray("glossary") { r.glossary.forEach { g -> addJsonObject { put("source", g.source); put("target", g.target) } } }
        putJsonArray("verses") { r.verses.forEach { v -> addJsonObject { put("reference", v.reference); put("version", v.version); put("text", v.text) } } }
    }.toString()

    private suspend fun ensureSocket(backendUrl: String, refresh: Boolean): WebSocket = mutex.withLock {
        val base = BackendUrl.webSocketBase(backendUrl) ?: throw TranslationException(TranslationErrorKind.CONFIG, "invalid backend url")
        socket?.let { if (!refresh && socketBase == base) return@withLock it }
        socket?.close(1000, null)
        socket = null
        val token = try {
            tokens.token(backendUrl, forceRefresh = refresh)
        } catch (e: DeviceRegistrationException) {
            throw TranslationException(TranslationErrorKind.CONFIG, "device registration: ${e.error}")
        }
        val opened = CompletableDeferred<WebSocket>()
        val request = Request.Builder().url("$base/v2/translate").header("Authorization", "Bearer $token").build()
        val ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) = dispatch(text)

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                drop(webSocket)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val kind = response?.code?.let { httpKind(it, runCatching { response.peekBody(256).string() }.getOrDefault("")) }
                    ?: TranslationErrorKind.NETWORK
                if (!opened.isCompleted) opened.completeExceptionally(TranslationException(kind, "connect failed"))
                drop(webSocket)
            }
        })
        try {
            withTimeout(CONNECT_TIMEOUT_MS) { opened.await() }
        } catch (e: TimeoutCancellationException) {
            ws.cancel()
            throw TranslationException(TranslationErrorKind.NETWORK, "connect timeout")
        }
        socket = ws
        socketBase = base
        ws
    }

    private fun drop(ws: WebSocket) {
        if (socket === ws) {
            socket = null
            Log.w(TAG, "translation socket closed")
        }
        // Las peticiones en curso fallan; el controlador decide si reintentar.
        pending.values.forEach { it.trySend(Event.Failed(TranslationErrorKind.NETWORK, "socket closed")) }
    }

    private fun dispatch(text: String) {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return
        val channel = pending[id] ?: return
        val value = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "delta" -> channel.trySend(Event.Delta(value))
            "done" -> channel.trySend(Event.Done(value))
            "error" -> {
                val code = obj["code"]?.jsonPrimitive?.contentOrNull ?: "error"
                channel.trySend(Event.Failed(kindOf(code), code))
            }
        }
    }

    private fun kindOf(code: String) = when (code) {
        "quota_exhausted" -> TranslationErrorKind.QUOTA
        "daily_budget_reached", "service_paused" -> TranslationErrorKind.SERVICE_UNAVAILABLE
        "refused" -> TranslationErrorKind.REFUSED
        "invalid_output" -> TranslationErrorKind.INVALID_OUTPUT
        "provider_unavailable", "bad_request" -> TranslationErrorKind.CONFIG
        else -> TranslationErrorKind.NETWORK
    }

    fun close() {
        socket?.close(1000, null)
        socket = null
    }

    private companion object {
        const val TAG = "ProxyTranslator"
        const val CONNECT_TIMEOUT_MS = 8_000L
    }
}
