package com.faithbridge.v2.bible

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import com.faithbridge.v2.core.di.IoDispatcher
import com.faithbridge.v2.data.db.BibleDao
import com.faithbridge.v2.data.db.BibleVerseEntity
import com.faithbridge.v2.data.db.BibleVersionEntity
import com.faithbridge.v2.data.db.FaithBridgeDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Versión que se puede descargar. */
data class BibleCatalogEntry(
    val id: String,
    val language: String,
    val name: String,
    val abbreviation: String,
    val url: String,
)

/** Texto de un versículo o pasaje listo para el traductor. */
data class VerseText(val reference: BibleReference, val versionAbbreviation: String, val text: String)

/** Búsqueda de pasajes en una versión instalada. */
fun interface VerseLookup {
    suspend fun lookup(versionId: String, reference: BibleReference): VerseText?
}

/**
 * Biblias en el dispositivo para que, al citar un versículo, la traducción use la redacción
 * de la versión que el oyente eligió.
 *
 * Solo se incluyen versiones de dominio público en el catálogo. Las versiones con derechos
 * (RVR1960, NVI, NIV…) solo pueden usarse si la iglesia tiene licencia; en ese caso se
 * importan desde un archivo propio.
 */
@Singleton
class BibleRepository @Inject constructor(
    private val db: FaithBridgeDatabase,
    private val dao: BibleDao,
    private val client: OkHttpClient,
    @IoDispatcher private val io: CoroutineDispatcher,
) : VerseLookup {
    /**
     * Catálogo de dominio público en ebible.org (formato VPL). Las direcciones no se pudieron
     * comprobar al escribir esta versión: si una descarga falla, importa el archivo a mano.
     */
    val catalog: List<BibleCatalogEntry> = listOf(
        BibleCatalogEntry("eng-kjv", "en", "King James Version (1769)", "KJV", "https://ebible.org/Scriptures/eng-kjv2006_vpl.zip"),
        BibleCatalogEntry("spa-rv1909", "es", "Reina-Valera 1909", "RV1909", "https://ebible.org/Scriptures/spaRV1909_vpl.zip"),
        BibleCatalogEntry("fra-lsg", "fr", "Louis Segond 1910", "LSG", "https://ebible.org/Scriptures/fraLSG_vpl.zip"),
    )

    val versions: Flow<List<BibleVersionEntity>> = dao.observeVersions()

    suspend fun version(id: String): BibleVersionEntity? = dao.version(id)

    /** Importa un archivo .txt (VPL o TSV) o .zip que lo contenga. Devuelve los versículos guardados. */
    suspend fun importFile(
        resolver: ContentResolver,
        uri: Uri,
        id: String,
        language: String,
        name: String,
        abbreviation: String,
    ): Int = withContext(io) {
        val stream = resolver.openInputStream(uri) ?: throw IOException("cannot open file")
        stream.use { import(it, isZip = looksLikeZip(resolver.getType(uri), uri.lastPathSegment), id, language, name, abbreviation) }
    }

    suspend fun download(entry: BibleCatalogEntry): Int = withContext(io) {
        client.newCall(Request.Builder().url(entry.url).build()).execute().use { res ->
            if (!res.isSuccessful) throw IOException("http ${res.code}")
            val body = res.body ?: throw IOException("empty body")
            body.byteStream().use {
                import(it, isZip = entry.url.endsWith(".zip"), entry.id, entry.language, entry.name, entry.abbreviation)
            }
        }
    }

    suspend fun delete(id: String) = db.withTransaction {
        dao.deleteVerses(id)
        dao.deleteVersionRow(id)
    }

    /** Texto del pasaje en la versión dada, o null si no está instalado. */
    override suspend fun lookup(versionId: String, reference: BibleReference): VerseText? {
        val version = dao.version(versionId) ?: return null
        val verses = dao.verses(versionId, reference.book, reference.chapter, reference.verseStart, reference.verseEnd)
        if (verses.isEmpty()) return null
        return VerseText(reference, version.abbreviation, verses.joinToString(" ") { it.text }.take(MAX_QUOTE_CHARS))
    }

    private suspend fun import(input: InputStream, isZip: Boolean, id: String, language: String, name: String, abbreviation: String): Int {
        val reader: BufferedReader = if (isZip) {
            val zip = ZipInputStream(input.buffered())
            var entry = zip.nextEntry
            // Dentro del zip de ebible hay varios archivos: se usa el *_vpl.txt (o el primer .txt).
            while (entry != null && !(entry.name.endsWith("_vpl.txt") || entry.name.endsWith(".txt"))) entry = zip.nextEntry
            if (entry == null) throw IOException("no text file in zip")
            zip.bufferedReader(Charsets.UTF_8)
        } else {
            input.bufferedReader(Charsets.UTF_8)
        }
        var count = 0
        db.withTransaction {
            dao.deleteVerses(id)
            val batch = ArrayList<BibleVerseEntity>(BATCH)
            reader.lineSequence().forEach { line ->
                BibleTextParser.parseLine(id, line)?.let {
                    batch += it
                    if (batch.size == BATCH) {
                        dao.insertVerses(batch)
                        count += batch.size
                        batch.clear()
                    }
                }
            }
            if (batch.isNotEmpty()) {
                dao.insertVerses(batch)
                count += batch.size
            }
            if (count < MIN_VERSES) throw IOException("only $count verses recognized")
            dao.insertVersion(BibleVersionEntity(id, language, name, abbreviation, count))
        }
        return count
    }

    private fun looksLikeZip(mime: String?, name: String?): Boolean =
        mime == "application/zip" || name?.endsWith(".zip", ignoreCase = true) == true

    private companion object {
        const val BATCH = 1000
        /** Un archivo con menos versículos probablemente no es una Biblia completa ni un Nuevo Testamento. */
        const val MIN_VERSES = 1000
        const val MAX_QUOTE_CHARS = 1500
    }
}
