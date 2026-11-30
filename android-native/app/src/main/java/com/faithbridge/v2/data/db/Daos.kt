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
