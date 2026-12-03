package com.localstudy.assistant.data.local.db.entity

import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.domain.model.QuizQuestion
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.model.TranscriptSegment
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EntityMappersTest {

    @Test
    fun `recording round trip preserves every field`() {
        val recording = Recording(
            id = "rec-1",
            title = "Clase de cálculo",
            createdAt = 1_700_000_000_000L,
            durationMs = 90_000L,
            audioPath = "/data/rec-1.wav",
            status = RecordingStatus.RECORDED,
        )

        val restored = recording.toEntity().toDomain()

        assertEquals(recording, restored)
    }

    @Test
    fun `transcript mapping sorts segments by start time`() {
        val entity = TranscriptEntity(
            id = "tr-1",
            recordingId = "rec-1",
            fullText = "Hola. Adiós.",
            language = "es",
        )
        val segments = listOf(
            SegmentEntity(id = 1, transcriptId = "tr-1", startMs = 4_000, endMs = 5_000, text = "Adiós."),
            SegmentEntity(id = 2, transcriptId = "tr-1", startMs = 0, endMs = 3_000, text = "Hola."),
        )

        val transcript = entity.toDomain(segments)

        assertEquals(listOf(0L, 4_000L), transcript.segments.map { it.startMs })
        assertEquals(listOf("Hola.", "Adiós."), transcript.segments.map { it.text })
    }

    @Test
    fun `transcript segments are rebuilt with the transcript id`() {
        val transcript = Transcript(
            id = "tr-1",
            recordingId = "rec-1",
            language = "es",
            fullText = "Hola.",
            segments = listOf(TranscriptSegment(startMs = 0, endMs = 1_000, text = "Hola.")),
        )

        val entities = transcript.toSegmentEntities()

        assertEquals(1, entities.size)
        assertEquals("tr-1", entities.single().transcriptId)
        assertEquals("Hola.", entities.single().text)
    }

    @Test
    fun `quiz round trip preserves the question list`() {
        val quiz = Quiz(
            id = "quiz-1",
            documentId = "doc-1",
            createdAt = 1_700_000_000_000L,
            questions = listOf(
                QuizQuestion(
                    question = "¿Cuál es la capital de Francia?",
                    options = listOf("París", "Lyon", "Niza", "Burdeos"),
                    correctIndex = 0,
                    explanation = "París es la capital de Francia.",
                ),
                QuizQuestion(
                    question = "¿Cuánto es 2 + 2?",
                    options = listOf("3", "4", "5", "6"),
                    correctIndex = 1,
                    explanation = "2 + 2 = 4.",
                ),
            ),
        )

        val restored = quiz.toEntity().toDomain()

        assertEquals(quiz, restored)
    }

    @Test
    fun `quiz round trip preserves all source document ids`() {
        val quiz = Quiz(
            id = "quiz-multi",
            documentId = "doc-1",
            createdAt = 1L,
            questions = emptyList(),
            documentIds = listOf("doc-1", "doc-2", "doc-3"),
        )

        val restored = quiz.toEntity().toDomain()

        assertEquals(listOf("doc-1", "doc-2", "doc-3"), restored.documentIds)
    }

    @Test
    fun `invalid quiz json degrades to an empty question list`() {
        val entity = QuizEntity(
            id = "quiz-1",
            documentId = "doc-1",
            createdAt = 1L,
            questionsJson = "{esto no es json",
        )

        val quiz = entity.toDomain()

        assertTrue(quiz.questions.isEmpty())
    }

    @Test
    fun `document round trip preserves every field`() {
        val document = Document(
            id = "doc-1",
            title = "Apuntes de historia",
            pdfPath = "/data/doc-1.pdf",
            importedAt = 1_700_000_000_000L,
        )

        assertEquals(document, document.toEntity().toDomain())
    }
}
