package com.localstudy.assistant.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.Transcript
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WordTranscriptExporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val sequenceLock = Any()

    suspend fun export(recording: Recording, transcript: Transcript): Uri =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
            val dateKey = SimpleDateFormat(DATE_KEY_PATTERN, Locale.US)
                .format(Date(recording.createdAt))
            val sequence = nextSequence(dateKey)
            val file = File(directory, "Minuta ${sequence}_$dateKey.docx")
            FileOutputStream(file).use { output ->
                ZipOutputStream(output).use { zip ->
                    putEntry(zip, "[Content_Types].xml", contentTypes())
                    putEntry(zip, "_rels/.rels", rootRelationships())
                    putEntry(zip, "docProps/core.xml", coreProperties(recording, sequence, dateKey))
                    putEntry(zip, "docProps/app.xml", appProperties())
                    putEntry(zip, "word/_rels/document.xml.rels", documentRelationships())
                    putEntry(zip, "word/styles.xml", styles())
                    putEntry(
                        zip,
                        "word/document.xml",
                        document(recording, transcript, sequence),
                    )
                }
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
        }

    private fun nextSequence(dateKey: String): Int = synchronized(sequenceLock) {
        val preferences = context.getSharedPreferences(SEQUENCE_PREFS, Context.MODE_PRIVATE)
        val saved = preferences.getInt(dateKey, 0)
        val existing = File(context.cacheDir, EXPORTS_DIR)
            .listFiles()
            ?.mapNotNull { file -> sequenceFromName(file.name, dateKey) }
            ?.maxOrNull()
            ?: 0
        val next = maxOf(saved, existing) + 1
        preferences.edit().putInt(dateKey, next).apply()
        next
    }

    private fun sequenceFromName(name: String, dateKey: String): Int? {
        val suffix = "_$dateKey.docx"
        if (!name.startsWith("Minuta ") || !name.endsWith(suffix)) return null
        return name.removePrefix("Minuta ").removeSuffix(suffix).toIntOrNull()
    }

    private fun putEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun document(
        recording: Recording,
        transcript: Transcript,
        sequence: Int,
    ): String = buildString {
        append(XML_HEADER)
        append("<w:document xmlns:w=\"$WORD_NS\"><w:body>")
        append(paragraph("Minuta $sequence", style = "Title", bold = true, size = 36))
        append(
            paragraph(
                "Fecha: ${formatDate(recording.createdAt)} · " +
                    "Duración: ${formatDuration(recording.durationMs)} · " +
                    "Idioma: ${transcript.language}",
                italic = true,
                size = 20,
            ),
        )
        append(paragraph("Resumen de la reuni\u00f3n", style = "Heading1", bold = true, size = 28))
        val summary = transcript.summary.ifBlank {
            "Todav\u00eda no hay un resumen disponible para esta grabaci\u00f3n."
        }
        summary.lineSequence().forEach { line ->
            append(paragraph(line, size = 22))
        }
        append("</w:body></w:document>")
    }

    private fun paragraph(
        text: String,
        style: String? = null,
        bold: Boolean = false,
        italic: Boolean = false,
        size: Int? = null,
    ): String {
        if (text.isBlank()) return "<w:p/>"
        val properties = buildString {
            if (style != null) append("<w:pStyle w:val=\"$style\"/>")
        }
        val runProperties = buildString {
            if (bold) append("<w:b/>")
            if (italic) append("<w:i/>")
            if (size != null) append("<w:sz w:val=\"$size\"/>")
        }
        val textXml = escapeXml(text)
        return buildString {
            append("<w:p>")
            if (properties.isNotEmpty()) append("<w:pPr>$properties</w:pPr>")
            append("<w:r>")
            if (runProperties.isNotEmpty()) append("<w:rPr>$runProperties</w:rPr>")
            append("<w:t xml:space=\"preserve\">$textXml</w:t>")
            append("</w:r></w:p>")
        }
    }

    private fun escapeXml(value: String): String = value
        .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun formatDate(timestamp: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))

    private fun formatDuration(milliseconds: Long): String {
        val totalSeconds = (milliseconds / 1_000).coerceAtLeast(0)
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
        }
    }

    private fun contentTypes(): String = XML_HEADER +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>" +
        "<Override PartName=\"/docProps/app.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>" +
        "</Types>"

    private fun rootRelationships(): String = XML_HEADER +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>" +
        "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties\" Target=\"docProps/app.xml\"/>" +
        "</Relationships>"

    private fun documentRelationships(): String = XML_HEADER +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
        "</Relationships>"

    private fun coreProperties(recording: Recording, sequence: Int, dateKey: String): String {
        val created = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .format(Date(recording.createdAt))
        return XML_HEADER +
            "<cp:coreProperties " +
            "xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:dcterms=\"http://purl.org/dc/terms/\" " +
            "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
            "<dc:title>Minuta $sequence — $dateKey</dc:title>" +
            "<dc:creator>MinutaAI</dc:creator>" +
            "<cp:lastModifiedBy>MinutaAI</cp:lastModifiedBy>" +
            "<dcterms:created xsi:type=\"dcterms:W3CDTF\">$created</dcterms:created>" +
            "</cp:coreProperties>"
    }

    private fun appProperties(): String = XML_HEADER +
        "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" " +
        "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">" +
        "<Application>MinutaAI</Application>" +
        "</Properties>"

    private fun styles(): String = XML_HEADER +
        "<w:styles xmlns:w=\"$WORD_NS\">" +
        "<w:docDefaults><w:rPrDefault><w:rPr>" +
        "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\"/>" +
        "<w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/>" +
        "</w:rPr></w:rPrDefault></w:docDefaults>" +
        "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\">" +
        "<w:name w:val=\"Normal\"/></w:style>" +
        "<w:style w:type=\"paragraph\" w:styleId=\"Title\">" +
        "<w:name w:val=\"Title\"/><w:basedOn w:val=\"Normal\"/>" +
        "<w:rPr><w:b/><w:sz w:val=\"36\"/></w:rPr></w:style>" +
        "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\">" +
        "<w:name w:val=\"heading 1\"/><w:basedOn w:val=\"Normal\"/>" +
        "<w:rPr><w:b/><w:sz w:val=\"28\"/></w:rPr></w:style>" +
        "</w:styles>"

    private companion object {
        const val EXPORTS_DIR = "exports"
        const val DATE_KEY_PATTERN = "yyyy-MM-dd"
        const val SEQUENCE_PREFS = "minuta_export_sequence"
        const val XML_HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
        const val WORD_NS =
            "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    }
}
