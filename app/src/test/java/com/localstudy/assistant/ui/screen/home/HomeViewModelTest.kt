package com.localstudy.assistant.ui.screen.home

import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.domain.repository.DocumentRepository
import com.localstudy.assistant.domain.repository.QuizRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import app.cash.turbine.test
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `state exposes the counts coming from the repositories`() = runTest {
        val viewModel = HomeViewModel(
            audioRepository = FakeAudioRepository(
                flowOf(listOf(recording("rec-1"), recording("rec-2"))),
            ),
            documentRepository = FakeDocumentRepository(
                flowOf(listOf(document("doc-1"))),
            ),
            quizRepository = FakeQuizRepository(flowOf(emptyList())),
        )

        viewModel.state.test {
            val loaded = awaitItem()
            assertFalse(loaded.isLoading)
            assertEquals(2, loaded.recordings)
            assertEquals(1, loaded.documents)
            assertEquals(0, loaded.quizzes)
            assertNull(loaded.error)
        }
    }

    @Test
    fun `state exposes an error message when a repository fails`() = runTest {
        val viewModel = HomeViewModel(
            audioRepository = FakeAudioRepository(
                kotlinx.coroutines.flow.flow { throw IllegalStateException("Base de datos corrupta") },
            ),
            documentRepository = FakeDocumentRepository(flowOf(emptyList())),
            quizRepository = FakeQuizRepository(flowOf(emptyList())),
        )

        viewModel.state.test {
            val failed = awaitItem()
            assertFalse(failed.isLoading)
            assertEquals("Base de datos corrupta", failed.error)
        }
    }

    private fun recording(id: String) = Recording(
        id = id,
        title = "Grabación $id",
        createdAt = 0L,
        durationMs = 1_000L,
        audioPath = "/data/$id.wav",
        status = RecordingStatus.RECORDED,
    )

    private fun document(id: String) = Document(
        id = id,
        title = "Documento $id",
        pdfPath = "/data/$id.pdf",
        importedAt = 0L,
    )
}

private class FakeAudioRepository(
    private val recordings: Flow<List<Recording>>,
) : AudioRepository {
    override fun observeRecordings(): Flow<List<Recording>> = recordings

    override fun observeRecording(recordingId: String): Flow<Recording?> = flowOf(null)

    override fun observeTranscript(recordingId: String): Flow<Transcript?> = flowOf(null)

    override suspend fun saveRecording(recording: Recording) = Unit

    override suspend fun updateStatus(recordingId: String, status: RecordingStatus) = Unit

    override suspend fun tryMarkTranscribing(recordingId: String): Boolean = true

    override suspend fun deleteRecording(recordingId: String) = Unit

    override suspend fun saveTranscript(transcript: Transcript) = Unit
}

private class FakeDocumentRepository(
    private val documents: Flow<List<Document>>,
) : DocumentRepository {
    override fun observeDocuments(): Flow<List<Document>> = documents

    override fun observeDocument(documentId: String): Flow<Document?> = flowOf(null)

    override suspend fun saveDocument(document: Document) = Unit

    override suspend fun deleteDocument(documentId: String) = Unit
}

private class FakeQuizRepository(
    private val quizzes: Flow<List<Quiz>>,
) : QuizRepository {
    override fun observeQuizzes(): Flow<List<Quiz>> = quizzes

    override fun observeQuizzesForDocument(documentId: String): Flow<List<Quiz>> = quizzes

    override suspend fun saveQuiz(quiz: Quiz) = Unit

    override suspend fun deleteQuiz(quizId: String) = Unit

    override suspend fun deleteQuizzesForDocument(documentId: String) = Unit
}
