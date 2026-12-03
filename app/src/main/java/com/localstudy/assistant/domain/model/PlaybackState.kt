package com.localstudy.assistant.domain.model

/**
 * Estado del reproductor de grabaciones.
 *
 * Solo puede haber una grabación activa a la vez; [recordingId] identifica cuál es.
 * La posición y la duración se expresan en milisegundos para pintar la barra de avance.
 */
data class PlaybackState(
    val recordingId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
) {
    /** Indica si esta grabación concreta es la que está cargada en el reproductor. */
    fun isActiveFor(id: String): Boolean = recordingId == id
}
