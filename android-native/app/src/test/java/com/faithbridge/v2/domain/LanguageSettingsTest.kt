package com.faithbridge.v2.domain

import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.LanguageSettings
import com.faithbridge.v2.domain.model.Languages
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageSettingsTest {

    @Test
    fun choosingTargetAsSourceSwapsLanguages() {
        val s = LanguageSettings(source = "es", target = "en").withSource("en")
        assertEquals("en", s.source)
        assertEquals("es", s.target)
    }

    @Test
    fun choosingSourceAsTargetSwapsLanguages() {
        val s = LanguageSettings(source = "es", target = "en").withTarget("es")
        assertEquals("en", s.source)
        assertEquals("es", s.target)
    }

    @Test
    fun autoSourceNeverCollidesWithTarget() {
        val s = LanguageSettings(source = Languages.AUTO, target = "en").withSource("en")
        assertEquals("en", s.source)
        assertEquals("es", s.target)
    }

    @Test
    fun targetEqualToSourceWhenNoTranslationFallsBackToAuto() {
        val s = LanguageSettings(source = "fr", target = Languages.NONE).withTarget("fr")
        assertEquals(Languages.AUTO, s.source)
        assertEquals("fr", s.target)
    }

    @Test
    fun unknownCodesAreIgnored() {
        val original = LanguageSettings()
        assertEquals(original, original.withSource("xx"))
        assertEquals(original, original.withTarget("xx"))
    }

    @Test
    fun removingAnInUseCustomLanguageRestoresDefaults() {
        val s = LanguageSettings(source = "sw", target = "en", custom = listOf(Language("sw", "Kiswahili")))
            .withCustomRemoved("sw")
        assertEquals("es", s.source)
        assertEquals("en", s.target)
        assertEquals(emptyList<Language>(), s.custom)
    }

    @Test
    fun sanitizedRepairsInvalidState() {
        val s = LanguageSettings(
            source = "xx",
            target = "es",
            custom = listOf(Language("de", "Deutsch"), Language("DE", "Dup"), Language("en", "Inglés"), Language("9", "Bad")),
        ).sanitized()
        assertEquals("es", s.source)
        assertEquals("en", s.target)
        assertEquals(listOf(Language("de", "Deutsch")), s.custom)
    }
}
