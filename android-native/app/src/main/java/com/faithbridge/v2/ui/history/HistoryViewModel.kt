package com.faithbridge.v2.ui.history

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.faithbridge.v2.R
import com.faithbridge.v2.core.di.IoDispatcher
import com.faithbridge.v2.data.db.SegmentEntity
import com.faithbridge.v2.data.db.SessionEntity
import com.faithbridge.v2.history.HistoryRepository
import com.faithbridge.v2.history.TranscriptExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

enum class ExportFormat(val extension: String, val mime: String) {
    TXT("txt", "text/plain"),
    PDF("pdf", "application/pdf"),
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: HistoryRepository,
) : ViewModel() {
    val query = MutableStateFlow("")
    val sessions: StateFlow<List<SessionEntity>> = query.flatMapLatest { repository.sessions(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: Long) = viewModelScope.launch { repository.delete(id) }

    fun deleteAll() = viewModelScope.launch { repository.deleteAll() }
}

/** Detalle de una sesión: frases, exportar (guardar o compartir) y borrar. */
@HiltViewModel
class HistoryDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: HistoryRepository,
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    val sessionId: Long = checkNotNull(savedState.get<Long>(ARG_ID))
    val session: StateFlow<SessionEntity?> = repository.session(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val segments: StateFlow<List<SegmentEntity>> = repository.segments(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val messages: SharedFlow<Int> = _messages

    private val _shares = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
    val shares: SharedFlow<Intent> = _shares

    private fun labels() = TranscriptExporter.Labels(
        title = context.getString(R.string.export_title),
        date = context.getString(R.string.export_date),
        languages = context.getString(R.string.export_languages),
        original = context.getString(R.string.export_original),
        translation = context.getString(R.string.export_translation),
    )

    suspend fun suggestedName(format: ExportFormat): String =
        repository.transcript(sessionId)?.let { TranscriptExporter.fileName(it, format.extension) } ?: "FaithBridge.${format.extension}"

    /** Guarda en el archivo que eligió la persona (selector del sistema). */
    fun saveTo(resolver: ContentResolver, uri: Uri, format: ExportFormat) = viewModelScope.launch {
        val ok = runCatching {
            withContext(io) {
                val transcript = repository.transcript(sessionId) ?: error("missing session")
                resolver.openOutputStream(uri)?.use { out -> write(transcript, format, out) } ?: error("cannot open")
            }
        }.isSuccess
        _messages.tryEmit(if (ok) R.string.export_saved else R.string.export_failed)
    }

    /** Crea el archivo en caché y abre el menú de compartir del sistema. */
    fun share(format: ExportFormat) = viewModelScope.launch {
        val intent = runCatching {
            withContext(io) {
                val transcript = repository.transcript(sessionId) ?: error("missing session")
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                val file = File(dir, TranscriptExporter.fileName(transcript, format.extension))
                file.outputStream().use { write(transcript, format, it) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
                Intent(Intent.ACTION_SEND).setType(format.mime).putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
        if (intent != null) _shares.tryEmit(Intent.createChooser(intent, null)) else _messages.tryEmit(R.string.export_failed)
    }

    fun delete() = viewModelScope.launch { repository.delete(sessionId) }

    private fun write(transcript: com.faithbridge.v2.history.SessionTranscript, format: ExportFormat, out: java.io.OutputStream) = when (format) {
        ExportFormat.TXT -> TranscriptExporter.writeText(transcript, labels(), out)
        ExportFormat.PDF -> TranscriptExporter.writePdf(transcript, labels(), out)
    }

    companion object {
        const val ARG_ID = "sessionId"
    }
}
