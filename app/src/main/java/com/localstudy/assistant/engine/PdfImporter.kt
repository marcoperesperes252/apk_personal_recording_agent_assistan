package com.localstudy.assistant.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ImportedPdf(
    val file: File,
    val displayName: String,
    val pageCount: Int,
    val text: String,
)

@Singleton
class PdfImporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun import(uri: Uri): ImportedPdf = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri)
        val outputDir = File(context.filesDir, DOCUMENTS_DIR).apply { mkdirs() }
        val output = File(outputDir, "${UUID.randomUUID()}.pdf")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                output.outputStream().use { stream -> input.copyTo(stream) }
            } ?: throw IllegalArgumentException("No se pudo abrir el PDF seleccionado")

            PDFBoxResourceLoader.init(context)
            val text: String
            val pages: Int
            PDDocument.load(output).use { document ->
                pages = document.numberOfPages
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                text = stripper.getText(document)
                    .replace(Regex("[ \\t]+"), " ")
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
            }
            if (text.isBlank()) {
                throw IllegalArgumentException(
                    "El PDF no contiene texto seleccionable. " +
                        "Si es un escaneo, primero hay que aplicar OCR.",
                )
            }
            ImportedPdf(
                file = output,
                displayName = displayName,
                pageCount = pages,
                text = text.take(MAX_TEXT_CHARS),
            )
        } catch (error: Exception) {
            output.delete()
            throw error
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val name = cursor.getString(index)?.trim().orEmpty()
                        if (name.isNotEmpty()) return name.substringBeforeLast('.').ifBlank { name }
                    }
                }
            }
        } catch (_: Exception) {
            // Si el proveedor no expone el nombre se usa uno genérico.
        }
        return "Documento PDF"
    }

    private companion object {
        const val DOCUMENTS_DIR = "documents"
        const val MAX_TEXT_CHARS = 1_500_000
    }
}
