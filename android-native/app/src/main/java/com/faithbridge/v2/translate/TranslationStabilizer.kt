package com.faithbridge.v2.translate

/** Traducción en pantalla: [stable] ya no cambia (texto normal), [tentative] aún puede cambiar (atenuado). */
data class DisplayText(val stable: String, val tentative: String) {
    val text: String get() = stable + tentative
}

/**
 * Evita que la traducción «parpadee» mientras la frase se va retraduciendo:
 * - Cuando empieza una revisión nueva, se sigue mostrando la anterior hasta que la nueva
 *   la alcanza o la contradice (no se vacía la pantalla a cada fragmento).
 * - Se considera estable el prefijo, palabra por palabra, en el que coinciden dos
 *   traducciones completas seguidas («local agreement»): es poco probable que cambie.
 * - La traducción final lo vuelve todo estable.
 * Para chino y otros idiomas sin espacios la comparación es por caracteres.
 */
class TranslationStabilizer {
    private var lastCompleted = ""
    private var shown = ""

    fun onRevisionText(text: String): DisplayText {
        shown = if (shown.startsWith(text) && text.length < shown.length) shown else text
        return display()
    }

    fun onRevisionDone(text: String): DisplayText {
        val previous = lastCompleted
        lastCompleted = text
        shown = text
        return display(previous)
    }

    fun onFinal(text: String): DisplayText {
        lastCompleted = text
        shown = text
        return DisplayText(text, "")
    }

    private fun display(agreementBase: String = lastCompleted): DisplayText {
        val stableLength = commonPrefixLength(agreementBase, shown)
        return DisplayText(shown.substring(0, stableLength), shown.substring(stableLength))
    }

    companion object {
        private const val WORD_END = ",.;:!?…"

        /** Longitud del prefijo común que termina en límite de palabra (o de carácter si no hay espacios). */
        fun commonPrefixLength(a: String, b: String): Int {
            if (a.isEmpty() || b.isEmpty()) return 0
            var i = 0
            val max = minOf(a.length, b.length)
            while (i < max && a[i] == b[i]) i++
            if (!b.contains(' ')) return i
            // Solo cuenta hasta el final de una palabra completa en ambos textos.
            // La puntuación también cierra palabra: «world» y «world,» coinciden en «world».
            val aWordEnd = i == a.length || a[i] == ' ' || a[i] in WORD_END
            val bWordEnd = i == b.length || b[i] == ' ' || b[i] in WORD_END
            if (aWordEnd && bWordEnd) return i
            val lastSpace = if (i == 0) -1 else b.lastIndexOf(' ', i - 1)
            return if (lastSpace < 0) 0 else lastSpace + 1
        }
    }
}
