package com.localstudy.assistant.domain.model

/**
 * Estado de la sesión de grabación, compartido entre el servicio en primer plano y la UI.
 *
 * El servicio es la única fuente de verdad: publica aquí los cambios y la pantalla los
 * observa, de modo que el temporizador y la forma de onda siguen vivos aunque la app
 * pase a segundo plano.
 */
sealed interface RecordingState {

    /** No hay ninguna grabación en curso. */
    data object Idle : RecordingState

    /** Grabación en curso. */
    data class Recording(
        val recordingId: String,
        val elapsedMs: Long,
        /** Nivel de audio normalizado entre 0 y 1. */
        val amplitude: Float,
        val outputPath: String,
    ) : RecordingState

    /** La grabación terminó y quedó persistida en Room. */
    data class Completed(
        val recordingId: String,
        val durationMs: Long,
        val outputPath: String,
    ) : RecordingState

    /** La grabación se interrumpió; el audio capturado hasta ese momento se conserva. */
    data class Error(val message: String) : RecordingState
}
