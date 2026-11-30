package com.faithbridge.v2.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.faithbridge.v2.R
import com.faithbridge.v2.core.locale.UiLanguage
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.domain.model.ThemeMode
import com.faithbridge.v2.domain.model.TranslationProviderId

@Composable
fun sttProviderLabel(id: SttProviderId): String = stringResource(
    when (id) {
        SttProviderId.DEEPGRAM -> R.string.provider_deepgram
        SttProviderId.OPENAI_REALTIME -> R.string.provider_openai_realtime
        SttProviderId.GOOGLE_V2 -> R.string.provider_google_v2
        SttProviderId.VOSK -> R.string.provider_vosk
    },
)

@Composable
fun translationProviderLabel(id: TranslationProviderId): String = stringResource(
    when (id) {
        TranslationProviderId.CLAUDE -> R.string.provider_claude
        TranslationProviderId.GEMINI -> R.string.provider_gemini
        TranslationProviderId.OPENAI -> R.string.provider_openai_mini
        TranslationProviderId.MLKIT -> R.string.provider_mlkit
    },
)

@Composable
fun connectionModeLabel(mode: ConnectionMode): String = stringResource(
    when (mode) {
        ConnectionMode.PROXY -> R.string.connection_proxy
        ConnectionMode.DIRECT -> R.string.connection_direct
    },
)

@Composable
fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    },
)

@Composable
fun uiLanguageLabel(language: UiLanguage): String = stringResource(
    when (language) {
        UiLanguage.SYSTEM -> R.string.ui_language_system
        UiLanguage.ES -> R.string.ui_language_es
        UiLanguage.EN -> R.string.ui_language_en
    },
)

/** Nombre visible de un código de idioma, incluidos los especiales AUTO y NONE. */
@Composable
fun languageLabel(code: String, available: List<Language>): String = when (code) {
    Languages.AUTO -> stringResource(R.string.auto_detect)
    Languages.NONE -> stringResource(R.string.no_translation)
    else -> available.firstOrNull { it.code == code }?.nativeName ?: code
}
