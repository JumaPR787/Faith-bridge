package com.faithbridge.v2.history

import com.faithbridge.v2.data.db.HistoryDao
import com.faithbridge.v2.data.db.SegmentEntity
import com.faithbridge.v2.data.db.SessionEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Sesión guardada con sus frases, lista para mostrar o exportar. */
data class SessionTranscript(val session: SessionEntity, val segments: List<SegmentEntity>)

@Singleton
class HistoryRepository @Inject constructor(private val dao: HistoryDao) {
    fun sessions(query: String): Flow<List<SessionEntity>> = dao.observeSessions(query.trim())

    fun session(id: Long): Flow<SessionEntity?> = dao.observeSession(id)

    fun segments(id: Long): Flow<List<SegmentEntity>> = dao.observeSegments(id)

    suspend fun transcript(id: Long): SessionTranscript? =
        dao.session(id)?.let { SessionTranscript(it, dao.segments(id)) }

    suspend fun delete(id: Long) = dao.deleteSession(id)

    suspend fun deleteAll() = dao.deleteAll()
}
