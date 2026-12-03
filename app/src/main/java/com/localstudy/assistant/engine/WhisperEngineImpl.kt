package com.localstudy.assistant.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementación de [WhisperEngine] sobre whisper.cpp (CPU, sin GPU).
 *
 * El contexto nativo se reutiliza entre transcripciones para no recargar los pesos
 * en cada archivo. [Mutex] serializa el acceso porque `whisper_full` no es seguro
 * sobre el mismo contexto desde varios hilos.
 */
@Singleton
class WhisperEngineImpl @Inject constructor() : WhisperEngine {

    private val mutex = Mutex()
    private var contextPtr: Long = 0L
    private var loadedPath: String? = null
    private var loadedLanguage: String = "es"

    override suspend fun loadModel(path: String, language: String) {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (contextPtr != 0L && loadedPath == path && loadedLanguage == language) {
                    return@withLock
                }
                releaseInternal()
                val pointer = NativeWhisper.nativeInit(path)
                if (pointer == 0L) {
                    throw IllegalStateException("No se pudo cargar el modelo Whisper")
                }
                contextPtr = pointer
                loadedPath = path
                loadedLanguage = language
            }
        }
    }

    override suspend fun transcribe(
        wavPath: String,
        onProgress: (Float) -> Unit,
    ): TranscriptionResult {
        onProgress(0f)
        val result = withContext(Dispatchers.Default) {
            mutex.withLock {
                val pointer = contextPtr
                if (pointer == 0L) {
                    throw IllegalStateException("El modelo Whisper no está cargado")
                }
                val raw = NativeWhisper.nativeTranscribe(
                    contextPtr = pointer,
                    wavPath = wavPath,
                    language = loadedLanguage,
                    threads = threadCount(),
                    progressListener = WhisperProgressListener { value ->
                        onProgress(value.coerceIn(0f, 1f))
                    },
                )
                if (raw.startsWith(ERROR_PREFIX)) {
                    throw IllegalStateException(raw.removePrefix(ERROR_PREFIX))
                }
                parse(raw)
            }
        }
        onProgress(1f)
        return result
    }

    override fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        if (contextPtr != 0L) {
            NativeWhisper.nativeFree(contextPtr)
            contextPtr = 0L
        }
        loadedPath = null
    }

    private fun parse(raw: String): TranscriptionResult {
        val lines = raw.lineSequence().toList()
        val language = lines.firstOrNull()?.trim().orEmpty().ifEmpty { loadedLanguage }
        val segments = lines.drop(1).mapNotNull { line ->
            val parts = line.split('\t', limit = 3)
            if (parts.size < 3) return@mapNotNull null
            val start = parts[0].toLongOrNull() ?: return@mapNotNull null
            val end = parts[1].toLongOrNull() ?: return@mapNotNull null
            val text = parts[2].trim()
            if (text.isEmpty()) null else Segment(start, end, text)
        }
        val fullText = segments.joinToString(" ") { it.text }.trim()
        return TranscriptionResult(
            text = fullText,
            segments = segments,
            language = language,
        )
    }

    private fun threadCount(): Int =
        Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_THREADS)

    private companion object {
        const val ERROR_PREFIX = "ERROR:"
        const val MAX_THREADS = 4
    }
}
