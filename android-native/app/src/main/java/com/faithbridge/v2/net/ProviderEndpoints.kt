package com.faithbridge.v2.net

import com.faithbridge.v2.core.config.ApiKeys
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.stt.SpeechErrorKind
import com.faithbridge.v2.stt.SpeechException
import javax.inject.Inject
import javax.inject.Singleton

/** URL y cabeceras para abrir el WebSocket de un proveedor. */
data class Endpoint(val url: String, val headers: Map<String, String>, val viaProxy: Boolean) {
    override fun toString(): String = "Endpoint(url=$url, viaProxy=$viaProxy)" // sin cabeceras: llevan secretos
}

/**
 * Decide a dónde conectarse:
 * - PROXY: wss://servidor/v2/stt/<proveedor> con el token del dispositivo.
 * - DIRECT: el proveedor con la clave de BuildConfig (solo desarrollo).
 * Deepgram y OpenAI usan el mismo protocolo en ambos modos; Google solo existe vía servidor
 * (su streaming es gRPC, que la app no implementa).
 */
@Singleton
class ProviderEndpoints @Inject constructor(
    private val apiKeys: ApiKeys,
    private val tokens: DeviceTokenProvider,
) {
    suspend fun forProvider(
        provider: SttProviderId,
        mode: ConnectionMode,
        backendUrl: String,
        query: String,
        refreshToken: Boolean = false,
    ): Endpoint {
        require(provider != SttProviderId.VOSK) { "Vosk runs on the device" }
        if (mode == ConnectionMode.PROXY) {
            val base = BackendUrl.webSocketBase(backendUrl)
                ?: throw SpeechException(SpeechErrorKind.CONFIG, "invalid backend url")
            val token = try {
                tokens.token(backendUrl, refreshToken)
            } catch (e: DeviceRegistrationException) {
                throw SpeechException(
                    when (e.error) {
                        RegistrationError.NETWORK -> SpeechErrorKind.NETWORK
                        RegistrationError.RATE_LIMITED -> SpeechErrorKind.QUOTA
                        RegistrationError.SERVER -> SpeechErrorKind.SERVICE_UNAVAILABLE
                        RegistrationError.INVALID_SERVER_URL, RegistrationError.RELAY_DISABLED -> SpeechErrorKind.CONFIG
                    },
                    "device registration: ${e.error}",
                )
            }
            val path = when (provider) {
                SttProviderId.DEEPGRAM -> "deepgram"
                SttProviderId.OPENAI_REALTIME -> "openai"
                SttProviderId.GOOGLE_V2 -> "google"
                SttProviderId.VOSK -> error("unreachable")
            }
            val suffix = if (query.isEmpty()) "" else "?$query"
            return Endpoint("$base/v2/stt/$path$suffix", mapOf("Authorization" to "Bearer $token"), viaProxy = true)
        }
        return when (provider) {
            SttProviderId.DEEPGRAM -> {
                if (apiKeys.deepgram.isBlank()) throw SpeechException(SpeechErrorKind.CONFIG, "missing Deepgram key")
                Endpoint("$DEEPGRAM_URL?$query", mapOf("Authorization" to "Token ${apiKeys.deepgram}"), viaProxy = false)
            }
            SttProviderId.OPENAI_REALTIME -> {
                if (apiKeys.openAi.isBlank()) throw SpeechException(SpeechErrorKind.CONFIG, "missing OpenAI key")
                Endpoint("$OPENAI_URL?intent=transcription", mapOf("Authorization" to "Bearer ${apiKeys.openAi}"), viaProxy = false)
            }
            SttProviderId.GOOGLE_V2 -> throw SpeechException(SpeechErrorKind.CONFIG, "Google STT v2 requires the server connection")
            SttProviderId.VOSK -> error("unreachable")
        }
    }

    private companion object {
        const val DEEPGRAM_URL = "wss://api.deepgram.com/v1/listen"
        const val OPENAI_URL = "wss://api.openai.com/v1/realtime"
    }
}
