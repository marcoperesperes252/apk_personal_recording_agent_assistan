package com.localstudy.assistant.engine

/**
 * Recibe el avance de whisper.cpp mientras procesa el audio.
 *
 * El nombre del método (`onProgress`) se usa desde JNI; no debe renombrarse.
 */
internal fun interface WhisperProgressListener {
    fun onProgress(progress: Float)
}

/**
 * Puente JNI con whisper.cpp.
 *
 * La biblioteca nativa se carga la primera vez que se usa, de modo que los tests de
 * JVM que no tocan el motor no fallan por ausencia del `.so`.
 */
internal object NativeWhisper {

    init {
        System.loadLibrary("whisper_jni")
    }

    external fun nativeInit(modelPath: String): Long

    external fun nativeTranscribe(
        contextPtr: Long,
        wavPath: String,
        language: String,
        threads: Int,
        progressListener: WhisperProgressListener?,
    ): String

    external fun nativeFree(contextPtr: Long)
}
