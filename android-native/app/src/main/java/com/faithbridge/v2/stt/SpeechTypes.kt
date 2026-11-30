package com.faithbridge.v2.stt

import com.faithbridge.v2.audio.AudioFrame
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.SttProviderId

/** Configuración de una conexión de voz a texto. */
data class SpeechConfig(
    /** Código BCP-47 o [com.faithbridge.v2.domain.model.Languages.AUTO]. */
    val language: String,
    val connectionMode: ConnectionMode,
    val backendUrl: String,
    /** Términos que el motor debe reconocer mejor (glosario bíblico, nombres propios). */
    val keyterms: List<String> = emptyList(),
    /** Micrófono lejano: activa la reducción de ruido del proveedor cuando existe. */
    val farField: Boolean = false,
    /** Pedir un token de dispositivo nuevo antes de conectar (tras un 401 del servidor). */
    val refreshCredentials: Boolean = false,
)

enum class SpeechErrorKind {
    /** Token o clave rechazados (401). En modo proxy se renueva el token y se reintenta. */
    AUTH,

    /** Cuota diaria del dispositivo agotada. */
    QUOTA,

    /** El servidor está en pausa o alcanzó el presupuesto diario. */
    SERVICE_UNAVAILABLE,

    /** Corte de red o error transitorio: se reconecta. */
    NETWORK,

    /** Falta configuración (clave, URL) o el proveedor rechazó los parámetros. */
    CONFIG,

    /** El motor no reconoce el idioma pedido. */
    UNSUPPORTED_LANGUAGE,
}

class SpeechException(val kind: SpeechErrorKind, message: String, cause: Throwable? = null) : Exception(message, cause) {
    val retryable: Boolean get() = kind == SpeechErrorKind.NETWORK || kind == SpeechErrorKind.AUTH
}

/**
 * Lo que el motor cree que se dijo en la frase actual.
 * [text] es siempre la frase completa hasta ahora (no un fragmento nuevo), así la interfaz
 * solo reemplaza el texto parcial. [isFinal] cierra la frase.
 * [audioEndMs] = fin del audio que cubre, en tiempo del stream, para medir la latencia.
 */
data class Hypothesis(
    val text: String,
    val isFinal: Boolean,
    val language: String?,
    val audioEndMs: Long?,
)

interface SpeechSessionListener {
    fun onHypothesis(hypothesis: Hypothesis)

    /** La conexión se perdió después de abrirse. */
    fun onFailure(error: SpeechException)
}

/** Una conexión abierta con un motor. Los métodos no bloquean y pueden llamarse desde cualquier hilo. */
interface SpeechSession {
    /** Abre la conexión. Lanza [SpeechException] si no se pudo. */
    suspend fun connect()

    fun sendAudio(frame: AudioFrame)

    /** La detección de voz cerró la frase: el motor debe entregar el resultado final ya. */
    fun endOfSpeech()

    fun close()
}

/** Proveedor de voz a texto intercambiable. */
interface SpeechEngine {
    val id: SttProviderId

    /** true si funciona sin internet. */
    val onDevice: Boolean get() = id.onDevice

    /** ¿Reconoce este idioma? ([com.faithbridge.v2.domain.model.Languages.AUTO] = detección automática). */
    fun supports(language: String): Boolean

    /** ¿Se puede usar ahora con esta conexión (clave presente, modelo descargado…)? */
    fun isUsable(config: SpeechConfig): Boolean

    fun createSession(config: SpeechConfig, listener: SpeechSessionListener): SpeechSession
}
