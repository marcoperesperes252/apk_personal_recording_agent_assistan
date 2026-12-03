package com.localstudy.assistant.data.local.model

/** Familia de un modelo descargable. */
enum class ModelType {
    /** Transcripción de voz (whisper.cpp). */
    STT,

    /** Modelo de lenguaje para resúmenes y cuestionarios (llama.cpp). */
    LLM,

    /** Voz sintética (Piper). */
    TTS_VOICE,

    /** Detección de actividad de voz (Silero VAD). */
    VAD,
}

/**
 * Descripción de un modelo descargable.
 *
 * @param id identificador estable usado en las preferencias y en las claves de DataStore.
 * @param url origen del fichero. Debe permitir descarga directa sin autenticación.
 * @param sizeBytes tamaño exacto del fichero; se usa para la barra de progreso.
 * @param sha256 suma de comprobación del fichero completo.
 */
data class ModelSpec(
    val id: String,
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    val type: ModelType,
    val minRamGb: Int,
    val recommendedRamGb: Int = minRamGb,
    val recommendedCores: Int = 2,
    val license: String,
    val description: String = "",
) {
    /** Nombre con el que se guarda el fichero dentro de la carpeta de modelos. */
    val fileName: String get() = url.substringAfterLast('/').substringBefore('?')
}

/**
 * Estado de un modelo dentro de la app.
 *
 * [Paused] representa una descarga detenida a la mitad: el fichero parcial se conserva
 * y la siguiente descarga continúa desde donde se quedó.
 */
sealed interface ModelState {

    /** El modelo no está en el dispositivo. */
    data object NotDownloaded : ModelState

    /** Descarga en curso. */
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : ModelState {
        val progress: Float
            get() = if (totalBytes <= 0) 0f else (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
    }

    /** Descarga detenida; se puede reanudar. */
    data class Paused(val bytesDownloaded: Long) : ModelState

    /** El fichero está descargado y se está comprobando su suma SHA-256. */
    data object Verifying : ModelState

    /** El modelo está instalado y verificado. */
    data class Downloaded(val path: String, val sizeBytes: Long) : ModelState

    /** La descarga o la verificación falló. */
    data class Failed(val reason: String) : ModelState
}
