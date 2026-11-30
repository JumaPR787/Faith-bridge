package com.faithbridge.v2.bible

import java.text.Normalizer

/** Una cita detectada: libro (código USFM), capítulo y versículos. */
data class BibleReference(val book: String, val chapter: Int, val verseStart: Int, val verseEnd: Int) {
    fun display(language: String): String {
        val name = BibleBooks.byCode(book)?.displayName(language) ?: book
        val verses = if (verseEnd > verseStart) "$verseStart-$verseEnd" else "$verseStart"
        return when (language.substringBefore('-')) {
            "ko" -> "$name ${chapter}장 ${verses}절"
            "zh" -> "$name ${chapter}:$verses"
            else -> "$name $chapter:$verses"
        }
    }
}

/**
 * Encuentra citas bíblicas en texto transcrito. Admite las formas que produce el
 * reconocimiento de voz con números en cifras:
 *   «Juan 3:16», «Juan 3, 16-18», «primera de Corintios 13:4», «Juan capítulo 3 versículo 16 al 18»,
 *   «John chapter 3 verses 16 through 18», «Jean 3.16», «요한복음 3장 16절», «约翰福音3章16节».
 * Los números dichos con palabras («tres dieciséis») no se detectan.
 */
object BibleReferenceParser {
    private const val MAX_VERSES = 6

    private data class Alias(val normalized: String, val code: String)

    /** Alias normalizados (sin tildes, minúsculas), del más largo al más corto para que gane el más específico. */
    private val aliases: List<Alias> = BibleBooks.all.flatMap { book ->
        book.names.values.flatten().map { Alias(normalize(it), book.code) }
    }.distinctBy { it.normalized }.sortedByDescending { it.normalized.length }

    private val bookPattern = aliases.joinToString("|") { Regex.escape(it.normalized) }
    private val aliasMap = aliases.associate { it.normalized to it.code }

    // Ordinales hablados antes de un libro numerado: «primera de Corintios», «second Kings»…
    private val ordinals = listOf(
        Regex("""\b(primera|primero|primer|1ra|1a|1ro|first|primeira|premier|premiere|i)\s+(de\s+)?""") to "1 ",
        Regex("""\b(segunda|segundo|2da|2a|2do|second|deuxieme|ii)\s+(de\s+)?""") to "2 ",
        Regex("""\b(tercera|tercero|3ra|3a|3ro|third|terceira|troisieme|iii)\s+(de\s+)?""") to "3 ",
    )

    private const val SEP = """\s*(?:al|a|hasta|through|to|thru|ate|au|jusqu'au|-|–|~|至|到)\s*"""
    private val westernColon = Regex("""(?<![\p{L}])($bookPattern)\s*(\d{1,3})\s*[:.,]\s*(\d{1,3})(?:$SEP(\d{1,3}))?""")
    private val westernWords = Regex(
        """(?<![\p{L}])($bookPattern)\s*,?\s*(?:(?:capitulo|chapter|chapitre|cap\.?)\s*)?(\d{1,3})\s*,?\s*(?:versiculos?|verses?|versets?|vers\.?|v\.)\s*(\d{1,3})(?:$SEP(\d{1,3}))?""",
    )
    private val korean = Regex("""($bookPattern)\s*(\d{1,3})\s*장\s*(\d{1,3})\s*절?(?:\s*[-~]\s*(\d{1,3})\s*절)?""")
    private val chinese = Regex("""($bookPattern)\s*(\d{1,3})\s*章\s*(\d{1,3})\s*节?(?:\s*(?:-|~|至|到)\s*(\d{1,3})\s*节)?""")

    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        // Quita tildes latinas sin tocar el hangul (que NFD descompone en jamo): se recompone.
        val stripped = decomposed.replace(Regex("""[̀-ͯ]"""), "")
        return Normalizer.normalize(stripped, Normalizer.Form.NFC).replace(Regex("""\s+"""), " ")
    }

    fun find(text: String): List<BibleReference> {
        var t = normalize(text)
        ordinals.forEach { (regex, digit) -> t = regex.replace(t) { m -> if (followsBook(t, m.range.last + 1)) digit else m.value } }
        val found = mutableListOf<Pair<Int, BibleReference>>()
        for (regex in listOf(westernWords, westernColon, korean, chinese)) {
            for (m in regex.findAll(t)) {
                if (found.any { (pos, _) -> pos == m.range.first }) continue
                val code = aliasMap[m.groupValues[1]] ?: continue
                val chapter = m.groupValues[2].toInt()
                val start = m.groupValues[3].toInt()
                val end = m.groupValues.getOrNull(4)?.takeIf { it.isNotEmpty() }?.toInt() ?: start
                if (chapter == 0 || start == 0) continue
                val last = end.coerceIn(start, start + MAX_VERSES - 1)
                found += m.range.first to BibleReference(code, chapter, start, last)
            }
        }
        return found.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun followsBook(text: String, index: Int): Boolean {
        val rest = text.substring(index.coerceAtMost(text.length))
        return aliases.any { rest.startsWith(it.normalized.removePrefix("1 ").removePrefix("2 ").removePrefix("3 ")) }
    }
}
