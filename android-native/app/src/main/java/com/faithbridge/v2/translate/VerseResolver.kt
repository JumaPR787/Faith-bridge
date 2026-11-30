package com.faithbridge.v2.translate

import com.faithbridge.v2.bible.BibleReference
import com.faithbridge.v2.bible.BibleReferenceParser
import com.faithbridge.v2.bible.VerseLookup
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Busca las citas bíblicas de una frase (y de las dos anteriores: es habitual decir
 * «Juan 3:16 dice…» y citar en la frase siguiente) y trae su texto en la versión del oyente.
 */
@Singleton
class VerseResolver @Inject constructor(
    private val bible: VerseLookup,
) {
    private val recent = ArrayDeque<BibleReference>()

    @Synchronized
    fun remember(sourceText: String) {
        BibleReferenceParser.find(sourceText).forEach {
            recent.remove(it)
            recent.addLast(it)
        }
        while (recent.size > MAX_RECENT) recent.removeFirst()
    }

    @Synchronized
    fun clear() = recent.clear()

    suspend fun quotes(text: String, targetLanguage: String, versionId: String?): List<VerseQuote> {
        if (versionId.isNullOrBlank()) return emptyList()
        val refs = (BibleReferenceParser.find(text) + synchronized(this) { recent.toList() }).distinct().take(MAX_QUOTES)
        return refs.mapNotNull { ref ->
            bible.lookup(versionId, ref)?.let { VerseQuote(ref.display(targetLanguage), it.versionAbbreviation, it.text) }
        }
    }

    private companion object {
        const val MAX_RECENT = 3
        const val MAX_QUOTES = 3
    }
}
