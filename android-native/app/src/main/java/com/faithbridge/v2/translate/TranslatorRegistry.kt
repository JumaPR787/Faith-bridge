package com.faithbridge.v2.translate

import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.translate.offline.MlKitTranslator
import com.faithbridge.v2.translate.providers.ClaudeDirectTranslator
import com.faithbridge.v2.translate.providers.GeminiDirectTranslator
import com.faithbridge.v2.translate.providers.OpenAiDirectTranslator
import com.faithbridge.v2.translate.providers.ProxyTranslator
import javax.inject.Inject
import javax.inject.Singleton

/** Elige el traductor según el proveedor preferido y el modo de conexión. */
@Singleton
class TranslatorRegistry(
    private val direct: Map<TranslationProviderId, Translator>,
    private val proxy: (TranslationProviderId) -> Translator,
    val offline: OfflineTranslator?,
) {
    @Inject
    constructor(
        claude: ClaudeDirectTranslator,
        gemini: GeminiDirectTranslator,
        openAi: OpenAiDirectTranslator,
        proxyTranslator: ProxyTranslator,
        mlKit: MlKitTranslator,
    ) : this(
        mapOf(TranslationProviderId.CLAUDE to claude, TranslationProviderId.GEMINI to gemini, TranslationProviderId.OPENAI to openAi),
        proxyTranslator::forProvider,
        mlKit,
    )

    private val cloudOrder = listOf(TranslationProviderId.CLAUDE, TranslationProviderId.GEMINI, TranslationProviderId.OPENAI)

    fun cloud(id: TranslationProviderId, config: TranslatorConfig): Translator? {
        if (id.onDevice) return null
        val t = if (config.connectionMode == ConnectionMode.PROXY) proxy(id) else direct[id]
        return t?.takeIf { it.isUsable(config) }
    }

    /** El preferido si se puede usar; si no, el primer otro proveedor en la nube que sí. */
    fun resolveCloud(preferred: TranslationProviderId, config: TranslatorConfig, exclude: Set<TranslationProviderId> = emptySet()): Translator? =
        (listOf(preferred) + cloudOrder).distinct().filter { it !in exclude }.firstNotNullOfOrNull { cloud(it, config) }
}
