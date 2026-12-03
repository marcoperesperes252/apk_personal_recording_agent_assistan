package com.localstudy.assistant.data.local.model

/**
 * Catálogo de modelos que la app puede descargar.
 *
 * Las URLs apuntan a ficheros públicos de Hugging Face con descarga directa (sin
 * autenticación) y cada entrada lleva el SHA-256 y el tamaño exacto del fichero,
 * comprobados contra la API de Hugging Face. La app verifica la suma tras descargar,
 * de modo que un fichero corrupto o truncado nunca se instala.
 */
object ModelCatalog {

    /** Modelo de transcripción más ligero; suficiente para reuniones en español. */
    val WHISPER_TINY = ModelSpec(
        id = "whisper-tiny",
        name = "Whisper Tiny (multilingüe)",
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin",
        sizeBytes = 77_691_713,
        sha256 = "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21",
        type = ModelType.STT,
        minRamGb = 2,
        recommendedRamGb = 2,
        recommendedCores = 2,
        license = "MIT",
        description = "Transcripción de voz multilingüe. El más ligero y rápido.",
    )

    /** Modelo de transcripción con mejor precisión. */
    val WHISPER_BASE = ModelSpec(
        id = "whisper-base",
        name = "Whisper Base (multilingüe)",
        url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin",
        sizeBytes = 147_951_465,
        sha256 = "60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe",
        type = ModelType.STT,
        minRamGb = 3,
        recommendedRamGb = 4,
        recommendedCores = 4,
        license = "MIT",
        description = "Transcripción de voz multilingüe. Mejor precisión que Tiny.",
    )

    /** LLM pequeño, suficiente para resúmenes cortos. */
    val QWEN_0_5B = ModelSpec(
        id = "qwen2.5-0.5b-q4",
        name = "Qwen 2.5 0.5B Instruct (Q4_K_M)",
        url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/" +
            "qwen2.5-0.5b-instruct-q4_k_m.gguf",
        sizeBytes = 491_400_032,
        sha256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",
        type = ModelType.LLM,
        minRamGb = 3,
        recommendedRamGb = 6,
        recommendedCores = 6,
        license = "Apache-2.0",
        description = "Resúmenes y generación de cuestionarios. El más ligero.",
    )

    /** LLM mediano, recomendado para resúmenes de reuniones largas. */
    val QWEN_1_5B = ModelSpec(
        id = "qwen2.5-1.5b-q4",
        name = "Qwen 2.5 1.5B Instruct (Q4_K_M)",
        url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/" +
            "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        sizeBytes = 1_117_320_736,
        sha256 = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
        type = ModelType.LLM,
        minRamGb = 4,
        recommendedRamGb = 8,
        recommendedCores = 8,
        license = "Apache-2.0",
        description = "Mejor calidad de resumen a costa de más memoria.",
    )

    /** Alternativa con licencia de Gemma Terms of Use. */
    val GEMMA_3_1B = ModelSpec(
        id = "gemma-3-1b-q4",
        name = "Gemma 3 1B Instruct (Q4_K_M)",
        url = "https://huggingface.co/bartowski/google_gemma-3-1b-it-GGUF/resolve/main/" +
            "google_gemma-3-1b-it-Q4_K_M.gguf",
        sizeBytes = 806_058_496,
        sha256 = "12bf0fff8815d5f73a3c9b586bd8fee8e7b248c935de70dec367679873d0f29d",
        type = ModelType.LLM,
        minRamGb = 5,
        recommendedRamGb = 8,
        recommendedCores = 8,
        license = "Gemma Terms of Use",
        description = "Alternativa a Qwen con licencia de Gemma, no Apache/MIT.",
    )

    /** Voz sintética en español de México. */
    val PIPER_ES_MX = ModelSpec(
        id = "piper-es-mx-claude",
        name = "Piper Voz ES-MX (claude, calidad alta)",
        url = "https://huggingface.co/rhasspy/piper-voices/resolve/main/" +
            "es/es_MX/claude/high/es_MX-claude-high.onnx",
        sizeBytes = 63_122_309,
        sha256 = "3ef40a71ea63852cd8ab7e6fa7d2ecdcfa67a0b47c9c48e3f10e02ee02083ea0",
        type = ModelType.TTS_VOICE,
        minRamGb = 2,
        recommendedRamGb = 2,
        recommendedCores = 2,
        license = "MIT",
        description = "Voz sintética en español de México para el asistente de voz.",
    )

    /** Configuración JSON que acompaña a la voz de Piper. */
    val PIPER_ES_MX_CONFIG = ModelSpec(
        id = "piper-es-mx-claude-config",
        name = "Piper ES-MX (configuración de la voz)",
        url = "https://huggingface.co/rhasspy/piper-voices/resolve/main/" +
            "es/es_MX/claude/high/es_MX-claude-high.onnx.json",
        sizeBytes = 4_963,
        sha256 = "1afc81f703c0e4cb3b4d7c0dca096b8b54a98806807f0170cf5eb5557723c12d",
        type = ModelType.TTS_VOICE,
        minRamGb = 2,
        recommendedRamGb = 2,
        recommendedCores = 2,
        license = "MIT",
        description = "Parámetros de la voz Piper. Necesario para usarla.",
    )

    /** Detector de actividad de voz. */
    val SILERO_VAD = ModelSpec(
        id = "silero-vad",
        name = "Silero VAD (ONNX)",
        url = "https://huggingface.co/onnx-community/silero-vad/resolve/main/onnx/model.onnx",
        sizeBytes = 2_243_022,
        sha256 = "a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808",
        type = ModelType.VAD,
        minRamGb = 2,
        recommendedRamGb = 2,
        recommendedCores = 2,
        license = "MIT",
        description = "Detecta cuándo hay voz para cortar los turnos del asistente.",
    )

    /** Todos los modelos del catálogo, en el orden en que se muestran en Ajustes. */
    val entries: List<ModelSpec> = listOf(
        WHISPER_TINY,
        WHISPER_BASE,
        QWEN_0_5B,
        QWEN_1_5B,
        GEMMA_3_1B,
        PIPER_ES_MX,
        PIPER_ES_MX_CONFIG,
        SILERO_VAD,
    )

    /** Busca un modelo por su identificador. */
    fun byId(id: String): ModelSpec? = entries.firstOrNull { it.id == id }
}

