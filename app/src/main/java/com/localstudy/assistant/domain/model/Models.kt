package com.localstudy.assistant.domain.model

/** Estado del ciclo de vida de una grabación dentro del pipeline local. */
enum class RecordingStatus {
    /** Audio capturado en disco, aún sin transcribir. */
    RECORDED,

    /** Whisper está procesando el audio en este momento. */
    TRANSCRIBING,

    /** Whisper terminó y la transcripción está persistida. */
    TRANSCRIBED,

    /** El LLM local generó el resumen y las tareas. */
    SUMMARIZED,

    /** Cualquier paso del pipeline falló; el audio se conserva. */
    ERROR,
}

data class Recording(
    val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioPath: String,
    val status: RecordingStatus,
)

data class TranscriptSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class Transcript(
    val id: String,
    val recordingId: String,
    val language: String,
    val fullText: String,
    val segments: List<TranscriptSegment>,
    val summary: String = "",
)

data class Document(
    val id: String,
    val title: String,
    val pdfPath: String,
    val importedAt: Long,
    val text: String = "",
    val pageCount: Int = 0,
)

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
)

data class Quiz(
    val id: String,
    val documentId: String,
    val createdAt: Long,
    val questions: List<QuizQuestion>,
    /** Documentos usados como fuente. Puede haber uno o varios PDFs. */
    val documentIds: List<String> = listOf(documentId),
)
