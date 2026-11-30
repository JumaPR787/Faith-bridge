package com.faithbridge.v2.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Base de datos local.
 * - Versión 1: glosario y Biblias.
 * - Versión 2: historial de sesiones (se añade con [MIGRATION_1_2], sin borrar lo guardado).
 */
@Database(
    entities = [
        GlossaryEntryEntity::class, BibleVersionEntity::class, BibleVerseEntity::class,
        SessionEntity::class, SegmentEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class FaithBridgeDatabase : RoomDatabase() {
    abstract fun glossaryDao(): GlossaryDao
    abstract fun bibleDao(): BibleDao
    abstract fun historyDao(): HistoryDao

    companion object {
        const val NAME = "faithbridge.db"

        /** Crea las tablas del historial exactamente como Room las espera para las entidades. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER, `sourceLanguage` TEXT NOT NULL, " +
                        "`targetLanguage` TEXT NOT NULL, `title` TEXT NOT NULL, `segmentCount` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `session_segments` (`sessionId` INTEGER NOT NULL, `utteranceId` INTEGER NOT NULL, " +
                        "`sourceText` TEXT NOT NULL, `translatedText` TEXT, `language` TEXT, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`sessionId`, `utteranceId`), FOREIGN KEY(`sessionId`) REFERENCES `sessions`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_segments_sessionId` ON `session_segments` (`sessionId`)")
            }
        }
    }
}
