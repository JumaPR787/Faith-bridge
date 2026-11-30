package com.faithbridge.v2.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GlossaryDao {
    @Query("SELECT * FROM glossary_entries ORDER BY id")
    fun observeAll(): Flow<List<GlossaryEntryEntity>>

    @Query("SELECT * FROM glossary_entries ORDER BY id")
    suspend fun getAll(): List<GlossaryEntryEntity>

    @Query("SELECT COUNT(*) FROM glossary_entries")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entry: GlossaryEntryEntity): Long

    @Insert
    suspend fun insertAll(entries: List<GlossaryEntryEntity>)

    @Update
    suspend fun update(entry: GlossaryEntryEntity)

    @Delete
    suspend fun delete(entry: GlossaryEntryEntity)

    @Query("DELETE FROM glossary_entries WHERE seedKey IS NOT NULL")
    suspend fun deleteSeeded()
}

@Dao
interface BibleDao {
    @Query("SELECT * FROM bible_versions ORDER BY language, name")
    fun observeVersions(): Flow<List<BibleVersionEntity>>

    @Query("SELECT * FROM bible_versions WHERE id = :id")
    suspend fun version(id: String): BibleVersionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: BibleVersionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerses(verses: List<BibleVerseEntity>)

    @Query(
        "SELECT * FROM bible_verses WHERE versionId = :versionId AND book = :book AND chapter = :chapter " +
            "AND verse BETWEEN :fromVerse AND :toVerse ORDER BY verse",
    )
    suspend fun verses(versionId: String, book: String, chapter: Int, fromVerse: Int, toVerse: Int): List<BibleVerseEntity>

    @Query("DELETE FROM bible_verses WHERE versionId = :versionId")
    suspend fun deleteVerses(versionId: String)

    @Query("DELETE FROM bible_versions WHERE id = :versionId")
    suspend fun deleteVersionRow(versionId: String)
}

@Dao
interface HistoryDao {
    @Query(
        "SELECT * FROM sessions WHERE segmentCount > 0 AND (:query = '' OR title LIKE '%' || :query || '%' " +
            "OR id IN (SELECT sessionId FROM session_segments WHERE sourceText LIKE '%' || :query || '%' " +
            "OR translatedText LIKE '%' || :query || '%')) ORDER BY startedAt DESC",
    )
    fun observeSessions(query: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun session(id: Long): SessionEntity?

    @Query("SELECT * FROM session_segments WHERE sessionId = :sessionId ORDER BY utteranceId")
    fun observeSegments(sessionId: Long): Flow<List<SegmentEntity>>

    @Query("SELECT * FROM session_segments WHERE sessionId = :sessionId ORDER BY utteranceId")
    suspend fun segments(sessionId: Long): List<SegmentEntity>

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSegment(segment: SegmentEntity)

    @Query("SELECT COUNT(*) FROM session_segments WHERE sessionId = :sessionId")
    suspend fun countSegments(sessionId: Long): Int

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()

    @Query("DELETE FROM sessions WHERE segmentCount = 0 AND endedAt IS NOT NULL")
    suspend fun deleteEmpty()
}
