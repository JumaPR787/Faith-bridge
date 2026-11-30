package com.faithbridge.v2.bible

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BibleParsingTest {
    private fun ref(book: String, ch: Int, a: Int, b: Int = a) = BibleReference(book, ch, a, b)

    @Test
    fun allSixtySixBooksHaveNamesInSixLanguages() {
        assertEquals(66, BibleBooks.all.size)
        BibleBooks.all.forEach { b -> assertEquals(setOf("en", "es", "pt", "fr", "ko", "zh"), b.names.keys) }
    }

    @Test
    fun findsSpokenReferencesInSeveralLanguages() {
        assertEquals(listOf(ref("JHN", 3, 16)), BibleReferenceParser.find("Como dice Juan 3:16, Dios amó al mundo"))
        assertEquals(listOf(ref("1CO", 13, 4, 7)), BibleReferenceParser.find("Leamos primera de Corintios 13:4 al 7"))
        assertEquals(listOf(ref("ROM", 8, 28)), BibleReferenceParser.find("Romanos capítulo 8 versículo 28"))
        assertEquals(listOf(ref("PSA", 23, 1, 3)), BibleReferenceParser.find("Turn to Psalm 23 verses 1 through 3"))
        assertEquals(listOf(ref("JHN", 3, 16)), BibleReferenceParser.find("Jean 3.16 nous dit"))
        assertEquals(listOf(ref("PHP", 4, 13)), BibleReferenceParser.find("Filipenses 4, 13"))
        assertEquals(listOf(ref("JHN", 3, 16)), BibleReferenceParser.find("요한복음 3장 16절 말씀입니다"))
        assertEquals(listOf(ref("JHN", 3, 16, 17)), BibleReferenceParser.find("约翰福音3章16节至17节"))
        assertEquals(listOf(ref("1JN", 1, 9)), BibleReferenceParser.find("1 João 1:9"))
        assertEquals(listOf(ref("ISA", 53, 5)), BibleReferenceParser.find("Ésaïe 53:5"))
    }

    @Test
    fun ignoresTextWithoutReferencesAndCapsLongRanges() {
        assertTrue(BibleReferenceParser.find("Juan vino a la iglesia a las 3 de la tarde").isEmpty())
        assertEquals(listOf(ref("GEN", 1, 1, 6)), BibleReferenceParser.find("Génesis 1:1-31"))
        assertEquals("Juan 3:16", ref("JHN", 3, 16).display("es"))
        assertEquals("요한복음 3장 16-18절", ref("JHN", 3, 16, 18).display("ko"))
    }

    @Test
    fun parsesVplAndTsvLines() {
        val v = BibleTextParser.parseLine("kjv", "JHN 3:16 For God so loved the world, ¶ that he gave")!!
        assertEquals("JHN", v.book)
        assertEquals(3, v.chapter)
        assertEquals(16, v.verse)
        assertEquals("For God so loved the world, that he gave", v.text)
        val t = BibleTextParser.parseLine("rv", "1CO\t13\t4\tEl amor es sufrido")!!
        assertEquals("1CO", t.book)
        assertEquals("El amor es sufrido", t.text)
        assertNull(BibleTextParser.parseLine("x", "XYZ 1:1 not a book"))
        assertNull(BibleTextParser.parseLine("x", "# comentario"))
    }
}
