package com.localstudy.assistant.engine

/**
 * Contrato del motor de transcripción offline (whisper.cpp vía JNI).
 *
 * La implementación nativa se integra en el Milestone 4. La interfaz se fija ya para
 * que los casos de uso y sus tests no dependan de detalles del bridge C++.
 */
interface WhisperEngine {

    suspend fun loadModel(path: String, language: String = "es")

    suspend fun transcribe(
        wavPath: String,
        onProgress: (Float) -> Unit = {},
    ): TranscriptionResult

    fun release()
}

data class TranscriptionResult(
    val text: String,
    val segments: List<Segment>,
    val language: String,
)

data class Segment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)
