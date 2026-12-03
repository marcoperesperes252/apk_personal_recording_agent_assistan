package com.localstudy.assistant.ui.screen.quiz

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.domain.repository.DocumentRepository
import com.localstudy.assistant.domain.repository.QuizRepository
import com.localstudy.assistant.engine.QuizGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class QuizViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val quizRepository: QuizRepository,
    private val generator: QuizGenerator,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val documentIds: List<String> =
        savedStateHandle.get<String>("documentIds")
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?: savedStateHandle.get<String>("documentId")
                ?.let(::listOf)
                .orEmpty()

    val documentId: String? = documentIds.firstOrNull()

    val documents: StateFlow<List<Document>> = documentRepository.observeDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val document: StateFlow<Document?> = documentId
        ?.let { id ->
            documentRepository.observeDocument(id)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        }
        ?: MutableStateFlow<Document?>(null)

    private val _quiz = MutableStateFlow<Quiz?>(null)
    val quiz: StateFlow<Quiz?> = _quiz.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _answers = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val answers: StateFlow<Map<Int, Int>> = _answers.asStateFlow()

    private val _submitted = MutableStateFlow(false)
    val submitted: StateFlow<Boolean> = _submitted.asStateFlow()

    init {
        val ids = documentIds
        if (ids.isNotEmpty()) {
            viewModelScope.launch {
                if (ids.size == 1) {
                    val existing = quizRepository.observeQuizzesForDocument(ids.first()).first()
                    if (existing.isNotEmpty()) {
                        _quiz.value = existing.first()
                    } else {
                        val current = documentRepository.observeDocument(ids.first()).first()
                        if (current != null) generateFor(listOf(current))
                    }
                } else {
                    val selected = selectedDocuments(ids)
                    if (selected.size != ids.size) {
                        _error.value = "Alguno de los documentos seleccionados ya no existe."
                    } else if (selected.any { it.text.isBlank() }) {
                        _error.value = "Uno de los PDFs no tiene texto extraíble. " +
                            "Quita ese documento o importa un PDF digital."
                    } else {
                        generateFor(selected)
                    }
                }
            }
        }
    }

    fun generate() {
        if (_isGenerating.value) return
        viewModelScope.launch {
            val selected = selectedDocuments(documentIds)
            if (selected.isEmpty()) return@launch
            if (selected.size != documentIds.size) {
                _error.value = "Alguno de los documentos seleccionados ya no existe."
                return@launch
            }
            generateFor(selected)
        }
    }

    fun selectAnswer(questionIndex: Int, optionIndex: Int) {
        if (_submitted.value) return
        _answers.value = _answers.value + (questionIndex to optionIndex)
    }

    fun submit() {
        val current = _quiz.value ?: return
        if (_answers.value.size < current.questions.size) return
        _submitted.value = true
    }

    fun restart() {
        _answers.value = emptyMap()
        _submitted.value = false
    }

    fun newQuiz() {
        if (_isGenerating.value) return
        restart()
        _quiz.value = null
        viewModelScope.launch {
            val selected = selectedDocuments(documentIds)
            if (selected.size != documentIds.size) {
                _error.value = "Alguno de los documentos seleccionados ya no existe."
            } else if (selected.isNotEmpty()) {
                generateFor(selected)
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private suspend fun selectedDocuments(ids: List<String>): List<Document> {
        val byId = documentRepository.observeDocuments().first().associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    private suspend fun generateFor(documents: List<Document>) {
        val usable = documents.filter { it.text.isNotBlank() }
        if (usable.isEmpty()) {
            _error.value = "Los documentos no tienen texto. Importa PDFs digitales."
            return
        }
        if (usable.size != documents.size) {
            _error.value = "Uno de los PDFs no tiene texto extraíble. " +
                "Quita ese documento o importa un PDF digital."
            return
        }
        _isGenerating.value = true
        _error.value = null
        try {
            // El generador recibe únicamente el texto de los PDFs seleccionados.
            // Nunca usa conocimiento externo ni completa datos que no estén allí.
            val sourceText = usable.joinToString(separator = "\n\n") { it.text }
            val questions = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                generator.generate(sourceText, count = 5)
            }
            if (questions.isEmpty()) {
                _error.value = "No hay suficiente texto explícito para generar preguntas."
                return
            }
            val quiz = Quiz(
                id = UUID.randomUUID().toString(),
                documentId = usable.first().id,
                createdAt = System.currentTimeMillis(),
                questions = questions,
                documentIds = usable.map { it.id },
            )
            quizRepository.saveQuiz(quiz)
            _quiz.value = quiz
            restart()
        } catch (error: Exception) {
            _error.value = error.message ?: "No se pudo generar el cuestionario"
        } finally {
            _isGenerating.value = false
        }
    }
}
