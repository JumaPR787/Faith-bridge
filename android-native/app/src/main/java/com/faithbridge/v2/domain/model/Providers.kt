package com.faithbridge.v2.domain.model

/** Motores de voz a texto. [onDevice] = funciona sin internet. */
enum class SttProviderId(val onDevice: Boolean) {
    DEEPGRAM(onDevice = false),
    OPENAI_REALTIME(onDevice = false),
    GOOGLE_V2(onDevice = false),
    VOSK(onDevice = true),
}

/** Motores de traducción. [onDevice] = funciona sin internet. */
enum class TranslationProviderId(val onDevice: Boolean) {
    CLAUDE(onDevice = false),
    GEMINI(onDevice = false),
    OPENAI(onDevice = false),
    MLKIT(onDevice = true),
}

/**
 * PROXY: la app solo habla con el servidor Faith Bridge, que guarda las claves.
 * DIRECT: la app llama a cada proveedor con claves de BuildConfig (solo para desarrollo).
 */
enum class ConnectionMode { PROXY, DIRECT }

enum class ThemeMode { SYSTEM, LIGHT, DARK }
