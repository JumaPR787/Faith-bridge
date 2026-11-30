package com.faithbridge.v2.data.db

import androidx.room.Entity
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
