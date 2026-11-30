package com.faithbridge.v2.bible

import com.faithbridge.v2.data.db.BibleVerseEntity

/**
 * Lee el texto de una Biblia en uno de dos formatos de texto plano, una línea por versículo:
 * - VPL (el de ebible.org):  «JHN 3:16 Porque de tal manera amó Dios al mundo…»
 * - TSV:                     «JHN<TAB>3<TAB>16<TAB>Porque de tal manera…»
 * Los libros usan el código USFM de 3 caracteres. Las líneas que no encajan se ignoran.
 */
object BibleTextParser {
    private val vpl = Regex("""^\s*([1-3]?[A-Z]{2,3})\s+(\d{1,3}):(\d{1,3})\s+(.+?)\s*$""")
    private val validCodes = BibleBooks.all.map { it.code }.toSet()

    fun parseLine(versionId: String, line: String): BibleVerseEntity? {
        val tsv = line.split('\t')
        if (tsv.size >= 4) {
            val code = tsv[0].trim().uppercase()
            val chapter = tsv[1].trim().toIntOrNull()
            val verse = tsv[2].trim().toIntOrNull()
            val text = tsv.drop(3).joinToString("\t").trim()
            if (code in validCodes && chapter != null && verse != null && text.isNotEmpty()) {
                return BibleVerseEntity(versionId, code, chapter, verse, clean(text))
            }
        }
        val m = vpl.matchEntire(line) ?: return null
        val code = m.groupValues[1].uppercase()
        if (code !in validCodes) return null
        return BibleVerseEntity(versionId, code, m.groupValues[2].toInt(), m.groupValues[3].toInt(), clean(m.groupValues[4]))
    }

    /** Quita marcas de notas y formato que traen algunos archivos (¶, corchetes de edición). */
    private fun clean(text: String): String =
        text.replace("¶", "").replace(Regex("""\s+"""), " ").trim()
}
