package com.faithbridge.v2.translate

import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.glossary.GlossaryPair
import kotlinx.coroutines.flow.Flow

data class ContextPair(val source: String, val target: String)

data class VerseQuote(val reference: String, val version: String, val text: String)

data class TranslationRequest(
    /** Identificador único (frase + revisión), para cancelar en el servidor. */
    val id: String,
    val text: String,
    /** Idioma de origen, o null si se desconoce (el modelo lo detecta). */
    val source: String?,
    val target: String,
    /** Nombre del idioma para idiomas añadidos por el usuario. */
    val sourceName: String? = null,
    val targetName: String? = null,
    /** Fragmento de una frase que la persona aún está diciendo. */
    val partial: Boolean,
    val context: List<ContextPair> = emptyList(),
    val glossary: List<GlossaryPair> = emptyList(),
    val verses: List<VerseQuote> = emptyList(),
)

data class TranslatorConfig(val connectionMode: ConnectionMode, val backendUrl: String)

enum class TranslationErrorKind { NETWORK, AUTH, QUOTA, SERVICE_UNAVAILABLE, REFUSED, INVALID_OUTPUT, CONFIG, UNSUPPORTED }

class TranslationException(val kind: TranslationErrorKind, message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Traductor intercambiable. [translate] devuelve un Flow «frío» con el texto acumulado a
 * medida que el modelo escribe; la última emisión es la traducción final ya limpia.
 * Cancelar la recolección cancela la petición (no se paga una parcial que ya no sirve).
 */
/** Traductor en el dispositivo (ML Kit): solo sirve si los modelos de ambos idiomas están descargados. */
interface OfflineTranslator : Translator {
    suspend fun refreshModels()
    fun isReadyFor(source: String?, target: String): Boolean
}

interface Translator {
    val id: TranslationProviderId
    val onDevice: Boolean get() = id.onDevice

    fun supports(source: String?, target: String): Boolean

    fun isUsable(config: TranslatorConfig): Boolean

    fun translate(request: TranslationRequest, config: TranslatorConfig): Flow<String>
}
