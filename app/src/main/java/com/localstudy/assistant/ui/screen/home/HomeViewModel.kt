package com.localstudy.assistant.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.domain.repository.DocumentRepository
import com.localstudy.assistant.domain.repository.QuizRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val recordings: Int = 0,
    val documents: Int = 0,
    val quizzes: Int = 0,
    val error: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    audioRepository: AudioRepository,
    documentRepository: DocumentRepository,
    quizRepository: QuizRepository,
) : ViewModel() {

    val state: StateFlow<HomeUiState> = combine(
        audioRepository.observeRecordings(),
        documentRepository.observeDocuments(),
        quizRepository.observeQuizzes(),
    ) { recordings, documents, quizzes ->
        HomeUiState(
            isLoading = false,
            recordings = recordings.size,
            documents = documents.size,
            quizzes = quizzes.size,
        )
    }
        .catch { throwable ->
            emit(
                HomeUiState(
                    isLoading = false,
                    error = throwable.message ?: "No se pudo cargar el resumen.",
                ),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(isLoading = true),
        )
}
