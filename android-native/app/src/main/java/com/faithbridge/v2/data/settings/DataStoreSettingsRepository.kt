package com.faithbridge.v2.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.AudioSettings
import com.faithbridge.v2.domain.model.DisplaySettings
import com.faithbridge.v2.domain.model.EngineSettings
import com.faithbridge.v2.domain.model.HistorySettings
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.LanguageSettings
import com.faithbridge.v2.domain.model.SpeechOutputSettings
import com.faithbridge.v2.domain.model.TranslationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject

/** Ajustes guardados con Preferences DataStore. Un valor dañado o desconocido vuelve al predeterminado. */
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
    private val defaults: AppSettings,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs -> prefs.toSettings() }
        .distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toSettings()).sanitized()
            prefs.write(updated)
        }
    }

    private val languageListSerializer = ListSerializer(Language.serializer())
    private val stringMapSerializer = MapSerializer(String.serializer(), String.serializer())

    private fun Preferences.toSettings(): AppSettings {
        val d = defaults
        return AppSettings(
            languages = LanguageSettings(
                source = this[Keys.SOURCE] ?: d.languages.source,
                target = this[Keys.TARGET] ?: d.languages.target,
                custom = decode(this[Keys.CUSTOM_LANGUAGES], languageListSerializer) ?: d.languages.custom,
            ),
            engines = EngineSettings(
                sttProvider = enumOr(this[Keys.STT_PROVIDER], d.engines.sttProvider),
                translationProvider = enumOr(this[Keys.TRANSLATION_PROVIDER], d.engines.translationProvider),
                connectionMode = enumOr(this[Keys.CONNECTION_MODE], d.engines.connectionMode),
                backendUrl = this[Keys.BACKEND_URL] ?: d.engines.backendUrl,
                offlineFallback = this[Keys.OFFLINE_FALLBACK] ?: d.engines.offlineFallback,
            ),
            translation = TranslationSettings(
                translateInterim = this[Keys.TRANSLATE_INTERIM] ?: d.translation.translateInterim,
                contextSentences = this[Keys.CONTEXT_SENTENCES] ?: d.translation.contextSentences,
                bibleVersions = decode(this[Keys.BIBLE_VERSIONS], stringMapSerializer) ?: d.translation.bibleVersions,
                glossaryEnabled = this[Keys.GLOSSARY_ENABLED] ?: d.translation.glossaryEnabled,
            ),
            audio = AudioSettings(
                distanceMode = this[Keys.DISTANCE_MODE] ?: d.audio.distanceMode,
                gainDb = this[Keys.GAIN_DB] ?: d.audio.gainDb,
                agcEnabled = this[Keys.AGC] ?: d.audio.agcEnabled,
                aiNoiseSuppression = this[Keys.AI_NS] ?: d.audio.aiNoiseSuppression,
                systemNoiseSuppression = this[Keys.SYSTEM_NS] ?: d.audio.systemNoiseSuppression,
                vadEnabled = this[Keys.VAD] ?: d.audio.vadEnabled,
                vadThreshold = this[Keys.VAD_THRESHOLD] ?: d.audio.vadThreshold,
                preferUnprocessed = this[Keys.PREFER_UNPROCESSED] ?: d.audio.preferUnprocessed,
                preferredInputDeviceKey = this[Keys.INPUT_DEVICE_KEY] ?: d.audio.preferredInputDeviceKey,
            ),
            display = DisplaySettings(
                themeMode = enumOr(this[Keys.THEME], d.display.themeMode),
                transcriptFontSp = this[Keys.TRANSCRIPT_FONT] ?: d.display.transcriptFontSp,
                translationFontSp = this[Keys.TRANSLATION_FONT] ?: d.display.translationFontSp,
                keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: d.display.keepScreenOn,
                showLatency = this[Keys.SHOW_LATENCY] ?: d.display.showLatency,
            ),
            speech = SpeechOutputSettings(
                ttsEnabled = this[Keys.TTS_ENABLED] ?: d.speech.ttsEnabled,
                headphonesOnly = this[Keys.TTS_HEADPHONES_ONLY] ?: d.speech.headphonesOnly,
                rate = this[Keys.TTS_RATE] ?: d.speech.rate,
            ),
            history = HistorySettings(
                saveSessions = this[Keys.SAVE_SESSIONS] ?: d.history.saveSessions,
            ),
        ).sanitized()
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[Keys.SOURCE] = s.languages.source
        this[Keys.TARGET] = s.languages.target
        this[Keys.CUSTOM_LANGUAGES] = json.encodeToString(languageListSerializer, s.languages.custom)

        this[Keys.STT_PROVIDER] = s.engines.sttProvider.name
        this[Keys.TRANSLATION_PROVIDER] = s.engines.translationProvider.name
        this[Keys.CONNECTION_MODE] = s.engines.connectionMode.name
        this[Keys.BACKEND_URL] = s.engines.backendUrl
        this[Keys.OFFLINE_FALLBACK] = s.engines.offlineFallback

        this[Keys.TRANSLATE_INTERIM] = s.translation.translateInterim
        this[Keys.CONTEXT_SENTENCES] = s.translation.contextSentences
        this[Keys.BIBLE_VERSIONS] = json.encodeToString(stringMapSerializer, s.translation.bibleVersions)
        this[Keys.GLOSSARY_ENABLED] = s.translation.glossaryEnabled

        this[Keys.DISTANCE_MODE] = s.audio.distanceMode
        this[Keys.GAIN_DB] = s.audio.gainDb
        this[Keys.AGC] = s.audio.agcEnabled
        this[Keys.AI_NS] = s.audio.aiNoiseSuppression
        this[Keys.SYSTEM_NS] = s.audio.systemNoiseSuppression
        this[Keys.VAD] = s.audio.vadEnabled
        this[Keys.VAD_THRESHOLD] = s.audio.vadThreshold
        this[Keys.PREFER_UNPROCESSED] = s.audio.preferUnprocessed
        val deviceKey = s.audio.preferredInputDeviceKey
        if (deviceKey == null) remove(Keys.INPUT_DEVICE_KEY) else this[Keys.INPUT_DEVICE_KEY] = deviceKey

        this[Keys.THEME] = s.display.themeMode.name
        this[Keys.TRANSCRIPT_FONT] = s.display.transcriptFontSp
        this[Keys.TRANSLATION_FONT] = s.display.translationFontSp
        this[Keys.KEEP_SCREEN_ON] = s.display.keepScreenOn
        this[Keys.SHOW_LATENCY] = s.display.showLatency

        this[Keys.TTS_ENABLED] = s.speech.ttsEnabled
        this[Keys.TTS_HEADPHONES_ONLY] = s.speech.headphonesOnly
        this[Keys.TTS_RATE] = s.speech.rate

        this[Keys.SAVE_SESSIONS] = s.history.saveSessions
    }

    private fun <T> decode(raw: String?, serializer: kotlinx.serialization.KSerializer<T>): T? =
        raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    private inline fun <reified E : Enum<E>> enumOr(raw: String?, fallback: E): E =
        raw?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: fallback

    private object Keys {
        val SOURCE = stringPreferencesKey("lang_source")
        val TARGET = stringPreferencesKey("lang_target")
        val CUSTOM_LANGUAGES = stringPreferencesKey("lang_custom_json")

        val STT_PROVIDER = stringPreferencesKey("engine_stt")
        val TRANSLATION_PROVIDER = stringPreferencesKey("engine_translation")
        val CONNECTION_MODE = stringPreferencesKey("engine_connection")
        val BACKEND_URL = stringPreferencesKey("engine_backend_url")
        val OFFLINE_FALLBACK = booleanPreferencesKey("engine_offline_fallback")

        val TRANSLATE_INTERIM = booleanPreferencesKey("tr_interim")
        val CONTEXT_SENTENCES = intPreferencesKey("tr_context_sentences")
        val BIBLE_VERSIONS = stringPreferencesKey("tr_bible_versions_json")
        val GLOSSARY_ENABLED = booleanPreferencesKey("tr_glossary")

        val DISTANCE_MODE = booleanPreferencesKey("audio_distance_mode")
        val GAIN_DB = intPreferencesKey("audio_gain_db")
        val AGC = booleanPreferencesKey("audio_agc")
        val AI_NS = booleanPreferencesKey("audio_ai_ns")
        val SYSTEM_NS = booleanPreferencesKey("audio_system_ns")
        val VAD = booleanPreferencesKey("audio_vad")
        val VAD_THRESHOLD = floatPreferencesKey("audio_vad_threshold")
        val PREFER_UNPROCESSED = booleanPreferencesKey("audio_prefer_unprocessed")
        val INPUT_DEVICE_KEY = stringPreferencesKey("audio_input_device_key")

        val THEME = stringPreferencesKey("display_theme")
        val TRANSCRIPT_FONT = intPreferencesKey("display_transcript_sp")
        val TRANSLATION_FONT = intPreferencesKey("display_translation_sp")
        val KEEP_SCREEN_ON = booleanPreferencesKey("display_keep_screen_on")
        val SHOW_LATENCY = booleanPreferencesKey("display_show_latency")

        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_HEADPHONES_ONLY = booleanPreferencesKey("tts_headphones_only")
        val TTS_RATE = floatPreferencesKey("tts_rate")

        val SAVE_SESSIONS = booleanPreferencesKey("history_save_sessions")
    }
}
