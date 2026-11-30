package com.faithbridge.v2.domain.model

import kotlinx.serialization.Serializable

/**
 * Un idioma que la app puede escuchar o al que puede traducir.
 * [code] es una etiqueta BCP-47 («es», «pt-BR», «zh»). [nativeName] se muestra tal cual,
 * en el propio idioma, para que cada persona reconozca el suyo sin importar la interfaz.
 */
@Serializable
data class Language(
    val code: String,
    val nativeName: String,
    val builtIn: Boolean = false,
)

/** Resultado de validar un idioma añadido por el usuario. */
sealed interface CustomLanguageResult {
    data class Valid(val language: Language) : CustomLanguageResult
    data object InvalidCode : CustomLanguageResult
    data object EmptyName : CustomLanguageResult
    data object AlreadyExists : CustomLanguageResult
}

object Languages {
    /** Idioma de origen especial: el motor de voz detecta el idioma. */
    const val AUTO = "auto"

    /** Idioma de destino especial: solo transcripción, sin traducir. */
    const val NONE = "none"

    val builtIn: List<Language> = listOf(
        Language("es", "Español", builtIn = true),
        Language("en", "English", builtIn = true),
        Language("pt", "Português", builtIn = true),
        Language("fr", "Français", builtIn = true),
        Language("ht", "Kreyòl ayisyen", builtIn = true),
        Language("ko", "한국어", builtIn = true),
        Language("zh", "中文", builtIn = true),
    )

    private val CODE_PATTERN = Regex("^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})*$")

    /** Idiomas incluidos más los añadidos por el usuario, sin duplicados. */
    fun all(custom: List<Language>): List<Language> {
        val seen = builtIn.map { it.code.lowercase() }.toMutableSet()
        val extra = custom.filter { seen.add(it.code.lowercase()) }
        return builtIn + extra
    }

    fun find(code: String, custom: List<Language>): Language? =
        all(custom).firstOrNull { it.code.equals(code, ignoreCase = true) }

    /**
     * Normaliza una etiqueta BCP-47: idioma en minúsculas, escritura con mayúscula inicial
     * (4 letras) y región en mayúsculas (2 letras). Devuelve null si no es válida.
     */
    fun normalizeCode(raw: String): String? {
        val trimmed = raw.trim().replace('_', '-')
        if (!CODE_PATTERN.matches(trimmed)) return null
        val parts = trimmed.split('-')
        return parts.mapIndexed { index, part ->
            when {
                index == 0 -> part.lowercase()
                part.length == 4 && part.all { it.isLetter() } ->
                    part.lowercase().replaceFirstChar { it.uppercaseChar() }
                part.length == 2 && part.all { it.isLetter() } -> part.uppercase()
                else -> part.lowercase()
            }
        }.joinToString("-")
    }

    fun validateCustom(rawCode: String, rawName: String, custom: List<Language>): CustomLanguageResult {
        val code = normalizeCode(rawCode) ?: return CustomLanguageResult.InvalidCode
        if (code.equals(AUTO, ignoreCase = true) || code.equals(NONE, ignoreCase = true)) {
            return CustomLanguageResult.InvalidCode
        }
        val name = rawName.trim()
        if (name.isEmpty()) return CustomLanguageResult.EmptyName
        if (find(code, custom) != null) return CustomLanguageResult.AlreadyExists
        return CustomLanguageResult.Valid(Language(code = code, nativeName = name, builtIn = false))
    }
}
