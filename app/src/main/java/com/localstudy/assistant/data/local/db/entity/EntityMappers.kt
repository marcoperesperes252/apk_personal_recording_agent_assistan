package com.localstudy.assistant.data.local.db.entity

import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.domain.model.QuizQuestion
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.model.TranscriptSegment
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val quizJson = Json { ignoreUnknownKeys = true }

fun RecordingEntity.toDomain(): Recording = Recording(
    id = id,
    title = title,
    createdAt = createdAt,
    durationMs = durationMs,
    audioPath = audioPath,
    status = status,
)

fun Recording.toEntity(): RecordingEntity = RecordingEntity(
    id = id,
    title = title,
    createdAt = createdAt,
    durationMs = durationMs,
    audioPath = audioPath,
    status = status,
)

fun TranscriptEntity.toDomain(segments: List<SegmentEntity>): Transcript = Transcript(
    id = id,
    recordingId = recordingId,
    language = language,
    fullText = fullText,
    segments = segments
        .sortedBy { it.startMs }
        .map { TranscriptSegment(startMs = it.startMs, endMs = it.endMs, text = it.text) },
    summary = summary,
)

fun Transcript.toEntity(): TranscriptEntity = TranscriptEntity(
    id = id,
    recordingId = recordingId,
    fullText = fullText,
    language = language,
    summary = summary,
)

fun Transcript.toSegmentEntities(): List<SegmentEntity> = segments.map {
    SegmentEntity(
        transcriptId = id,
        startMs = it.startMs,
        endMs = it.endMs,
        text = it.text,
    )
}

fun DocumentEntity.toDomain(): Document = Document(
    id = id,
    title = title,
    pdfPath = pdfPath,
    importedAt = importedAt,
    text = text,
    pageCount = pageCount,
)

fun Document.toEntity(): DocumentEntity = DocumentEntity(
    id = id,
    title = title,
    pdfPath = pdfPath,
    importedAt = importedAt,
    text = text,
    pageCount = pageCount,
)

fun QuizEntity.toDomain(): Quiz {
    val questions = runCatching {
        quizJson.decodeFromString(ListSerializer(QuizQuestionDto.serializer()), questionsJson)
    }.getOrDefault(emptyList())
    val sourceIds = runCatching {
        quizJson.decodeFromString(ListSerializer(String.serializer()), documentIdsJson)
    }.getOrDefault(emptyList())
        .ifEmpty { listOf(documentId) }

    return Quiz(
        id = id,
        documentId = documentId,
        createdAt = createdAt,
        questions = questions.map { it.toDomain() },
        documentIds = sourceIds,
    )
}

fun Quiz.toEntity(): QuizEntity {
    val dto = questions.map { it.toDto() }
    val sourceIds = documentIds.ifEmpty { listOf(documentId) }
    return QuizEntity(
        id = id,
        documentId = documentId,
        createdAt = createdAt,
        questionsJson = quizJson.encodeToString(ListSerializer(QuizQuestionDto.serializer()), dto),
        documentIdsJson = quizJson.encodeToString(ListSerializer(String.serializer()), sourceIds),
    )
}

private fun QuizQuestionDto.toDomain(): QuizQuestion = QuizQuestion(
    question = question,
    options = options,
    correctIndex = correctIndex,
    explanation = explanation,
)

private fun QuizQuestion.toDto(): QuizQuestionDto = QuizQuestionDto(
    question = question,
    options = options,
    correctIndex = correctIndex,
    explanation = explanation,
)
