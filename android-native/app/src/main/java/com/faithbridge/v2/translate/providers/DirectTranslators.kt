package com.faithbridge.v2.translate.providers

import com.faithbridge.v2.core.config.ApiKeys
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.translate.PromptBuilder
import com.faithbridge.v2.translate.TranslationErrorKind
import com.faithbridge.v2.translate.TranslationException
import com.faithbridge.v2.translate.TranslationRequest
import com.faithbridge.v2.translate.Translator
import com.faithbridge.v2.translate.TranslatorConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

private val JSON_MEDIA = "application/json".toMediaType()

private fun JsonObject.obj(key: String) = this[key]?.let { runCatching { it.jsonObject }.getOrNull() }
private fun JsonObject.str(key: String) = this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

/**
 * Base de los traductores de conexión directa (solo desarrollo: la clave va en el APK).
 * Emite el texto acumulado y, al final, la versión limpia.
 */
abstract class DirectStreamingTranslator(
    protected val client: OkHttpClient,
    protected val json: Json,
) : Translator {
    abstract val apiKey: String

    override fun supports(source: String?, target: String) = true

    override fun isUsable(config: TranslatorConfig) = config.connectionMode == ConnectionMode.DIRECT && apiKey.isNotBlank()

    protected abstract fun buildRequest(system: String, user: String): Request

    /** Texto nuevo de un evento SSE, o null. Lanza [TranslationException] si el evento es un error o rechazo. */
    protected abstract fun parseDelta(event: JsonObject): String?

    override fun translate(request: TranslationRequest, config: TranslatorConfig): Flow<String> = flow {
        if (apiKey.isBlank()) throw TranslationException(TranslationErrorKind.CONFIG, "missing key")
        val (system, user) = PromptBuilder.forRequest(request)
        val sb = StringBuilder()
        sseData(client, buildRequest(system, user)).collect { data ->
            if (data == "[DONE]") return@collect
            val event = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@collect
            val delta = parseDelta(event) ?: return@collect
            if (delta.isEmpty()) return@collect
            sb.append(delta)
            emit(sb.toString())
        }
        val clean = PromptBuilder.clean(sb.toString(), request.text)
            ?: throw TranslationException(TranslationErrorKind.INVALID_OUTPUT, "invalid output")
        emit(clean)
    }
}

/**
 * Claude Haiku 5.5 (Messages API, SSE). Esfuerzo bajo y sin razonamiento: lo que cuenta es
 * la primera palabra. Haiku 5.5 rechaza temperature con 400, así que no se envía.
 */
@Singleton
class ClaudeDirectTranslator @Inject constructor(client: OkHttpClient, json: Json, private val keys: ApiKeys) :
    DirectStreamingTranslator(client, json) {
    override val id = TranslationProviderId.CLAUDE
    override val apiKey: String get() = keys.anthropic
    internal var baseUrl = "https://api.anthropic.com"

    override fun buildRequest(system: String, user: String): Request {
        val body = buildJsonObject {
            put("model", MODEL)
            put("max_tokens", 1024)
            put("stream", true)
            putJsonArray("system") {
                addJsonObject {
                    put("type", "text")
                    put("text", system)
                    putJsonObject("cache_control") { put("type", "ephemeral") }
                }
            }
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", user)
                }
            }
            putJsonObject("output_config") { put("effort", "low") }
            putJsonObject("thinking") { put("type", "disabled") }
        }
        return Request.Builder()
            .url("$baseUrl/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2026-10-21")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
    }

    override fun parseDelta(event: JsonObject): String? = when (event.str("type")) {
        "content_block_delta" -> event.obj("delta")?.takeIf { it.str("type") == "text_delta" }?.str("text")
        "message_delta" -> {
            if (event.obj("delta")?.str("stop_reason") == "refusal") throw TranslationException(TranslationErrorKind.REFUSED, "refusal")
            null
        }
        "error" -> throw TranslationException(TranslationErrorKind.SERVICE_UNAVAILABLE, event.obj("error")?.str("type") ?: "error")
        else -> null
    }

    companion object {
        const val MODEL = "claude-haiku-5-5"
    }
}

/** Gemini Flash (streamGenerateContent con SSE), sin razonamiento. */
@Singleton
class GeminiDirectTranslator @Inject constructor(client: OkHttpClient, json: Json, private val keys: ApiKeys) :
    DirectStreamingTranslator(client, json) {
    override val id = TranslationProviderId.GEMINI
    override val apiKey: String get() = keys.gemini
    internal var baseUrl = "https://generativelanguage.googleapis.com"

    override fun buildRequest(system: String, user: String): Request {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", system) } } }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { addJsonObject { put("text", user) } }
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.2)
                put("maxOutputTokens", 1024)
                putJsonObject("thinkingConfig") { put("thinkingBudget", 0) }
            }
        }
        return Request.Builder()
            .url("$baseUrl/v1beta/models/$MODEL:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
    }

    override fun parseDelta(event: JsonObject): String? {
        if (event.obj("promptFeedback")?.str("blockReason") != null) throw TranslationException(TranslationErrorKind.REFUSED, "blocked")
        val candidate = event["candidates"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        if (candidate.str("finishReason") == "SAFETY") throw TranslationException(TranslationErrorKind.REFUSED, "safety")
        return candidate.obj("content")?.get("parts")?.jsonArray
            ?.mapNotNull { runCatching { it.jsonObject.str("text") }.getOrNull() }?.joinToString("")
    }

    companion object {
        const val MODEL = "gemini-2.5-flash"
    }
}

/** GPT-4o mini (Chat Completions con stream). */
@Singleton
class OpenAiDirectTranslator @Inject constructor(client: OkHttpClient, json: Json, private val keys: ApiKeys) :
    DirectStreamingTranslator(client, json) {
    override val id = TranslationProviderId.OPENAI
    override val apiKey: String get() = keys.openAi
    internal var baseUrl = "https://api.openai.com"

    override fun buildRequest(system: String, user: String): Request {
        val body = buildJsonObject {
            put("model", MODEL)
            put("stream", true)
            put("temperature", 0.2)
            put("max_tokens", 1024)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                addJsonObject { put("role", "user"); put("content", user) }
            }
        }
        return Request.Builder()
            .url("$baseUrl/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
    }

    override fun parseDelta(event: JsonObject): String? {
        val choice = event["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val delta = choice.obj("delta")
        if (delta?.str("refusal") != null || choice.str("finish_reason") == "content_filter") {
            throw TranslationException(TranslationErrorKind.REFUSED, "refusal")
        }
        return delta?.str("content")
    }

    companion object {
        const val MODEL = "gpt-4o-mini"
    }
}

