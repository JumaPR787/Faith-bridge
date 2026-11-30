package com.faithbridge.v2.stt.engines

import android.util.Log
import com.faithbridge.v2.net.Endpoint
import com.faithbridge.v2.stt.SpeechErrorKind
import com.faithbridge.v2.stt.SpeechException
import com.faithbridge.v2.stt.SpeechSession
import com.faithbridge.v2.stt.SpeechSessionListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

/**
 * Base para motores por WebSocket (Deepgram, OpenAI, Google vía servidor).
 * Traduce los cierres y errores HTTP a [SpeechErrorKind] para que el controlador sepa si
 * reconectar, renovar el token, cambiar de motor o detenerse.
 */
abstract class WebSocketSpeechSession(
    private val client: OkHttpClient,
    protected val listener: SpeechSessionListener,
) : SpeechSession {

    @Volatile
    private var socket: WebSocket? = null
    private val ready = CompletableDeferred<Unit>()

    @Volatile
    private var closedByClient = false

    @Volatile
    private var lastServerError: String? = null

    /** Dónde conectarse (puede pedir el token del dispositivo). */
    protected abstract suspend fun endpoint(): Endpoint

    /** Mensaje de texto del proveedor (en el hilo lector de OkHttp). */
    protected abstract fun onText(text: String)

    /** Al abrirse la conexión. Por defecto queda lista de inmediato. */
    protected open fun onOpened() = markReady()

    /** Antes de cerrar a pedido del cliente (p. ej. CloseStream de Deepgram). */
    protected open fun beforeClose() = Unit

    protected fun markReady() {
        ready.complete(Unit)
    }

    protected fun sendText(text: String): Boolean = socket?.send(text) == true

    protected fun sendBytes(bytes: ByteArray): Boolean = socket?.send(bytes.toByteString()) == true

    override suspend fun connect() {
        val endpoint = endpoint()
        val request = Request.Builder().url(endpoint.url).apply {
            endpoint.headers.forEach { (k, v) -> header(k, v) }
        }.build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = onOpened()

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("\"fb_error\"")) {
                    lastServerError = FB_ERROR_CODE.find(text)?.groupValues?.get(1)
                    return
                }
                onText(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = Unit

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (!closedByClient) fail(fromCloseCode(code, reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (closedByClient) return
                fail(fromFailure(t, response))
            }
        })
        try {
            withTimeout(CONNECT_TIMEOUT_MS) { ready.await() }
        } catch (e: TimeoutCancellationException) {
            socket?.cancel()
            throw SpeechException(SpeechErrorKind.NETWORK, "connect timeout")
        }
    }

    private fun fail(error: SpeechException) {
        if (!ready.isCompleted) {
            ready.completeExceptionally(error)
        } else {
            Log.w(TAG, "${javaClass.simpleName} lost: ${error.kind} ${error.message}")
            listener.onFailure(error)
        }
    }

    override fun close() {
        if (closedByClient) return
        closedByClient = true
        runCatching { beforeClose() }
        socket?.close(1000, null)
        socket = null
    }

    private fun fromCloseCode(code: Int, reason: String): SpeechException {
        val serverCode = lastServerError ?: reason
        val kind = when {
            code == CLOSE_QUOTA || serverCode == "quota_exhausted" -> SpeechErrorKind.QUOTA
            code == CLOSE_BUDGET || serverCode == "daily_budget_reached" -> SpeechErrorKind.SERVICE_UNAVAILABLE
            code == 1008 || code == 1003 -> SpeechErrorKind.CONFIG
            else -> SpeechErrorKind.NETWORK
        }
        return SpeechException(kind, "closed $code ${serverCode.take(60)}")
    }

    private fun fromFailure(t: Throwable, response: Response?): SpeechException {
        val code = response?.code ?: return SpeechException(SpeechErrorKind.NETWORK, t.javaClass.simpleName, t)
        val body = runCatching { response.peekBody(512).string() }.getOrDefault("")
        val kind = when (code) {
            401, 403 -> SpeechErrorKind.AUTH
            429 -> if (body.contains("quota_exhausted")) SpeechErrorKind.QUOTA else SpeechErrorKind.NETWORK
            503 -> if (body.contains("provider_unavailable")) SpeechErrorKind.CONFIG else SpeechErrorKind.SERVICE_UNAVAILABLE
            400, 404, 405 -> SpeechErrorKind.CONFIG
            else -> SpeechErrorKind.NETWORK
        }
        return SpeechException(kind, "http $code", t)
    }

    companion object {
        private const val TAG = "SpeechSession"
        const val CONNECT_TIMEOUT_MS = 8_000L
        const val CLOSE_QUOTA = 4002
        const val CLOSE_BUDGET = 4003
        private val FB_ERROR_CODE = Regex("\"code\"\\s*:\\s*\"([a-z_]+)\"")
    }
}
