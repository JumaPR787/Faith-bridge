package com.faithbridge.v2.stt.engines

import com.faithbridge.v2.stt.Hypothesis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private fun JsonObject.str(key: String): String? = this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
private fun JsonObject.bool(key: String): Boolean = this[key]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() } == true
private fun JsonObject.num(key: String): Double? = this[key]?.let { runCatching { it.jsonPrimitive.doubleOrNull }.getOrNull() }

private fun joinText(parts: List<String>): String =
    parts.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

private fun parse(json: Json, text: String): JsonObject? = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

/**
 * Deepgram envía trozos: interinos (is_final=false) que se corrigen y definitivos
 * (is_final=true) que ya no cambian. La frase termina con speech_final, UtteranceEnd o la
 * respuesta a Finalize (from_finalize). Aquí se unen en la frase completa.
 */
class DeepgramTranscriptAssembler(private val json: Json, private val configuredLanguage: String?) {
    private val committed = mutableListOf<String>()
    private var interim = ""
    private var lastLanguage: String? = configuredLanguage
    private var lastEndMs: Long? = null

    @Synchronized
    fun onMessage(text: String): Hypothesis? {
        val obj = parse(json, text) ?: return null
        return when (obj.str("type")) {
            "Results" -> onResults(obj)
            "UtteranceEnd" -> closeUtterance()
            else -> null
        }
    }

    private fun onResults(obj: JsonObject): Hypothesis? {
        val alternative = obj["channel"]?.jsonObject?.get("alternatives")?.jsonArray?.firstOrNull()?.jsonObject
        val transcript = alternative?.str("transcript").orEmpty().trim()
        val isFinal = obj.bool("is_final")
        val closes = isFinal && (obj.bool("speech_final") || obj.bool("from_finalize"))
        val start = obj.num("start") ?: 0.0
        val duration = obj.num("duration") ?: 0.0
        lastEndMs = ((start + duration) * 1000).toLong()
        detectLanguage(alternative)?.let { lastLanguage = it }

        if (isFinal) {
            if (transcript.isNotEmpty()) committed += transcript
            interim = ""
        } else {
            interim = transcript
        }
        if (closes) return closeUtterance()
        val full = joinText(committed + interim)
        return if (full.isEmpty()) null else Hypothesis(full, isFinal = false, language = lastLanguage, audioEndMs = lastEndMs)
    }

    private fun detectLanguage(alternative: JsonObject?): String? {
        alternative ?: return null
        val listed = alternative["languages"]?.let { runCatching { it.jsonArray }.getOrNull() }
            ?.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        if (!listed.isNullOrEmpty()) return listed
        val words = alternative["words"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        return words.mapNotNull { runCatching { it.jsonObject.str("language") }.getOrNull() }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    }

    private fun closeUtterance(): Hypothesis? {
        val full = joinText(committed + interim)
        committed.clear()
        interim = ""
        return if (full.isEmpty()) null else Hypothesis(full, isFinal = true, language = lastLanguage, audioEndMs = lastEndMs)
    }
}

/**
 * OpenAI Realtime (transcripción): cada «commit» de audio crea un ítem que se transcribe
 * por deltas. Una frase puede tener varios ítems (se hace commit cada pocos segundos para
 * ver texto mientras la persona habla); la frase termina cuando la detección de voz
 * la cierra y todos sus ítems están completos.
 */
class OpenAiTranscriptAssembler(private val json: Json, private val language: String?) {
    private val items = LinkedHashMap<String, StringBuilder>()
    private val done = HashSet<String>()
    private val pendingCommits = ArrayDeque<Long>()
    private val itemEndMs = HashMap<String, Long>()
    private var closing = false

    @Synchronized
    fun onCommitSent(streamMs: Long) {
        pendingCommits.addLast(streamMs)
    }

    /** Devuelve la frase final si ya no queda ningún ítem por transcribir. */
    @Synchronized
    fun onEndOfSpeech(commitSent: Boolean): Hypothesis? {
        closing = true
        return if (!commitSent && pendingCommits.isEmpty()) tryClose() else null
    }

    @Synchronized
    fun onMessage(text: String): Hypothesis? {
        val obj = parse(json, text) ?: return null
        val id = obj.str("item_id")
        return when (obj.str("type")) {
            "input_audio_buffer.committed" -> {
                if (id != null) {
                    items.getOrPut(id) { StringBuilder() }
                    pendingCommits.removeFirstOrNull()?.let { itemEndMs[id] = it }
                }
                null
            }
            "conversation.item.input_audio_transcription.delta" -> {
                if (id == null) return null
                items.getOrPut(id) { StringBuilder() }.append(obj.str("delta").orEmpty())
                partial()
            }
            "conversation.item.input_audio_transcription.completed" -> {
                if (id == null) return null
                items.getOrPut(id) { StringBuilder() }.apply {
                    setLength(0)
                    append(obj.str("transcript").orEmpty())
                }
                done += id
                if (closing) tryClose() ?: partial() else partial()
            }
            "conversation.item.input_audio_transcription.failed" -> {
                if (id != null) done += id
                if (closing) tryClose() else null
            }
            "error" -> {
                // Un commit sin audio suficiente no crea ítem: se descarta su marca de tiempo.
                val code = obj["error"]?.let { runCatching { it.jsonObject.str("code") }.getOrNull() }
                if (code == "input_audio_buffer_commit_empty") pendingCommits.removeFirstOrNull()
                if (closing && pendingCommits.isEmpty()) tryClose() else null
            }
            else -> null
        }
    }

    private fun currentText() = joinText(items.values.map { it.toString() })

    private fun lastEnd(): Long? = items.keys.lastOrNull()?.let { itemEndMs[it] }

    private fun partial(): Hypothesis? {
        val text = currentText()
        return if (text.isEmpty()) null else Hypothesis(text, isFinal = false, language = language, audioEndMs = lastEnd())
    }

    private fun tryClose(): Hypothesis? {
        if (pendingCommits.isNotEmpty() || !done.containsAll(items.keys)) return null
        val text = currentText()
        val end = lastEnd()
        items.clear()
        done.clear()
        itemEndMs.clear()
        closing = false
        return if (text.isEmpty()) null else Hypothesis(text, isFinal = true, language = language, audioEndMs = end)
    }
}

/**
 * Protocolo simple del servidor para Google: {"type":"result", text, isFinal, language, endMs}.
 * Los resultados definitivos se acumulan; la frase se cierra con el primer definitivo que
 * llega tras «finalize» (o al vencer el tiempo de espera, con lo que haya).
 */
class GoogleTranscriptAssembler(private val json: Json, private val configuredLanguage: String?) {
    private val finals = mutableListOf<String>()
    private var interim = ""
    private var finalizing = false
    private var language: String? = configuredLanguage
    private var endMs: Long? = null

    @Synchronized
    fun onFinalizeSent() {
        finalizing = true
    }

    /** true si el mensaje es el «ready» del servidor. */
    fun isReady(text: String): Boolean = parse(json, text)?.str("type") == "ready"

    @Synchronized
    fun onMessage(text: String): Hypothesis? {
        val obj = parse(json, text) ?: return null
        if (obj.str("type") != "result") return null
        val t = obj.str("text").orEmpty().trim()
        obj.str("language")?.let { language = it }
        obj["endMs"]?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }?.let { endMs = it }
        if (obj.bool("isFinal")) {
            if (t.isNotEmpty()) finals += t
            interim = ""
            if (finalizing) return close()
        } else {
            interim = t
        }
        val full = joinText(finals + interim)
        return if (full.isEmpty()) null else Hypothesis(full, isFinal = false, language = language, audioEndMs = endMs)
    }

    /** Si se pidió finalize y Google no respondió a tiempo, cierra con lo que hay. */
    @Synchronized
    fun flushIfFinalizing(): Hypothesis? = if (finalizing) close() else null

    private fun close(): Hypothesis? {
        val full = joinText(finals + interim)
        finals.clear()
        interim = ""
        finalizing = false
        return if (full.isEmpty()) null else Hypothesis(full, isFinal = true, language = language, audioEndMs = endMs)
    }
}
