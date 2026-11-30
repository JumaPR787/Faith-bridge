package com.faithbridge.v2.domain.model

/** Límites de cada ajuste numérico. La interfaz y el almacenamiento usan los mismos. */
object SettingsLimits {
    val GAIN_DB = 0..30
    val VAD_THRESHOLD = 0.1f..0.9f
    val FONT_SP = 14..96
    val CONTEXT_SENTENCES = 3..5
    val TTS_RATE = 0.5f..2.0f
}

data class LanguageSettings(
    val source: String = "es",
    val target: String = "en",
    val custom: List<Language> = emptyList(),
) {
    val available: List<Language> get() = Languages.all(custom)

    private fun isKnown(code: String) = available.any { it.code == code }

    private fun firstOtherThan(code: String): String =
        available.first { it.code != code }.code

    /** Cambia el idioma de origen. Si coincide con el destino, los intercambia. */
    fun withSource(code: String): LanguageSettings {
        if (code != Languages.AUTO && !isKnown(code)) return this
        if (code != Languages.AUTO && code == target) {
            val newTarget = if (source != Languages.AUTO) source else firstOtherThan(code)
            return copy(source = code, target = newTarget)
        }
        return copy(source = code)
    }

    /** Cambia el idioma de destino. Si coincide con el origen, los intercambia. */
    fun withTarget(code: String): LanguageSettings {
        if (code != Languages.NONE && !isKnown(code)) return this
        if (code != Languages.NONE && code == source) {
            val newSource = if (target != Languages.NONE) target else Languages.AUTO
            return copy(source = newSource, target = code)
        }
        return copy(target = code)
    }

    fun withCustomAdded(language: Language): LanguageSettings =
        if (Languages.find(language.code, custom) != null) this
        else copy(custom = custom + language.copy(builtIn = false))

    /** Quita un idioma añadido. Si estaba en uso, vuelve a los valores iniciales. */
    fun withCustomRemoved(code: String): LanguageSettings {
        val remaining = custom.filterNot { it.code == code }
        val defaults = LanguageSettings()
        return copy(
            custom = remaining,
            source = if (source == code) defaults.source else source,
            target = if (target == code) defaults.target else target,
        ).sanitized()
    }

    fun sanitized(): LanguageSettings {
        val cleanCustom = custom
            .mapNotNull { lang ->
                Languages.normalizeCode(lang.code)?.let { lang.copy(code = it, builtIn = false) }
            }
            .filter { it.nativeName.isNotBlank() }
            .filter { c -> Languages.builtIn.none { it.code.equals(c.code, ignoreCase = true) } }
            .distinctBy { it.code.lowercase() }
        val all = Languages.all(cleanCustom).map { it.code }
        val defaults = LanguageSettings()
        val src = if (source == Languages.AUTO || source in all) source else defaults.source
        var tgt = if (target == Languages.NONE || target in all) target else defaults.target
        if (tgt == src) tgt = all.first { it != src }
        return LanguageSettings(source = src, target = tgt, custom = cleanCustom)
    }
}

data class EngineSettings(
    val sttProvider: SttProviderId = SttProviderId.DEEPGRAM,
    val translationProvider: TranslationProviderId = TranslationProviderId.CLAUDE,
    val connectionMode: ConnectionMode = ConnectionMode.PROXY,
    val backendUrl: String = "",
    /** Si se cae internet, pasar a Vosk + ML Kit sin cortar la sesión. */
    val offlineFallback: Boolean = true,
)

data class TranslationSettings(
    /** Traducir los resultados parciales mientras la persona sigue hablando. */
    val translateInterim: Boolean = true,
    /** Oraciones anteriores enviadas al modelo como contexto (3–5). */
    val contextSentences: Int = 4,
    /** Versión bíblica preferida por idioma de destino: código de idioma → id de versión. */
    val bibleVersions: Map<String, String> = emptyMap(),
    val glossaryEnabled: Boolean = true,
)

data class AudioSettings(
    /** Interruptor principal del Modo Distancia: activa ganancia, AGC, RNNoise y VAD. */
    val distanceMode: Boolean = false,
    val gainDb: Int = 12,
    val agcEnabled: Boolean = true,
    val aiNoiseSuppression: Boolean = true,
    val systemNoiseSuppression: Boolean = true,
    val vadEnabled: Boolean = true,
    /** Probabilidad mínima de voz de Silero VAD para considerar un bloque como habla. */
    val vadThreshold: Float = 0.5f,
    /** Usar AudioSource.UNPROCESSED cuando el dispositivo lo admite. */
    val preferUnprocessed: Boolean = true,
    /**
     * Clave estable del micrófono elegido (tipo, nombre y dirección), o null para el predeterminado.
     * No se guarda el id de AudioDeviceInfo porque cambia cada vez que se reconecta el dispositivo.
     */
    val preferredInputDeviceKey: String? = null,
)

data class DisplaySettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val transcriptFontSp: Int = 22,
    val translationFontSp: Int = 30,
    val keepScreenOn: Boolean = true,
    val showLatency: Boolean = true,
)

data class SpeechOutputSettings(
    val ttsEnabled: Boolean = false,
    val headphonesOnly: Boolean = true,
    val rate: Float = 1.0f,
)

data class HistorySettings(
    /** Guardar cada sesión (original y traducción) en el teléfono. Nunca se guarda el audio. */
    val saveSessions: Boolean = true,
)

data class AppSettings(
    val languages: LanguageSettings = LanguageSettings(),
    val engines: EngineSettings = EngineSettings(),
    val translation: TranslationSettings = TranslationSettings(),
    val audio: AudioSettings = AudioSettings(),
    val display: DisplaySettings = DisplaySettings(),
    val speech: SpeechOutputSettings = SpeechOutputSettings(),
    val history: HistorySettings = HistorySettings(),
) {
    /** Corrige cualquier valor fuera de rango o incoherente antes de usarlo o guardarlo. */
    fun sanitized(): AppSettings {
        val langs = languages.sanitized()
        val codes = langs.available.map { it.code }.toSet()
        return copy(
            languages = langs,
            engines = engines.copy(backendUrl = engines.backendUrl.trim()),
            translation = translation.copy(
                contextSentences = translation.contextSentences.coerceIn(SettingsLimits.CONTEXT_SENTENCES),
                bibleVersions = translation.bibleVersions.filter { (lang, id) -> lang in codes && id.isNotBlank() },
            ),
            audio = audio.copy(
                gainDb = audio.gainDb.coerceIn(SettingsLimits.GAIN_DB),
                vadThreshold = audio.vadThreshold.coerceIn(
                    SettingsLimits.VAD_THRESHOLD.start,
                    SettingsLimits.VAD_THRESHOLD.endInclusive,
                ),
                preferredInputDeviceKey = audio.preferredInputDeviceKey?.trim()?.takeIf { it.isNotEmpty() },
            ),
            display = display.copy(
                transcriptFontSp = display.transcriptFontSp.coerceIn(SettingsLimits.FONT_SP),
                translationFontSp = display.translationFontSp.coerceIn(SettingsLimits.FONT_SP),
            ),
            speech = speech.copy(
                rate = speech.rate.coerceIn(SettingsLimits.TTS_RATE.start, SettingsLimits.TTS_RATE.endInclusive),
            ),
        )
    }
}
