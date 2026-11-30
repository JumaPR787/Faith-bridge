package com.faithbridge.v2.history

import com.faithbridge.v2.data.db.SegmentEntity
import com.faithbridge.v2.data.db.SessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TranscriptExporterTest {
    private val transcript = SessionTranscript(
        SessionEntity(id = 1, startedAt = 1_700_000_000_000, sourceLanguage = "es", targetLanguage = "en", title = "Dios es amor", segmentCount = 3),
        listOf(
            SegmentEntity(1, 1, "Dios es amor.", "God is love.", "es", 0),
            SegmentEntity(1, 2, "Amén.", null, "es", 0),
            SegmentEntity(1, 3, "Hallelujah!", "Hallelujah!", "en", 0),
        ),
    )
    private val labels = TranscriptExporter.Labels("Faith Bridge", "Fecha", "Idiomas", "Original", "Traducción")

    @Test
    fun textHasHeaderAndPairsAndSkipsMissingOrIdenticalTranslations() {
        val text = TranscriptExporter.toText(transcript, labels, Locale.ROOT)
        val lines = text.lines()
        assertEquals("Faith Bridge", lines[0])
        assertTrue(lines[1].startsWith("Fecha: "))
        assertEquals("Idiomas: es → en", lines[2])
        assertTrue(text.contains("Dios es amor.\n→ God is love.\n"))
        assertTrue(text.contains("Amén.\n\n"))
        assertTrue(!text.contains("→ Hallelujah!"))
    }

    @Test
    fun fileNameHasDateAndExtension() {
        assertTrue(Regex("""FaithBridge_\d{4}-\d{2}-\d{2}_\d{4}\.pdf""").matches(TranscriptExporter.fileName(transcript, "pdf")))
    }
}
