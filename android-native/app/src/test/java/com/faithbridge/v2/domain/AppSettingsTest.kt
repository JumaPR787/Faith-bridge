package com.faithbridge.v2.domain

import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.AudioSettings
import com.faithbridge.v2.domain.model.DisplaySettings
import com.faithbridge.v2.domain.model.EngineSettings
import com.faithbridge.v2.domain.model.SpeechOutputSettings
import com.faithbridge.v2.domain.model.TranslationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppSettingsTest {

    @Test
    fun defaultsAreAlreadySanitized() {
        assertEquals(AppSettings(), AppSettings().sanitized())
    }

    @Test
    fun outOfRangeValuesAreClamped() {
        val s = AppSettings(
            engines = EngineSettings(backendUrl = "  https://api.example.com  "),
            translation = TranslationSettings(contextSentences = 10, bibleVersions = mapOf("es" to "rv1909", "xx" to "kjv", "en" to " ")),
            audio = AudioSettings(gainDb = 99, vadThreshold = 0f, preferredInputDeviceKey = "   "),
            display = DisplaySettings(transcriptFontSp = 2, translationFontSp = 500),
            speech = SpeechOutputSettings(rate = 5f),
        ).sanitized()

        assertEquals("https://api.example.com", s.engines.backendUrl)
        assertEquals(5, s.translation.contextSentences)
        assertEquals(mapOf("es" to "rv1909"), s.translation.bibleVersions)
        assertEquals(30, s.audio.gainDb)
        assertEquals(0.1f, s.audio.vadThreshold, 0.0001f)
        assertNull(s.audio.preferredInputDeviceKey)
        assertEquals(14, s.display.transcriptFontSp)
        assertEquals(96, s.display.translationFontSp)
        assertEquals(2.0f, s.speech.rate, 0.0001f)
    }
}
