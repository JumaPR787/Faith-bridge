package com.faithbridge.v2.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Un concepto del glosario con su término en cada idioma (JSON: código → término). */
@Entity(tableName = "glossary_entries")
data class GlossaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val termsJson: String,
    val note: String = "",
    val enabled: Boolean = true,
    /** Clave de la entrada incluida de fábrica (null = creada por el usuario). */
    val seedKey: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "bible_versions")
data class BibleVersionEntity(
    @PrimaryKey val id: String,
    val language: String,
    val name: String,
    val abbreviation: String,
    val verseCount: Int,
    val installedAt: Long = System.currentTimeMillis(),
)

/** Un versículo. [book] = código USFM de 3 caracteres (GEN, JHN, 1CO…). */
@Entity(
    tableName = "bible_verses",
    primaryKeys = ["versionId", "book", "chapter", "verse"],
    indices = [Index("versionId")],
)
data class BibleVerseEntity(
    val versionId: String,
    val book: String,
    val chapter: Int,
    val verse: Int,
    val text: String,
)

/** Una sesión en vivo guardada en el historial. */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val sourceLanguage: String,
    val targetLanguage: String,
    val title: String = "",
    val segmentCount: Int = 0,
)

/** Una frase de una sesión: original y traducción. [utteranceId] es el id de la frase en la sesión. */
@Entity(
    tableName = "session_segments",
    primaryKeys = ["sessionId", "utteranceId"],
    foreignKeys = [
        ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("sessionId")],
)
data class SegmentEntity(
    val sessionId: Long,
    val utteranceId: Long,
    val sourceText: String,
    val translatedText: String? = null,
    val language: String? = null,
    val createdAt: Long,
)
