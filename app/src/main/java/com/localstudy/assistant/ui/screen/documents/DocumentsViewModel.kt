package com.localstudy.assistant.ui.screen.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.repository.DocumentRepository
import com.localstudy.assistant.domain.repository.QuizRepository
import com.localstudy.assistant.engine.PdfImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val repository: DocumentRepository,
    private val quizRepository: QuizRepository,
    private val pdfImporter: PdfImporter,
) : ViewModel() {

    val documents: StateFlow<List<Document>> = repository.observeDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun importDocument(uri: Uri) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _message.value = null
            try {
                val imported = pdfImporter.import(uri)
                repository.saveDocument(
                    Document(
                        id = UUID.randomUUID().toString(),
                        title = imported.displayName,
                        pdfPath = imported.file.absolutePath,
                        importedAt = System.currentTimeMillis(),
                        text = imported.text,
                        pageCount = imported.pageCount,
                    ),
                )
                _message.value = "PDF importado: ${imported.displayName}"
            } catch (error: Exception) {
                _message.value = error.message ?: "No se pudo importar el PDF"
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun deleteDocument(document: Document) {
        viewModelScope.launch {
            quizRepository.deleteQuizzesForDocument(document.id)
            repository.deleteDocument(document.id)
            runCatching { File(document.pdfPath).delete() }
            _message.value = "Documento eliminado: ${document.title}"
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
