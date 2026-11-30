package com.faithbridge.v2.glossary

import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.data.db.GlossaryDao
import com.faithbridge.v2.data.db.GlossaryEntryEntity
import com.faithbridge.v2.stt.SpeechLanguages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Un concepto del glosario: su término en cada idioma. */
data class GlossaryEntry(
    val id: Long,
    val terms: Map<String, String>,
    val note: String,
    val enabled: Boolean,
    /** Clave de la entrada de fábrica; null si la creó el usuario. */
    val seedKey: String? = null,
) {
    val builtIn: Boolean get() = seedKey != null

    fun term(language: String): String? =
        terms[language]?.takeIf { it.isNotBlank() } ?: terms[SpeechLanguages.primary(language)]?.takeIf { it.isNotBlank() }
}

data class GlossaryPair(val source: String, val target: String)

/** Lo que la traducción y el reconocimiento necesitan del glosario. */
interface GlossarySource {
    fun pairs(source: String?, target: String): List<GlossaryPair>
    fun keyterms(source: String): List<String>
}

/**
 * Glosario de términos bíblicos y nombres propios. Se usa dos veces:
 * - en el reconocimiento de voz (keyterms de Deepgram, prompt de OpenAI) para oír bien los términos;
 * - en la traducción, para traducirlos siempre igual.
 */
@Singleton
class GlossaryRepository @Inject constructor(
    private val dao: GlossaryDao,
    private val json: Json,
    @ApplicationScope scope: CoroutineScope,
) : GlossarySource {
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    val entries: StateFlow<List<GlossaryEntry>> = dao.observeAll()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch { if (dao.count() == 0) seed() }
    }

    fun observe(): Flow<List<GlossaryEntry>> = entries

    /** Pares origen → destino de las entradas activas que tienen ambos términos. */
    override fun pairs(source: String?, target: String): List<GlossaryPair> = pairs(source, target, entries.value)

    fun pairs(source: String?, target: String, list: List<GlossaryEntry>): List<GlossaryPair> =
        list.filter { it.enabled }.mapNotNull { e ->
            val t = e.term(target) ?: return@mapNotNull null
            val s = source?.let { e.term(it) } ?: return@mapNotNull null
            GlossaryPair(s, t)
        }

    /** Términos del idioma hablado para el reconocimiento de voz. */
    override fun keyterms(source: String): List<String> = keyterms(source, entries.value)

    fun keyterms(source: String, list: List<GlossaryEntry>): List<String> =
        list.filter { it.enabled }.mapNotNull { it.term(source) }.distinct()

    suspend fun all(): List<GlossaryEntry> = dao.getAll().map { it.toDomain() }

    suspend fun add(terms: Map<String, String>, note: String) {
        dao.insert(GlossaryEntryEntity(termsJson = encode(terms), note = note.trim()))
    }

    suspend fun update(entry: GlossaryEntry) {
        dao.update(
            GlossaryEntryEntity(
                id = entry.id,
                termsJson = encode(entry.terms),
                note = entry.note.trim(),
                enabled = entry.enabled,
                seedKey = entry.seedKey,
            ),
        )
    }

    suspend fun delete(entry: GlossaryEntry) {
        dao.getAll().firstOrNull { it.id == entry.id }?.let { dao.delete(it) }
    }

    /** Vuelve a poner las entradas de fábrica (las del usuario se conservan). */
    suspend fun restoreDefaults() {
        dao.deleteSeeded()
        seed()
    }

    private suspend fun seed() {
        dao.insertAll(DefaultGlossary.entries.map { GlossaryEntryEntity(termsJson = encode(it.terms), seedKey = it.key) })
    }

    private fun encode(terms: Map<String, String>) =
        json.encodeToString(serializer, terms.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() })

    private fun GlossaryEntryEntity.toDomain(): GlossaryEntry {
        val terms = runCatching { json.decodeFromString(serializer, termsJson) }.getOrDefault(emptyMap())
        return GlossaryEntry(id, terms, note, enabled, seedKey)
    }
}
