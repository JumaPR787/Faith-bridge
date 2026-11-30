package com.faithbridge.v2.ui.glossary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.glossary.GlossaryEntry
import com.faithbridge.v2.glossary.GlossaryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GlossaryViewModel @Inject constructor(
    private val repository: GlossaryRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val query = MutableStateFlow("")

    val languages: StateFlow<List<Language>> = settings.settings.map { it.languages.available }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Idiomas en uso, para mostrarlos primero en cada entrada. */
    val activePair: StateFlow<Pair<String, String>> = settings.settings.map { it.languages.source to it.languages.target }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "es" to "en")

    val entries: StateFlow<List<GlossaryEntry>> = combine(repository.observe(), query) { list, q ->
        val needle = q.trim().lowercase()
        if (needle.isEmpty()) list else list.filter { e -> e.terms.values.any { it.lowercase().contains(needle) } || e.note.lowercase().contains(needle) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(entry: GlossaryEntry?, terms: Map<String, String>, note: String) = viewModelScope.launch {
        if (entry == null) repository.add(terms, note) else repository.update(entry.copy(terms = terms, note = note))
    }

    fun toggle(entry: GlossaryEntry, enabled: Boolean) = viewModelScope.launch { repository.update(entry.copy(enabled = enabled)) }

    fun delete(entry: GlossaryEntry) = viewModelScope.launch { repository.delete(entry) }

    fun restoreDefaults() = viewModelScope.launch { repository.restoreDefaults() }
}
