package com.faithbridge.v2.history

import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.data.db.HistoryDao
import com.faithbridge.v2.data.db.SegmentEntity
import com.faithbridge.v2.data.db.SessionEntity
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.stt.SpeechRecognitionController
import com.faithbridge.v2.translate.TranslationController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Guarda la sesión en vivo en el historial a medida que avanza: cada frase final con su
 * traducción (que puede llegar un momento después). Si la app se cierra de golpe, lo ya
 * dicho queda guardado. Nunca se guarda audio.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SessionRecorder @Inject constructor(
    private val dao: HistoryDao,
    private val speech: SpeechRecognitionController,
    private val translation: TranslationController,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private var sessionId: Long? = null
    private var jobs: List<Job> = emptyList()
    private val saved = HashMap<Long, Pair<String, String?>>()

    fun start(settings: AppSettings) {
        if (!settings.history.saveSessions) return
        scope.launch {
            mutex.withLock {
                if (sessionId != null) return@withLock
                saved.clear()
                val id = dao.insertSession(
                    SessionEntity(
                        startedAt = System.currentTimeMillis(),
                        sourceLanguage = settings.languages.source,
                        targetLanguage = settings.languages.target,
                    ),
                )
                sessionId = id
                jobs = listOf(
                    scope.launch {
                        speech.transcript.collect { t -> t.finals.forEach { u -> save(id, u.id, u.text, null, u.language) } }
                    },
                    scope.launch {
                        translation.state.collect { s ->
                            s.items.filter { it.final && !it.failed }.forEach { save(id, it.id, it.sourceText, it.text, null) }
                        }
                    },
                )
            }
        }
    }

    private suspend fun save(sessionId: Long, utteranceId: Long, source: String, translated: String?, language: String?) = mutex.withLock {
        if (this.sessionId != sessionId) return@withLock
        val previous = saved[utteranceId]
        val text = translated ?: previous?.second
        if (previous != null && previous.first == source && previous.second == text) return@withLock
        saved[utteranceId] = source to text
        dao.upsertSegment(
            SegmentEntity(
                sessionId = sessionId,
                utteranceId = utteranceId,
                sourceText = source,
                translatedText = text,
                language = language,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    fun stop() {
        scope.launch {
            withContext(NonCancellable) {
                val jobsToStop: List<Job>
                val id: Long
                id = mutex.withLock { sessionId } ?: return@withContext
                // Margen para guardar la última frase y su traducción, que llegan al detener.
                delay(STOP_GRACE_MS)
                mutex.withLock {
                    jobsToStop = jobs
                    jobs = emptyList()
                    sessionId = null
                }
                jobsToStop.forEach { it.cancel() }
                val session = dao.session(id) ?: return@withContext
                val segments = dao.segments(id)
                dao.updateSession(
                    session.copy(
                        endedAt = System.currentTimeMillis(),
                        segmentCount = segments.size,
                        title = segments.firstOrNull()?.sourceText?.take(TITLE_CHARS).orEmpty(),
                    ),
                )
                dao.deleteEmpty()
            }
        }
    }

    private companion object {
        const val TITLE_CHARS = 80
        const val STOP_GRACE_MS = 2_000L
    }
}
