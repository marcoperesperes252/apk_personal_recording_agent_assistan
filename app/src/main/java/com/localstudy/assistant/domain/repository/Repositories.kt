package com.localstudy.assistant.domain.repository

import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.model.Document
import kotlinx.coroutines.flow.Flow

interface AudioRepository {

    fun observeRecordings(): Flow<List<Recording>>

    fun observeRecording(recordingId: String): Flow<Recording?>

    fun observeTranscript(recordingId: String): Flow<Transcript?>

    suspend fun saveRecording(recording: Recording)

    suspend fun updateStatus(recordingId: String, status: RecordingStatus)

    /** Intenta tomar la grabación para transcribirla; `false` si ya estaba en curso. */
    suspend fun tryMarkTranscribing(recordingId: String): Boolean

    suspend fun deleteRecording(recordingId: String)

    suspend fun saveTranscript(transcript: Transcript)
}

interface DocumentRepository {

    fun observeDocuments(): Flow<List<Document>>

    fun observeDocument(documentId: String): Flow<Document?>

    suspend fun saveDocument(document: Document)

    suspend fun deleteDocument(documentId: String)
}

interface QuizRepository {

    fun observeQuizzes(): Flow<List<Quiz>>

    fun observeQuizzesForDocument(documentId: String): Flow<List<Quiz>>

    suspend fun saveQuiz(quiz: Quiz)

    suspend fun deleteQuiz(quizId: String)

    suspend fun deleteQuizzesForDocument(documentId: String)
}
