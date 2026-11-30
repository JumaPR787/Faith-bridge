package com.faithbridge.v2.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Base de datos local. Versión 1: glosario y Biblias. El historial de sesiones (módulo 6)
 * se añade con una migración, sin borrar lo guardado.
 */
@Database(
    entities = [GlossaryEntryEntity::class, BibleVersionEntity::class, BibleVerseEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FaithBridgeDatabase : RoomDatabase() {
    abstract fun glossaryDao(): GlossaryDao
    abstract fun bibleDao(): BibleDao

    companion object {
        const val NAME = "faithbridge.db"
    }
}
