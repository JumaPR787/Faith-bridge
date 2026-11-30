package com.faithbridge.v2.core.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Idioma de la interfaz (independiente de los idiomas de traducción). */
enum class UiLanguage(val tag: String?) {
    SYSTEM(null),
    ES("es"),
    EN("en"),
}

/**
 * Idioma por app con AppCompat. En Android 13+ usa el ajuste del sistema;
 * en versiones anteriores AppCompat lo guarda (autoStoreLocales en el manifiesto).
 */
object AppLocales {
    fun current(): UiLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return UiLanguage.SYSTEM
        return when (locales[0]?.language) {
            "es" -> UiLanguage.ES
            "en" -> UiLanguage.EN
            else -> UiLanguage.SYSTEM
        }
    }

    fun apply(language: UiLanguage) {
        val list = language.tag?.let { LocaleListCompat.forLanguageTags(it) }
            ?: LocaleListCompat.getEmptyLocaleList()
        AppCompatDelegate.setApplicationLocales(list)
    }
}
