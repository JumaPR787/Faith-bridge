package com.faithbridge.v2.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.bible.BibleCatalogEntry
import com.faithbridge.v2.bible.BibleRepository
import com.faithbridge.v2.data.db.BibleVersionEntity
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.translate.offline.MlKitModelManager
import com.faithbridge.v2.translate.offline.MlKitModelState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface BibleTask {
    data object Idle : BibleTask
    data class Working(val name: String) : BibleTask
    data class Done(val verses: Int) : BibleTask
    data class Failed(val reason: String) : BibleTask
}

/** Biblias en el dispositivo y modelos de traducción sin internet. */
@HiltViewModel
class TranslationResourcesViewModel @Inject constructor(
    private val bible: BibleRepository,
    private val mlKit: MlKitModelManager,
    private val settings: SettingsRepository,
) : ViewModel() {
    val catalog: List<BibleCatalogEntry> = bible.catalog
    val versions: StateFlow<List<BibleVersionEntity>> =
        bible.versions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val mlKitLanguages: List<String> = mlKit.languages
    val mlKitStates: StateFlow<Map<String, MlKitModelState>> = mlKit.states

    private val _task = MutableStateFlow<BibleTask>(BibleTask.Idle)
    val task: StateFlow<BibleTask> = _task.asStateFlow()

    init {
        viewModelScope.launch { runCatching { mlKit.refresh() } }
    }

    fun download(entry: BibleCatalogEntry) = run(entry.name) { bible.download(entry) }

    fun import(resolver: ContentResolver, uri: Uri, language: String, name: String, abbreviation: String) {
        val id = "user-" + abbreviation.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "bible" } + "-" + language
        run(name) { bible.importFile(resolver, uri, id, language, name, abbreviation) }
    }

    fun delete(version: BibleVersionEntity) = viewModelScope.launch {
        bible.delete(version.id)
        settings.update { s ->
            s.copy(translation = s.translation.copy(bibleVersions = s.translation.bibleVersions.filterValues { it != version.id }))
        }
    }

    fun select(language: String, versionId: String?) = viewModelScope.launch {
        settings.update { s ->
            val map = s.translation.bibleVersions.toMutableMap()
            if (versionId == null) map.remove(language) else map[language] = versionId
            s.copy(translation = s.translation.copy(bibleVersions = map))
        }
    }

    fun downloadModel(language: String) = viewModelScope.launch { mlKit.download(language) }

    fun deleteModel(language: String) = viewModelScope.launch { mlKit.delete(language) }

    private fun run(name: String, block: suspend () -> Int) {
        if (_task.value is BibleTask.Working) return
        _task.value = BibleTask.Working(name)
        viewModelScope.launch {
            _task.value = try {
                BibleTask.Done(block())
            } catch (e: Exception) {
                BibleTask.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}
