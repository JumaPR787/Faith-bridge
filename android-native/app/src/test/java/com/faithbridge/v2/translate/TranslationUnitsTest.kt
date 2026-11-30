package com.faithbridge.v2.translate

import com.faithbridge.v2.glossary.GlossaryPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationUnitsTest {

    @Test
    fun stabilizerKeepsShowingThePreviousTextWhileANewRevisionCatchesUp() {
        val s = TranslationStabilizer()
        s.onRevisionText("For God")
        s.onRevisionDone("For God so loved")
        // La revisión nueva empieza desde cero: no se vacía la pantalla.
        assertEquals("For God so loved", s.onRevisionText("For").text)
        assertEquals("For God so loved", s.onRevisionText("For God so").text)
        // Cuando la supera, se muestra la nueva; lo que coincide con la anterior queda estable.
        val d = s.onRevisionText("For God so loved the world")
        assertEquals("For God so loved", d.stable)
        assertEquals(" the world", d.tentative)
        // Al terminar, lo estable es lo que coincide con la revisión completa anterior.
        val done = s.onRevisionDone("For God so loved the world that")
        assertEquals("For God so loved", done.stable)
        assertEquals("For God so loved the world", s.onRevisionDone("For God so loved the world, that").stable)
        assertEquals(DisplayText("For God so loved the world, that he gave", ""), s.onFinal("For God so loved the world, that he gave"))
    }

    @Test
    fun stabilizerSwitchesWhenTheNewRevisionContradictsTheOldOne() {
        val s = TranslationStabilizer()
        s.onRevisionDone("Because God loved")
        val d = s.onRevisionText("For God")
        assertEquals("For God", d.text)
        assertEquals("", d.stable)
    }

    @Test
    fun commonPrefixRespectsWordsAndHandlesCjk() {
        assertEquals(4, TranslationStabilizer.commonPrefixLength("For God", "For Gods"))
        assertEquals(7, TranslationStabilizer.commonPrefixLength("For God", "For God so"))
        assertEquals(3, TranslationStabilizer.commonPrefixLength("神爱世人", "神爱世界"))
        assertEquals(0, TranslationStabilizer.commonPrefixLength("", "x"))
    }

    @Test
    fun promptIncludesGlossaryPartialFlagVersesAndEscapesTags() {
        val r = TranslationRequest(
            id = "1-1", text = "Porque de tal <manera>", source = "es", target = "ht", partial = true,
            context = listOf(ContextPair("Hola", "Bonjou")),
            glossary = listOf(GlossaryPair("Espíritu Santo", "Sentespri")),
            verses = listOf(VerseQuote("Jan 3:16", "HCV", "Paske Bondye sitèlman renmen lemonn")),
        )
        val (system, user) = PromptBuilder.forRequest(r)
        assertTrue(system.contains("from Spanish into Haitian Creole"))
        assertTrue(system.contains("Espíritu Santo = Sentespri"))
        assertTrue(user.contains("""<segment partial="true">Porque de tal ‹manera›</segment>"""))
        assertTrue(user.contains("<recent_context>"))
        assertTrue(user.contains("""version="HCV""""))
        assertEquals("the language being spoken", PromptBuilder.languageName(null))
        assertEquals("Kiswahili", PromptBuilder.languageName("sw", "Kiswahili"))
    }

    @Test
    fun cleanRemovesQuotesAndRejectsExplanations() {
        assertEquals("God is love", PromptBuilder.clean("\"God is love\"", "Dios es amor"))
        assertEquals("God is love", PromptBuilder.clean("<segment>God is love</segment>", "Dios es amor"))
        assertNull(PromptBuilder.clean("   ", "Dios"))
        assertNull(PromptBuilder.clean("x".repeat(200), "Dios"))
    }

    @Test
    fun wordCountingAndSentenceEnds() {
        assertEquals(3, TranslationController.wordCount(" Dios es  amor "))
        assertEquals(2, TranslationController.wordCount("神爱世人"))
        assertTrue(TranslationController.endsSentence("Amén."))
        assertTrue(TranslationController.endsSentence("阿们。"))
    }
}
