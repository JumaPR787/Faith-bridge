package com.faithbridge.v2.history

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Exporta una sesión a TXT o PDF. Las etiquetas vienen de la interfaz (español o inglés). */
object TranscriptExporter {

    data class Labels(val title: String, val date: String, val languages: String, val original: String, val translation: String)

    fun fileName(transcript: SessionTranscript, extension: String): String {
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm").withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(transcript.session.startedAt))
        return "FaithBridge_$date.$extension"
    }

    private fun formatDate(millis: Long, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(millis))

    /** Texto plano: encabezado y, por cada frase, el original y su traducción. */
    fun toText(transcript: SessionTranscript, labels: Labels, locale: Locale = Locale.getDefault()): String = buildString {
        val s = transcript.session
        appendLine(labels.title)
        appendLine("${labels.date}: ${formatDate(s.startedAt, locale)}")
        appendLine("${labels.languages}: ${s.sourceLanguage} → ${s.targetLanguage}")
        appendLine()
        transcript.segments.forEach { seg ->
            appendLine(seg.sourceText)
            seg.translatedText?.takeIf { it.isNotBlank() && it != seg.sourceText }?.let { appendLine("→ $it") }
            appendLine()
        }
    }

    fun writeText(transcript: SessionTranscript, labels: Labels, out: OutputStream) {
        out.write(toText(transcript, labels).toByteArray(Charsets.UTF_8))
    }

    /** PDF A4 con paginación: original en gris, traducción en negro. */
    fun writePdf(transcript: SessionTranscript, labels: Labels, out: OutputStream, locale: Locale = Locale.getDefault()) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 48
        val width = pageWidth - 2 * margin
        val titlePaint = TextPaint().apply { isAntiAlias = true; textSize = 18f; typeface = Typeface.DEFAULT_BOLD }
        val metaPaint = TextPaint().apply { isAntiAlias = true; textSize = 10f; color = 0xFF555555.toInt() }
        val sourcePaint = TextPaint().apply { isAntiAlias = true; textSize = 11f; color = 0xFF555555.toInt() }
        val targetPaint = TextPaint().apply { isAntiAlias = true; textSize = 12.5f; color = 0xFF000000.toInt() }

        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            y = margin.toFloat()
        }

        fun draw(text: String, paint: TextPaint, spacingAfter: Float) {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.15f)
                .build()
            // Se parte por líneas para que un párrafo largo pueda seguir en la página siguiente.
            for (line in 0 until layout.lineCount) {
                val lineHeight = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                if (page == null || y + lineHeight > pageHeight - margin) newPage()
                val canvas = page!!.canvas
                canvas.save()
                canvas.translate(margin.toFloat(), y - layout.getLineTop(line))
                canvas.clipRect(0f, layout.getLineTop(line).toFloat(), width.toFloat(), layout.getLineBottom(line).toFloat())
                layout.draw(canvas)
                canvas.restore()
                y += lineHeight
            }
            y += spacingAfter
        }

        val s = transcript.session
        draw(labels.title, titlePaint, 4f)
        draw("${labels.date}: ${formatDate(s.startedAt, locale)}   ·   ${labels.languages}: ${s.sourceLanguage} → ${s.targetLanguage}", metaPaint, 16f)
        transcript.segments.forEach { seg ->
            draw(seg.sourceText, sourcePaint, 2f)
            seg.translatedText?.takeIf { it.isNotBlank() && it != seg.sourceText }?.let { draw(it, targetPaint, 0f) }
            y += 10f
        }
        page?.let { doc.finishPage(it) }
        doc.writeTo(out)
        doc.close()
    }
}
