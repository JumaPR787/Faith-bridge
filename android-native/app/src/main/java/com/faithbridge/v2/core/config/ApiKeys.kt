package com.faithbridge.v2.core.config

import com.faithbridge.v2.BuildConfig
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.domain.model.TranslationProviderId

/**
 * Claves para el modo de conexión directa. Vienen de local.properties a través de BuildConfig
 * y nunca se escriben en el código. En «release» están vacías salvo que se active
 * faithbridge.allowDirectKeysInRelease. toString() las oculta para que no lleguen a los registros.
 */
class ApiKeys(
    val deepgram: String,
    val anthropic: String,
    val openAi: String,
    val gemini: String,
    val googleCloud: String,
    val googleCloudProjectId: String,
) {
    fun hasDirectKey(provider: SttProviderId): Boolean = when (provider) {
        SttProviderId.DEEPGRAM -> deepgram.isNotBlank()
        SttProviderId.OPENAI_REALTIME -> openAi.isNotBlank()
        // El streaming de Google es gRPC: la app solo lo usa a través del servidor.
        SttProviderId.GOOGLE_V2 -> false
        SttProviderId.VOSK -> true
    }

    fun hasDirectKey(provider: TranslationProviderId): Boolean = when (provider) {
        TranslationProviderId.CLAUDE -> anthropic.isNotBlank()
        TranslationProviderId.GEMINI -> gemini.isNotBlank()
        TranslationProviderId.OPENAI -> openAi.isNotBlank()
        TranslationProviderId.MLKIT -> true
    }

    override fun toString(): String = "ApiKeys(redacted)"

    companion object {
        fun fromBuildConfig(): ApiKeys = ApiKeys(
            deepgram = BuildConfig.DEEPGRAM_API_KEY,
            anthropic = BuildConfig.ANTHROPIC_API_KEY,
            openAi = BuildConfig.OPENAI_API_KEY,
            gemini = BuildConfig.GEMINI_API_KEY,
            googleCloud = BuildConfig.GOOGLE_CLOUD_API_KEY,
            googleCloudProjectId = BuildConfig.GOOGLE_CLOUD_PROJECT_ID,
        )
    }
}
