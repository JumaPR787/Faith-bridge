package com.faithbridge.v2.stt

import com.faithbridge.v2.domain.model.Languages

/**
 * Qué idiomas reconoce cada motor y con qué código. Cambia con frecuencia según el
 * proveedor: revisar estas listas al actualizar contratos o modelos.
 */
object SpeechLanguages {

    data class DeepgramChoice(val model: String, val language: String)

    /** Nova-3 (incluye «multi»: detección y mezcla de idiomas entre los principales). */
    private val DEEPGRAM_NOVA3 = setOf("en", "es", "fr", "de", "hi", "ru", "pt", "ja", "it", "nl")

    /** Idiomas solo disponibles en Nova-2 y su código en Deepgram. */
    private val DEEPGRAM_NOVA2 = mapOf("ko" to "ko", "zh" to "zh-CN", "zh-CN" to "zh-CN", "zh-TW" to "zh-TW")

    fun primary(code: String): String = code.substringBefore('-').lowercase()

    fun deepgram(code: String): DeepgramChoice? = when {
        code == Languages.AUTO -> DeepgramChoice("nova-3", "multi")
        primary(code) in DEEPGRAM_NOVA3 -> DeepgramChoice("nova-3", primary(code))
        code in DEEPGRAM_NOVA2 -> DeepgramChoice("nova-2", DEEPGRAM_NOVA2.getValue(code))
        primary(code) in DEEPGRAM_NOVA2 -> DeepgramChoice("nova-2", DEEPGRAM_NOVA2.getValue(primary(code)))
        else -> null
    }

    /**
     * OpenAI (gpt-4o-transcribe) acepta ISO-639-1 y cubre los 7 idiomas iniciales, incluido
     * el criollo haitiano («ht»). null = detección automática.
     */
    private val OPENAI = setOf(
        "af", "ar", "hy", "az", "be", "bs", "bg", "ca", "zh", "hr", "cs", "da", "nl", "en", "et", "fi", "fr",
        "gl", "de", "el", "he", "hi", "hu", "is", "id", "it", "ja", "kn", "kk", "ko", "lv", "lt", "mk", "ms",
        "mr", "mi", "ne", "no", "fa", "pl", "pt", "ro", "ru", "sr", "sk", "sl", "es", "sw", "sv", "tl", "ta",
        "th", "tr", "uk", "ur", "vi", "cy", "ht", "yo", "am", "so",
    )

    fun openAiSupports(code: String) = code == Languages.AUTO || primary(code) in OPENAI

    fun openAi(code: String): String? = if (code == Languages.AUTO) null else primary(code)

    /** Google STT v2 (modelo «long») necesita la región. Sin detección automática. */
    private val GOOGLE = mapOf(
        "es" to "es-US", "en" to "en-US", "pt" to "pt-BR", "fr" to "fr-FR", "ko" to "ko-KR",
        "zh" to "cmn-Hans-CN", "de" to "de-DE", "it" to "it-IT", "ja" to "ja-JP",
    )

    fun google(code: String): String? = when {
        code == Languages.AUTO -> null
        code.contains('-') && primary(code) in GOOGLE -> code
        else -> GOOGLE[primary(code)]
    }
}
