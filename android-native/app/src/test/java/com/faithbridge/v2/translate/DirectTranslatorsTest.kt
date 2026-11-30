package com.faithbridge.v2.translate

import com.faithbridge.v2.core.config.ApiKeys
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.translate.providers.ClaudeDirectTranslator
import com.faithbridge.v2.translate.providers.GeminiDirectTranslator
import com.faithbridge.v2.translate.providers.OpenAiDirectTranslator
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DirectTranslatorsTest {
    private val server = MockWebServer().apply { start() }
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private val keys = ApiKeys("dg", "sk-ant", "sk-oa", "gm", "", "")
    private val config = TranslatorConfig(ConnectionMode.DIRECT, "")
    private val request = TranslationRequest("1-1", "Dios es amor", "es", "en", partial = false)
    private val base get() = server.url("/").toString().trimEnd('/')

    @After
    fun tearDown() = server.shutdown()

    private fun sse(vararg events: String) = MockResponse()
        .setHeader("content-type", "text/event-stream")
        .setBody(events.joinToString("") { "data: $it\n\n" })

    @Test
    fun claudeStreamsTextDeltasWithLowEffortAndNoTemperature() = runBlocking {
        server.enqueue(
            sse(
                """{"type":"message_start","message":{"id":"m"}}""",
                """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"God "}}""",
                """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"is love"}}""",
                """{"type":"message_delta","delta":{"stop_reason":"end_turn"}}""",
                """{"type":"message_stop"}""",
            ),
        )
        val t = ClaudeDirectTranslator(client, json, keys).apply { baseUrl = base }
        assertEquals(listOf("God ", "God is love", "God is love"), t.translate(request, config).toList())
        val recorded = server.takeRequest()
        assertEquals("/v1/messages", recorded.path)
        assertEquals("sk-ant", recorded.getHeader("x-api-key"))
        assertEquals("2026-10-21", recorded.getHeader("anthropic-version"))
        val body = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("claude-haiku-5-5", body["model"]!!.jsonPrimitive.content)
        assertEquals("low", body["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals("disabled", body["thinking"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("temperature"))
    }

    @Test
    fun claudeRefusalAndHttpErrorsBecomeTypedExceptions() = runBlocking {
        server.enqueue(sse("""{"type":"message_delta","delta":{"stop_reason":"refusal"}}"""))
        server.enqueue(MockResponse().setResponseCode(401))
        val t = ClaudeDirectTranslator(client, json, keys).apply { baseUrl = base }
        for (expected in listOf(TranslationErrorKind.REFUSED, TranslationErrorKind.AUTH)) {
            try {
                t.translate(request, config).toList()
                fail("expected $expected")
            } catch (e: TranslationException) {
                assertEquals(expected, e.kind)
            }
        }
    }

    @Test
    fun geminiAndOpenAiParseTheirStreams() = runBlocking {
        server.enqueue(sse("""{"candidates":[{"content":{"parts":[{"text":"Dieu "}]}}]}""", """{"candidates":[{"content":{"parts":[{"text":"est amour"}]},"finishReason":"STOP"}]}"""))
        server.enqueue(sse("""{"choices":[{"delta":{"content":"Deus "}}]}""", """{"choices":[{"delta":{"content":"é amor"},"finish_reason":"stop"}]}""", "[DONE]"))
        val g = GeminiDirectTranslator(client, json, keys).apply { baseUrl = base }
        assertEquals("Dieu est amour", g.translate(request, config).toList().last())
        assertTrue(server.takeRequest().path!!.startsWith("/v1beta/models/gemini-2.5-flash:streamGenerateContent"))
        val o = OpenAiDirectTranslator(client, json, keys).apply { baseUrl = base }
        assertEquals("Deus é amor", o.translate(request, config).toList().last())
        assertEquals("Bearer sk-oa", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun directTranslatorsAreOnlyUsableInDirectModeWithAKey() {
        val t = ClaudeDirectTranslator(client, json, keys)
        assertTrue(t.isUsable(config))
        assertFalse(t.isUsable(TranslatorConfig(ConnectionMode.PROXY, "https://x")))
        assertFalse(ClaudeDirectTranslator(client, json, ApiKeys("", "", "", "", "", "")).isUsable(config))
    }
}
