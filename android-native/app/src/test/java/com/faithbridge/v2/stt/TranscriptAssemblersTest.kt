package com.faithbridge.v2.stt

import com.faithbridge.v2.stt.engines.DeepgramTranscriptAssembler
import com.faithbridge.v2.stt.engines.GoogleTranscriptAssembler
import com.faithbridge.v2.stt.engines.OpenAiTranscriptAssembler
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranscriptAssemblersTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun dg(transcript: String, isFinal: Boolean, speechFinal: Boolean = false, start: Double = 0.0, duration: Double = 1.0, fromFinalize: Boolean = false, lang: String? = null) =
        """{"type":"Results","start":$start,"duration":$duration,"is_final":$isFinal,"speech_final":$speechFinal,"from_finalize":$fromFinalize,
           "channel":{"alternatives":[{"transcript":"$transcript"${if (lang != null) ""","languages":["$lang"]""" else ""}}]}}"""

    @Test
    fun deepgramJoinsFinalChunksAndInterimIntoOneUtterance() {
        val a = DeepgramTranscriptAssembler(json, "es")
        assertEquals(Hypothesis("Dios es", false, "es", 1000), a.onMessage(dg("Dios es", false)))
        assertEquals("Dios es amor", a.onMessage(dg("Dios es amor", true, start = 0.0, duration = 1.5))?.text)
        assertEquals("Dios es amor y", a.onMessage(dg("y", false, start = 1.5, duration = 0.3))?.text)
        val final = a.onMessage(dg("y paz.", true, speechFinal = true, start = 1.5, duration = 0.6))
        assertEquals(Hypothesis("Dios es amor y paz.", true, "es", 2100), final)
        assertEquals("Nueva", a.onMessage(dg("Nueva", false))?.text)
    }

    @Test
    fun deepgramClosesOnFinalizeAndUtteranceEndAndDetectsLanguage() {
        val a = DeepgramTranscriptAssembler(json, null)
        a.onMessage(dg("hello", true, lang = "en"))
        val closed = a.onMessage(dg("", true, fromFinalize = true))
        assertEquals(Hypothesis("hello", true, "en", 1000), closed)
        a.onMessage(dg("hola", true, lang = "es"))
        assertEquals("hola", a.onMessage("""{"type":"UtteranceEnd","last_word_end":1.0}""")?.text)
        assertNull(a.onMessage("""{"type":"UtteranceEnd"}"""))
        assertNull(a.onMessage("""{"type":"Metadata"}"""))
        assertNull(a.onMessage("not json"))
    }

    @Test
    fun openAiWaitsForAllCommittedItemsBeforeClosing() {
        val a = OpenAiTranscriptAssembler(json, "es")
        a.onCommitSent(2500)
        assertNull(a.onMessage("""{"type":"input_audio_buffer.committed","item_id":"i1"}"""))
        assertEquals("Bienaventurados", a.onMessage("""{"type":"conversation.item.input_audio_transcription.delta","item_id":"i1","delta":"Bienaventurados"}""")?.text)
        a.onCommitSent(3400)
        assertNull(a.onEndOfSpeech(commitSent = true))
        a.onMessage("""{"type":"input_audio_buffer.committed","item_id":"i2"}""")
        val p = a.onMessage("""{"type":"conversation.item.input_audio_transcription.completed","item_id":"i1","transcript":"Bienaventurados los pobres"}""")
        assertEquals(Hypothesis("Bienaventurados los pobres", false, "es", 3400), p)
        val f = a.onMessage("""{"type":"conversation.item.input_audio_transcription.completed","item_id":"i2","transcript":"en espíritu."}""")
        assertEquals(Hypothesis("Bienaventurados los pobres en espíritu.", true, "es", 3400), f)
    }

    @Test
    fun openAiClosesImmediatelyWhenNothingIsPendingAndHandlesEmptyCommit() {
        val a = OpenAiTranscriptAssembler(json, null)
        a.onCommitSent(1000)
        a.onMessage("""{"type":"input_audio_buffer.committed","item_id":"i1"}""")
        a.onMessage("""{"type":"conversation.item.input_audio_transcription.completed","item_id":"i1","transcript":"Amen"}""")
        assertEquals("Amen", a.onEndOfSpeech(commitSent = false)?.text)

        a.onCommitSent(1100)
        a.onEndOfSpeech(commitSent = true)
        assertNull(a.onMessage("""{"type":"error","error":{"code":"input_audio_buffer_commit_empty"}}"""))
    }

    @Test
    fun googleAccumulatesFinalsAndClosesAfterFinalize() {
        val a = GoogleTranscriptAssembler(json, "es-US")
        assertEquals("En el", a.onMessage("""{"type":"result","text":"En el","isFinal":false,"language":"es-US","endMs":500}""")?.text)
        assertEquals("En el principio", a.onMessage("""{"type":"result","text":"En el principio","isFinal":true,"endMs":900}""")?.text)
        assertEquals("En el principio era", a.onMessage("""{"type":"result","text":"era","isFinal":false,"endMs":1100}""")?.text)
        a.onFinalizeSent()
        val f = a.onMessage("""{"type":"result","text":"era el Verbo","isFinal":true,"language":"es-US","endMs":1600}""")
        assertEquals(Hypothesis("En el principio era el Verbo", true, "es-US", 1600), f)
        a.onMessage("""{"type":"result","text":"y","isFinal":false,"endMs":1700}""")
        a.onFinalizeSent()
        assertEquals("y", a.flushIfFinalizing()?.text)
        assertNull(a.flushIfFinalizing())
    }
}
