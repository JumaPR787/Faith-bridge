package com.faithbridge.v2.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.core.config.ApiKeys
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.core.locale.AppLocales
import com.faithbridge.v2.core.locale.UiLanguage
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.CustomLanguageResult
import com.faithbridge.v2.domain.model.Languages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings,
    /** El modo directo está elegido pero falta la clave del motor de voz. */
    val missingSttKey: Boolean,
    /** El modo directo está elegido pero falta la clave del motor de traducción. */
    val missingTranslationKey: Boolean,
    val backendUrlValid: Boolean,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val apiKeys: ApiKeys,
) : ViewModel() {

    val state: StateFlow<SettingsUiState?> = repository.settings
        .map { s ->
            val direct = s.engines.connectionMode == ConnectionMode.DIRECT
            SettingsUiState(
                settings = s,
                missingSttKey = direct && !apiKeys.hasDirectKey(s.engines.sttProvider),
                missingTranslationKey = direct && !apiKeys.hasDirectKey(s.engines.translationProvider),
                backendUrlValid = BackendUrl.isValid(s.engines.backendUrl),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _uiLanguage = MutableStateFlow(AppLocales.current())
    val uiLanguage: StateFlow<UiLanguage> = _uiLanguage.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(transform) }
    }

    fun setSource(code: String) = update { it.copy(languages = it.languages.withSource(code)) }

    fun setTarget(code: String) = update { it.copy(languages = it.languages.withTarget(code)) }

    /** Valida y, si es válido, guarda el idioma. Devuelve el resultado para mostrar el error. */
    fun addCustomLanguage(code: String, name: String): CustomLanguageResult {
        val current = state.value?.settings?.languages?.custom ?: emptyList()
        val result = Languages.validateCustom(code, name, current)
        if (result is CustomLanguageResult.Valid) {
            update { it.copy(languages = it.languages.withCustomAdded(result.language)) }
        }
        return result
    }

    fun removeCustomLanguage(code: String) =
        update { it.copy(languages = it.languages.withCustomRemoved(code)) }

    fun setUiLanguage(language: UiLanguage) {
        _uiLanguage.value = language
        AppLocales.apply(language)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
