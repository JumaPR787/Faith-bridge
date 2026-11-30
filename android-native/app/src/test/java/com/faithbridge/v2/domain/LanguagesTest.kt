package com.faithbridge.v2.domain

import com.faithbridge.v2.domain.model.CustomLanguageResult
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.Languages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagesTest {

    @Test
    fun builtInLanguagesAreTheSevenRequested() {
        assertEquals(listOf("es", "en", "pt", "fr", "ht", "ko", "zh"), Languages.builtIn.map { it.code })
    }

    @Test
    fun normalizeCodeFixesCaseAndSeparators() {
        assertEquals("pt-BR", Languages.normalizeCode(" PT_br "))
        assertEquals("zh-Hant-TW", Languages.normalizeCode("ZH-hant-tw"))
        assertEquals("de", Languages.normalizeCode("DE"))
    }

    @Test
    fun normalizeCodeRejectsInvalidInput() {
        assertNull(Languages.normalizeCode(""))
        assertNull(Languages.normalizeCode("d"))
        assertNull(Languages.normalizeCode("deutsch"))
        assertNull(Languages.normalizeCode("de--DE"))
        assertNull(Languages.normalizeCode("1a"))
    }

    @Test
    fun validateCustomAcceptsNewLanguage() {
        val result = Languages.validateCustom("de", " Deutsch ", emptyList())
        assertEquals(CustomLanguageResult.Valid(Language("de", "Deutsch", builtIn = false)), result)
    }

    @Test
    fun validateCustomRejectsDuplicatesReservedAndEmptyName() {
        assertEquals(CustomLanguageResult.AlreadyExists, Languages.validateCustom("ES", "Español", emptyList()))
        assertEquals(
            CustomLanguageResult.AlreadyExists,
            Languages.validateCustom("de", "Deutsch", listOf(Language("de", "Deutsch"))),
        )
        assertEquals(CustomLanguageResult.InvalidCode, Languages.validateCustom("auto", "Auto", emptyList()))
        assertEquals(CustomLanguageResult.InvalidCode, Languages.validateCustom("none", "None", emptyList()))
        assertEquals(CustomLanguageResult.EmptyName, Languages.validateCustom("de", "  ", emptyList()))
    }

    @Test
    fun allSkipsCustomEntriesThatDuplicateBuiltIns() {
        val all = Languages.all(listOf(Language("EN", "Inglés"), Language("sw", "Kiswahili")))
        assertEquals(8, all.size)
        assertTrue(all.last().code == "sw")
    }
}
