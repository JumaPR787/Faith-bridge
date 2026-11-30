package com.faithbridge.v2.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.faithbridge.v2.data.settings.DataStoreSettingsRepository
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.EngineSettings
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.domain.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dataStore by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("test.preferences_pb").also { it.delete() } }
    }
    private val defaults = AppSettings(engines = EngineSettings(backendUrl = "https://default.example.com"))
    private val repository by lazy { DataStoreSettingsRepository(dataStore, Json { ignoreUnknownKeys = true }, defaults) }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun emitsDefaultsWhenEmpty() = runBlocking {
        assertEquals(defaults, repository.settings.first())
    }

    @Test
    fun persistsUpdates() = runBlocking {
        repository.update {
            it.copy(
                languages = it.languages.withCustomAdded(Language("sw", "Kiswahili")).withTarget("sw"),
                engines = it.engines.copy(sttProvider = SttProviderId.VOSK, connectionMode = ConnectionMode.DIRECT),
                display = it.display.copy(themeMode = ThemeMode.DARK, translationFontSp = 40),
                audio = it.audio.copy(distanceMode = true, preferredInputDeviceKey = "USB:usb-console"),
            )
        }
        val s = repository.settings.first()
        assertEquals("sw", s.languages.target)
        assertEquals(listOf(Language("sw", "Kiswahili")), s.languages.custom)
        assertEquals(SttProviderId.VOSK, s.engines.sttProvider)
        assertEquals(ConnectionMode.DIRECT, s.engines.connectionMode)
        assertEquals(ThemeMode.DARK, s.display.themeMode)
        assertEquals(40, s.display.translationFontSp)
        assertEquals(true, s.audio.distanceMode)
        assertEquals("USB:usb-console", s.audio.preferredInputDeviceKey)

        repository.update { it.copy(audio = it.audio.copy(preferredInputDeviceKey = null)) }
        assertEquals(null, repository.settings.first().audio.preferredInputDeviceKey)
    }

    @Test
    fun updatesAreSanitizedBeforeSaving() = runBlocking {
        repository.update { it.copy(audio = it.audio.copy(gainDb = 1000)) }
        assertEquals(30, repository.settings.first().audio.gainDb)
    }

    @Test
    fun unknownOrCorruptValuesFallBackToDefaults() = runBlocking {
        dataStore.edit {
            it[stringPreferencesKey("engine_stt")] = "SOMETHING_REMOVED"
            it[stringPreferencesKey("lang_custom_json")] = "{not json"
        }
        val s = repository.settings.first()
        assertEquals(defaults.engines.sttProvider, s.engines.sttProvider)
        assertEquals(emptyList<Language>(), s.languages.custom)
    }
}
