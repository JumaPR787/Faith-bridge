package com.faithbridge.v2.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.stt.offline.VoskModelInfo
import com.faithbridge.v2.stt.offline.VoskModelManager
import com.faithbridge.v2.stt.offline.VoskModelState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OfflineModelsViewModel @Inject constructor(
    private val models: VoskModelManager,
) : ViewModel() {
    val catalog: List<VoskModelInfo> = models.catalog
    val states: StateFlow<Map<String, VoskModelState>> = models.states
    private val downloads = mutableMapOf<String, Job>()

    fun download(language: String) {
        if (downloads[language]?.isActive == true) return
        downloads[language] = viewModelScope.launch { models.download(language) }
    }

    fun cancel(language: String) {
        downloads.remove(language)?.cancel()
    }

    fun delete(language: String) = models.delete(language)
}
