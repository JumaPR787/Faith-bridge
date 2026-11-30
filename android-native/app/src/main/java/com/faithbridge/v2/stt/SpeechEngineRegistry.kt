package com.faithbridge.v2.stt

import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.stt.engines.DeepgramEngine
import com.faithbridge.v2.stt.engines.GoogleProxyEngine
import com.faithbridge.v2.stt.engines.OpenAiRealtimeEngine
import com.faithbridge.v2.stt.engines.VoskEngine
import javax.inject.Inject
import javax.inject.Singleton

/** Todos los motores y la regla para elegir uno según idioma y conexión. */
@Singleton
class SpeechEngineRegistry(
    /** Orden de preferencia cuando el elegido no sirve: el de menor latencia primero. */
    val cloud: List<SpeechEngine>,
    val offline: SpeechEngine,
) {
    @Inject
    constructor(
        deepgram: DeepgramEngine,
        openAi: OpenAiRealtimeEngine,
        google: GoogleProxyEngine,
        vosk: VoskEngine,
    ) : this(listOf(deepgram, openAi, google), vosk)

    fun get(id: SttProviderId): SpeechEngine = (cloud + offline).first { it.id == id }

    /**
     * Motor en la nube a usar: el preferido si reconoce el idioma y se puede usar; si no,
     * el primero que sí. [exclude] = motores que ya fallaron en esta sesión.
     */
    fun resolveCloud(preferred: SttProviderId, config: SpeechConfig, exclude: Set<SttProviderId> = emptySet()): SpeechEngine? {
        val candidates = cloud.filter { it.id !in exclude && it.supports(config.language) && it.isUsable(config) }
        return candidates.firstOrNull { it.id == preferred } ?: candidates.firstOrNull()
    }

    fun offlineFor(config: SpeechConfig): SpeechEngine? =
        offline.takeIf { it.supports(config.language) && it.isUsable(config) }
}
