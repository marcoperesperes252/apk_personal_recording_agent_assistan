package com.localstudy.assistant.engine

/**
 * Contrato del motor LLM local (llama.cpp vía JNI).
 *
 * `grammarPath` apunta a un archivo GBNF (por ejemplo `assets/grammars/quiz.gbnf`)
 * para forzar salida JSON válida. La implementación nativa se integra en el Milestone 5.
 */
interface LlamaEngine {

    suspend fun loadModel(path: String)

    suspend fun generate(
        prompt: String,
        systemPrompt: String? = null,
        grammarPath: String? = null,
        maxTokens: Int = 1024,
        temperature: Float = 0.7f,
        onToken: (String) -> Unit = {},
    ): GenerationResult

    fun release()
}

data class GenerationResult(
    val text: String,
)
