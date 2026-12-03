# Implementation Spec: App Android de Productividad Offline con IA Local

**Nombre clave del proyecto:** MinutaAI
**Versión del documento:** 1.0
**Objetivo:** Servir como especificación técnica ejecutable para un agente de codificación
(Claude Code, Cursor, Copilot Workspace, etc.) que construirá la aplicación desde cero.

## 1. Visión General del Producto

Una aplicación Android 100% offline (tras la descarga inicial de modelos) que funciona
como una secretaria de reuniones con IA para equipos y personas que necesitan tomar notas:

- Grabar reuniones, entrevistas o notas de voz y transcribirlas automáticamente.
- Resumir la transcripción y extraer tareas/notas con un LLM local.
- Importar documentos PDF y generar cuestionarios de verificación basados en su contenido.
- Interactuar por voz con un asistente local (VAD → STT → LLM → TTS).

**Principio rector:** Privacidad total. Ningún dato del usuario (audio, documentos, texto)
sale del dispositivo.

## 2. Stack Técnico

| Capa | Tecnología | Justificación |
| --- | --- | --- |
| Lenguaje | Kotlin | Estándar Android moderno |
| UI | Jetpack Compose | UI declarativa y moderna |
| Arquitectura | MVVM + Clean Architecture | Separación de responsabilidades |
| DI | Hilt | Estándar de Google |
| Async | Kotlin Coroutines + Flow | Manejo de tareas largas |
| Persistencia | Room + DataStore | Registros e historial + preferencias |
| STT | whisper.cpp vía JNI | Transcripción offline de alta calidad |
| LLM | llama.cpp vía JNI | Motor universal de modelos GGUF |
| TTS | Piper TTS (ONNX Runtime) | Ligero (~14 MB por voz) |
| VAD | Silero VAD (ONNX, ~2 MB) | Detección de actividad de voz |
| PDF | PDFBox-Android | Extracción de texto sin nube |
| Gramática JSON | GBNF de llama.cpp | Salida estructurada garantizada |
| Descargas | WorkManager + OkHttp | Descargas reanudables |
| Testing | JUnit5 + Turbine + MockK | Cobertura unitaria y de flujos |

**SDK Configuración (build.gradle.kts):**

```kotlin
android {
    compileSdk = 35
    defaultConfig {
        minSdk = 26          // Android 8.0
        targetSdk = 35
        ndk { abiFilters += listOf("arm64-v8a") }  // Solo 64-bit
    }
}
```

## 3. Arquitectura General

```text
┌─────────────────────────────────────────────────────────┐
│                    UI (Jetpack Compose)                 │
├─────────────────────────────────────────────────────────┤
│              ViewModels (MVVM + StateFlow)              │
├─────────────────────────────────────────────────────────┤
│                    Domain Layer                         │
│  UseCases: RecordAudio, TranscribeAudio, SummarizeText, │
│            GenerateQuiz, VoiceInteraction, ImportPdf    │
├─────────────────────────────────────────────────────────┤
│                     Data Layer                          │
│  ┌──────────────┬──────────────┬──────────────────────┐ │
│  │ AudioRepo    │ DocumentRepo │ ModelManager         │ │
│  ├──────────────┼──────────────┼──────────────────────┤ │
│  │ Room DB      │ File Storage │ DataStore (prefs)    │ │
│  └──────────────┴──────────────┴──────────────────────┘ │
├─────────────────────────────────────────────────────────┤
│                 Native Engine Layer (JNI)               │
│  ┌────────────┬──────────┬──────────┬───────────────┐   │
│  │ whisper.cpp│ llama.cpp│ Piper TTS│ Silero VAD    │   │
│  └────────────┴──────────┴──────────┴───────────────┘   │
└─────────────────────────────────────────────────────────┘
```

## 4. Estructura de Paquetes (File Tree)

```text
app/src/main/
├── java/com/localstudy/assistant/
│   ├── MinutaAIApp.kt                        # Application class
│   ├── di/                                    # Hilt modules
│   │   ├── DatabaseModule.kt
│   │   ├── EngineModule.kt
│   │   └── RepositoryModule.kt
│   ├── data/
│   │   ├── local/
│   │   │   ├── db/
│   │   │   │   ├── AppDatabase.kt
│   │   │   │   ├── entity/RecordingEntity.kt
│   │   │   │   ├── entity/TranscriptEntity.kt
│   │   │   │   ├── entity/DocumentEntity.kt
│   │   │   │   ├── entity/QuizEntity.kt
│   │   │   │   └── dao/*.kt
│   │   │   └── prefs/AppPreferences.kt
│   │   ├── model/                             # Model download manager
│   │   │   ├── ModelManager.kt
│   │   │   ├── ModelDownloader.kt
│   │   │   └── ModelCatalog.kt                # URLs + checksums
│   │   └── repository/
│   │       ├── AudioRepositoryImpl.kt
│   │       ├── DocumentRepositoryImpl.kt
│   │       └── QuizRepositoryImpl.kt
│   ├── domain/
│   │   ├── model/                             # Pure domain models
│   │   ├── repository/                        # Interfaces
│   │   └── usecase/
│   │       ├── StartRecordingUseCase.kt
│   │       ├── StopRecordingUseCase.kt
│   │       ├── TranscribeAudioUseCase.kt
│   │       ├── SummarizeTextUseCase.kt
│   │       ├── ImportPdfUseCase.kt
│   │       ├── GenerateQuizUseCase.kt
│   │       └── VoiceInteractionUseCase.kt
│   ├── engine/                                # JNI bridge
│   │   ├── WhisperEngine.kt
│   │   ├── LlamaEngine.kt
│   │   ├── PiperTtsEngine.kt
│   │   ├── SileroVadEngine.kt
│   │   └── native/                            # C++ wrapper
│   │       ├── CMakeLists.txt
│   │       ├── whisper_bridge.cpp
│   │       ├── llama_bridge.cpp
│   │       └── piper_bridge.cpp
│   ├── service/
│   │   ├── RecordingService.kt                # Foreground Service
│   │   └── VoiceAssistantService.kt
│   └── ui/
│       ├── MainActivity.kt
│       ├── theme/
│       ├── navigation/AppNavGraph.kt
│       ├── screen/
│       │   ├── home/HomeScreen.kt + HomeViewModel.kt
│       │   ├── recorder/RecorderScreen.kt + RecorderViewModel.kt
│       │   ├── transcript/TranscriptScreen.kt + TranscriptViewModel.kt
│       │   ├── documents/DocumentsScreen.kt + DocumentsViewModel.kt
│       │   ├── quiz/QuizScreen.kt + QuizViewModel.kt
│       │   ├── voice/VoiceAssistantScreen.kt + VoiceViewModel.kt
│       │   └── settings/SettingsScreen.kt + SettingsViewModel.kt
│       └── components/
│           ├── WaveformVisualizer.kt
│           ├── ModelDownloadDialog.kt
│           └── ProgressIndicator.kt
├── cpp/                                       # Symlink a engine/native
├── assets/
│   ├── grammars/quiz.gbnf                     # Gramática para exámenes
│   └── prompts/*.txt                          # Prompts del sistema
└── res/
```

## 5. Módulos Funcionales

### 5.1. Gestor de Modelos (data/model/)

**Objetivo:** Descargar y verificar modelos de IA de forma reanudable.

Catálogo inicial (`ModelCatalog.kt`):

```kotlin
data class ModelSpec(
    val id: String,
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    val type: ModelType,
    val minRamGb: Int
)

enum class ModelType { STT, LLM, TTS_VOICE, VAD }

val CATALOG = listOf(
    ModelSpec("whisper-tiny-es", "Whisper Tiny (ES)", URL, 75_000_000, "sha...", STT, 2),
    ModelSpec("whisper-base-es", "Whisper Base (ES)", URL, 142_000_000, "sha...", STT, 3),
    ModelSpec("qwen2.5-0.5b-q4", "Qwen 2.5 0.5B", URL, 400_000_000, "sha...", LLM, 3),
    ModelSpec("gemma3-1b-q4", "Gemma 3 1B", URL, 700_000_000, "sha...", LLM, 4),
    ModelSpec("piper-es-mx", "Piper Voz ES-MX", URL, 14_000_000, "sha...", TTS_VOICE, 2),
    ModelSpec("silero-vad", "Silero VAD", URL, 2_000_000, "sha...", VAD, 2),
)
```

Requisitos del agente:

- Descargas con WorkManager y OkHttp (soporte Range para reanudar).
- Verificación SHA-256 tras descarga completa.
- Guardar en `context.getExternalFilesDir("models")` (no se borra con caché).
- UI con progreso, pausa y reintento.

### 5.2. Grabación de Audio (service/RecordingService.kt)

Requisitos críticos:

- Foreground Service con `foregroundServiceType="microphone"`.
- Notificación persistente (Android 14+ obliga a declarar `FOREGROUND_SERVICE_MICROPHONE`).
- Grabación con `AudioRecord` configurado a PCM 16 kHz, mono, 16-bit.
- Guardar en formato WAV para compatibilidad con Whisper.
- Manejar interrupciones (llamadas, auriculares desconectados).
- Límite de grabación configurable (default: 2 horas).

Firma pública esperada:

```kotlin
class RecordingService : Service() {
    companion object {
        fun start(context: Context): UUID   // devuelve recordingId
        fun stop(context: Context)
        fun observeState(): StateFlow<RecordingState>
    }
}
```

### 5.3. Motor de Transcripción (engine/WhisperEngine.kt)

Interfaz Kotlin:

```kotlin
interface WhisperEngine {
    suspend fun loadModel(path: String, language: String = "es")
    suspend fun transcribe(
        wavPath: String,
        onProgress: (Float) -> Unit = {}
    ): TranscriptionResult
    fun release()
}

data class TranscriptionResult(
    val text: String,
    val segments: List<Segment>,
    val language: String
)

data class Segment(val startMs: Long, val endMs: Long, val text: String)
```

Requisitos:

- Inicialización en `Dispatchers.IO`.
- Trabajo en un único hilo (evitar race conditions en el contexto nativo).
- Devolver progreso basado en segmentos completados.
- Cancelación limpia: `Job.cancel()` debe liberar el contexto nativo.

### 5.4. Motor LLM (engine/LlamaEngine.kt)

Interfaz Kotlin:

```kotlin
interface LlamaEngine {
    suspend fun loadModel(path: String)
    suspend fun generate(
        prompt: String,
        systemPrompt: String? = null,
        grammarPath: String? = null,   // GBNF para salida estructurada
        maxTokens: Int = 1024,
        temperature: Float = 0.7f,
        onToken: (String) -> Unit = {}
    ): GenerationResult
    fun release()
}
```

Gramática GBNF para exámenes (`assets/grammars/quiz.gbnf`):

```text
root   ::= "{" ws "\"questions\"" ws ":" ws "[" ws question ("," ws question)* ws "]" ws "}"
question ::= "{" ws
             "\"question\"" ws ":" ws string "," ws
             "\"options\"" ws ":" ws "[" ws string ("," ws string){3} ws "]" ws "," ws
             "\"correctIndex\"" ws ":" ws ("0" | "1" | "2" | "3") ws "," ws
             "\"explanation\"" ws ":" ws string
             ws "}"
string ::= "\"" ([^"\\] | "\\" (["\\/bfnrt] | "u" [0-9a-fA-F]{4}))* "\""
ws     ::= [ \t\n]*
```

### 5.5. Pipeline de Transcripción → Resumen

Caso de uso (`TranscribeAudioUseCase.kt`):

```text
1. Cargar el modelo STT si no está cargado.
2. Transcribir el WAV → texto + segmentos.
3. Guardar transcripción en Room (`TranscriptEntity`).
4. Cargar LLM si no está cargado.
5. Ejecutar prompt de resumen:
   - Prompt: "Resume esta transcripción en 5 puntos clave y extrae tareas..."
6. Guardar resumen en Room (relacionado a la transcripción).
7. Emitir estado final con `Flow<TranscriptionUiState>`.
```

Estados a emitir:

```kotlin
sealed class TranscriptionUiState {
    object Idle : TranscriptionUiState()
    data class Transcribing(val progress: Float) : TranscriptionUiState()
    data class Summarizing(val progress: Float) : TranscriptionUiState()
    data class Completed(val transcript: Transcript, val summary: String) : TranscriptionUiState()
    data class Error(val message: String) : TranscriptionUiState()
}
```

### 5.6. Importación de PDF y Generación de Exámenes

Caso de uso (`GenerateQuizUseCase.kt`):

```text
1. Recibir URI del PDF (via SAF: ActivityResultContracts.OpenDocument).
2. PDFBox-Android extrae el texto completo.
3. Chunking: dividir en fragmentos de ~1500 tokens con overlap de 200.
4. Por cada chunk:
   a. Llamar a LlamaEngine.generate(prompt, grammar="quiz.gbnf").
   b. Parsear el JSON (garantizado por GBNF).
5. Merge de todos los quizzes → guardar en Room.
6. Emitir el cuestionario al ViewModel.
```

Prompt del sistema (`assets/prompts/quiz_system.txt`):

```text
Eres un asistente experto diseñando cuestionarios de verificación.
Tu tarea es generar EXACTAMENTE 3 preguntas de opción múltiple
basadas ÚNICAMENTE en el texto proporcionado.

Reglas:
- Cada pregunta debe tener 4 opciones (A, B, C, D).
- Solo una opción es correcta.
- Añade una explicación breve de por qué es correcta.
- Si el texto no contiene información suficiente, genera menos preguntas.
- NUNCA inventes información que no esté en el texto.
```

Requisitos de rendimiento:

- Añadir debounce de 100 ms entre llamadas al LLM para evitar sobrecalentamiento del dispositivo.
- Progress UI obligatorio: "Generando pregunta X de Y".
- Cancelable en cualquier punto.

### 5.7. Interacción por Voz (Voice Assistant)

Máquina de estados:

```text
[IDLE] → detecta voz → [LISTENING]
[LISTENING] → VAD detecta silencio >800ms → [TRANSCRIBING]
[TRANSCRIBING] → texto listo → [THINKING]
[THINKING] → respuesta lista → [SPEAKING]
[SPEAKING] → TTS termina → [IDLE]
```

Implementación crítica:

- **NO streaming.** Grabación por turnos:
  - Inicio: usuario pulsa botón (o detección automática VAD).
  - Grabación de hasta 30 s o hasta silencio detectado.
  - Al terminar: procesar todo el bloque de audio.
- Silero VAD (ONNX) ejecutado en un hilo de `Dispatchers.Default`.
- Latencia objetivo: < 1500 ms desde fin de habla hasta inicio de respuesta.

Código de referencia (pseudocódigo):

```kotlin
suspend fun processVoiceTurn(audioBuffer: ShortArray) {
    val text = whisperEngine.transcribe(audioBuffer)
    val response = llamaEngine.generate(
        prompt = text,
        systemPrompt = "Eres un asistente académico conciso."
    )
    piperTts.speak(response.text)
}
```

## 6. Modelo de Datos (Room)

```kotlin
@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioPath: String,
    val status: RecordingStatus   // RECORDED, TRANSCRIBED, SUMMARIZED, ERROR
)

@Entity(tableName = "transcripts",
    foreignKeys = [ForeignKey(RecordingEntity::class, ["id"], ["id"], onDelete = CASCADE)])
data class TranscriptEntity(
    @PrimaryKey val id: String,
    val recordingId: String,
    val fullText: String,
    val language: String
)

@Entity(tableName = "segments",
    foreignKeys = [ForeignKey(TranscriptEntity::class, ["id"], ["id"], onDelete = CASCADE)])
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transcriptId: String,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val pdfPath: String,
    val importedAt: Long
)

@Entity(tableName = "quizzes",
    foreignKeys = [ForeignKey(DocumentEntity::class, ["id"], ["id"], onDelete = CASCADE)])
data class QuizEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val createdAt: Long,
    val questionsJson: String   // JSON serializado
)
```

## 7. Milestones de Implementación

El agente debe implementar en este orden (cada milestone debe compilar y pasar tests).

### Milestone 1: Scaffold + Infraestructura

- [x] Crear proyecto Android con estructura de paquetes.
- [x] Configurar Hilt, Room, Compose, Navigation.
- [x] `minSdk=26`, `abiFilters=["arm64-v8a"]`.
- [x] Pantalla vacía de Home + NavGraph.
- [x] CI básico (Gradle build + tests).

### Milestone 2: Motor de Audio + Grabación

- [ ] RecordingService (Foreground Service).
- [ ] Permiso `RECORD_AUDIO` con ActivityResultContracts.
- [ ] Grabación WAV (16 kHz mono PCM).
- [ ] UI de grabación con waveform.
- [ ] Guardar grabaciones en Room.
- [ ] Test: grabar 10 s, verificar WAV válido.

### Milestone 3: Gestor de Modelos

- [ ] ModelCatalog con 2-3 modelos (1 STT + 1 LLM + 1 TTS).
- [ ] Descargador con WorkManager reanudable.
- [ ] Verificación SHA-256.
- [ ] UI de settings para gestionar descargas.

### Milestone 4: Transcripción (Whisper JNI)

- [ ] Integrar whisper.cpp vía JNI (CMakeLists.txt).
- [ ] WhisperEngine.kt funcional.
- [ ] TranscribeAudioUseCase completo.
- [ ] Pantalla de transcript con segmentos temporizados.
- [ ] Test: transcribir WAV de prueba y comparar con whisper.cpp CLI.

### Milestone 5: LLM (llama.cpp JNI) + Resúmenes

- [ ] Integrar llama.cpp vía JNI.
- [ ] LlamaEngine.kt funcional (con soporte GBNF).
- [ ] SummarizeTextUseCase.
- [ ] UI de resumen + extracción de tareas.
- [ ] Test: generar resumen de transcript de prueba.

### Milestone 6: Importación PDF + Generación de Exámenes

- [ ] Integrar PDFBox-Android.
- [ ] Lógica de chunking.
- [ ] GenerateQuizUseCase con gramática GBNF.
- [ ] UI de documentos y quizzes.
- [ ] Test: importar PDF de prueba (10 páginas) y generar cuestionario.

### Milestone 7: Asistente de Voz

- [ ] Integrar Silero VAD (ONNX Runtime).
- [ ] Integrar Piper TTS.
- [ ] VoiceInteractionUseCase con máquina de estados.
- [ ] UI de chat de voz.
- [ ] Test: simular turno de voz completo.

### Milestone 8: Pulido + Distribución

- [ ] Onboarding (selección de modelos según RAM).
- [ ] Descarga inicial guiada.
- [ ] Manejo de errores y edge cases.
- [ ] Play Store listing + Privacy Policy (marcada como 100% offline).
- [ ] Release AAB firmado.

## 8. Requisitos No Funcionales

| Requisito | Objetivo |
| --- | --- |
| Tamaño APK inicial | < 100 MB (sin modelos) |
| Tamaño total con modelos recomendados | ~1.5 GB |
| Transcripción 1 h de audio | < 15 min en gama media |
| Generación de resumen | < 60 s |
| Generación de 10 preguntas | < 3 min |
| RAM mínima del dispositivo | 3 GB (recomendado: 6 GB) |
| Android mínimo | 8.0 (API 26) |
| Arquitectura | arm64-v8a únicamente |
| Consumo de batería (grabación 1 h) | < 8% |

## 9. Riesgos y Mitigaciones

| Riesgo | Mitigación |
| --- | --- |
| OOM al cargar modelos en gama baja | Detectar RAM (`ActivityManager.MemoryInfo`) y bloquear modelos > 40% de RAM libre |
| Sobrecalentamiento en generación larga | Debounce + throttling entre chunks del quiz |
| Whisper lento en tiempo real | Nunca streaming; solo batch |
| PDF escaneado (imagen) | Fase 1: solo PDFs digitales. Fase 2: integrar ML Kit OCR |
| Descargas interrumpidas | WorkManager con Range + retry exponencial |
| Modelos demasiado grandes para Play Store | Nunca empaquetar; solo descargar en runtime |
| Licencias de modelos | Verificar licencias antes de agregar al ModelCatalog (preferir Apache 2.0 / MIT) |

## 10. Formato de Entrega Esperado del Agente

Para cada milestone, el agente debe entregar:

1. Código completo compilando (`./gradlew assembleDebug` sin errores).
2. Tests unitarios (JUnit) para la lógica de dominio.
3. Tests instrumentados (Espresso/Compose Test) para flujos UI críticos.
4. README actualizado con: cómo descargar modelos, cómo correr tests, cómo hacer release.
5. Captura de pantalla o GIF de la funcionalidad implementada.
6. Changelog documentando cambios.

## 11. Instrucciones de Inicio para el Agente

Prompt inicial sugerido:

> "Vas a construir una aplicación Android llamada MinutaAI siguiendo la
> especificación en IMPLEMENTATION_SPEC.md. Comienza por el Milestone 1. Antes de escribir
> código, confirma:
>
> 1. Que tienes acceso a Gradle 8.5+, Android Studio Hedgehog+, y NDK r26+.
> 2. Que entiendes la restricción de solo arm64-v8a.
> 3. Que respetarás el principio de cero tráfico de red después de la descarga inicial de
>    modelos.
>
> Entrega el código compilando y pasa los tests. Cuando termine Milestone 1, espera mi
> aprobación antes de continuar."
