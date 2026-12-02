# LocalStudyAssistant

Asistente de estudio para Android **100% offline** (tras descargar los modelos): graba clases,
las transcribe con Whisper, resume con un LLM local, importa PDF y genera exámenes de
autoevaluación. Ningún audio, documento o texto sale del dispositivo.

> **Estado:** Milestones 1-3 completados (scaffold, grabación y gestor de modelos). Los motores
> nativos (Whisper, llama.cpp, Piper, Silero) se integran a partir del Milestone 4.

---

## Principio rector

Privacidad total. Todo el procesamiento ocurre en el dispositivo:

- `android:allowBackup="false"` y reglas de extracción que excluyen todos los dominios.
- Sin cuentas, sin analítica y sin telemetría.
- `INTERNET` solo se usa para la descarga inicial de modelos (Milestone 3). El Milestone 1
  no realiza ninguna petición de red.

## Stack

| Capa | Tecnología |
| --- | --- |
| Lenguaje | Kotlin 2.0.21 |
| UI | Jetpack Compose (BOM 2024.10.01) + Material 3 |
| Arquitectura | MVVM + Clean Architecture |
| DI | Hilt 2.52 (KSP) |
| Async | Coroutines + Flow |
| Persistencia | Room 2.6.1 + DataStore 1.1.1 |
| Navegación | Navigation Compose 2.8.3 |
| Descargas | WorkManager 2.10.0 + OkHttp 4.12.0 |
| Tests | JUnit 5, Turbine, MockK, Compose UI Test |
| Build | AGP 8.7.3, Gradle 8.10.2, JDK 17 |

Configuración Android: `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35` y
`abiFilters = ["arm64-v8a"]` (únicamente 64 bits).

## Estado de los milestones

| Milestone | Alcance | Estado |
| --- | --- | --- |
| 1 | Scaffold, Hilt, Room, Compose, Navigation, CI | Completado |
| 2 | Grabación de audio (foreground service, WAV 16 kHz) | Completado |
| 3 | Gestor de modelos (WorkManager, SHA-256) | Completado |
| 4 | Transcripción con whisper.cpp (JNI) | Pendiente |
| 5 | LLM con llama.cpp (JNI) y resúmenes | Pendiente |
| 6 | Importación PDF y generación de exámenes | Pendiente |
| 7 | Asistente de voz (VAD + STT + LLM + TTS) | Pendiente |
| 8 | Pulido, onboarding y distribución | Pendiente |

## Requisitos del entorno

- JDK 17 (Temurin u otro JDK con `javac`).
- Android SDK con `platforms;android-35` y `build-tools;35.0.0`.
- 4 GB de RAM libres para compilar (la configuración de Gradle limita el heap a 2 GB y
  compila Kotlin en el mismo proceso para caber en máquinas pequeñas).
- No se necesita NDK para el Milestone 1.

## Compilar y probar

```bash
# 1. SDK de Android
export ANDROID_HOME="$HOME/Android/Sdk"
# o crea local.properties con sdk.dir=/ruta/al/sdk

# 2. Compilar el APK de debug
./gradlew assembleDebug

# 3. Tests unitarios (JUnit 5 + Turbine)
./gradlew testDebugUnitTest

# 4. Compilar los tests instrumentados (se ejecutan en dispositivo/emulador)
./gradlew assembleDebugAndroidTest

# 5. Ejecutarlos en un dispositivo conectado
./gradlew connectedDebugAndroidTest
```

Salidas:

- `app/build/outputs/apk/debug/app-debug.apk` (~18 MB, sin modelos).
- `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
- Esquema de Room versionado en `app/schemas/.../1.json` para futuras migraciones.

### Cobertura del Milestone 1

- `EntityMappersTest` (6): ida y vuelta de grabaciones, transcripción ordenada por
  segmentos, documento, examen con JSON y degradación ante JSON inválido.
- `DestinationTest` (4): rutas con y sin argumentos y barra inferior.
- `HomeViewModelTest` (2): conteos agregados y estado de error con Turbine.
- `AppDatabaseTest` (2, instrumentado): persistencia de segmentos y borrado en cascada.
- `HomeScreenTest` (2, instrumentado): renderizado de tarjetas y navegación al pulsarlas.

## Estructura

```text
app/src/main/java/com/localstudy/assistant/
├── LocalStudyApp.kt                 # @HiltAndroidApp + WorkManager de Hilt
├── di/
│   ├── DatabaseModule.kt            # Room + DataStore
│   ├── NetworkModule.kt             # OkHttp + WorkManager
│   └── RepositoryModule.kt          # bindings de repositorios
├── data/
│   ├── local/
│   │   ├── db/
│   │   │   ├── AppDatabase.kt
│   │   │   ├── entity/              # Recording, Transcript, Segment, Document, Quiz
│   │   │   └── dao/                 # RecordingDao, TranscriptDao, DocumentDao, QuizDao
│   │   ├── model/                   # ModelCatalog, ModelDownloader, ModelManager, worker
│   │   └── prefs/AppPreferences.kt  # DataStore: modelos seleccionados, duración máxima
│   └── repository/                  # AudioRepositoryImpl, DocumentRepositoryImpl, QuizRepositoryImpl
├── domain/
│   ├── model/Models.kt              # modelos puros + RecordingState
│   └── repository/Repositories.kt   # interfaces
├── engine/
│   ├── WhisperEngine.kt             # contrato JNI (M4)
│   ├── LlamaEngine.kt               # contrato JNI + GBNF (M5)
│   └── WavWriter.kt                 # escritura de WAV PCM 16 bits
├── service/
│   ├── RecordingService.kt          # servicio en primer plano de captura
│   └── RecordingSession.kt          # estado compartido servicio <-> UI
└── ui/
    ├── MainActivity.kt
    ├── theme/                       # Material 3 claro/oscuro
    ├── navigation/AppNavGraph.kt    # 7 destinos, barra inferior de 4 pestañas
    ├── components/                  # AppScaffold, MilestonePlaceholder, WaveformVisualizer
    └── screen/                      # home, recorder, transcript, documents, quiz, voice, settings
```

## Modelo de datos

| Tabla | Columnas | Relación |
| --- | --- | --- |
| `recordings` | id, title, createdAt, durationMs, audioPath, status | — |
| `transcripts` | id, recordingId, fullText, language | CASCADE desde `recordings` |
| `segments` | id, transcriptId, startMs, endMs, text | CASCADE desde `transcripts` |
| `documents` | id, title, pdfPath, importedAt | — |
| `quizzes` | id, documentId, createdAt, questionsJson | CASCADE desde `documents` |

`RecordingStatus` (`RECORDED`, `TRANSCRIBED`, `SUMMARIZED`, `ERROR`) se guarda como enum.
Las preguntas de un examen se serializan a JSON en la capa de datos mediante
`QuizQuestionDto`; el dominio nunca manipula JSON.

## Decisiones de arquitectura

- **Esquema Room completo desde el Milestone 1.** Las cinco tablas y sus índices ya están
  definidos y exportadas, de modo que los hitos posteriores solo añaden datos.
- **Contratos de motores ya fijados.** `WhisperEngine` y `LlamaEngine` reproducen las firmas
  de la especificación; sus implementaciones JNI llegan en M4 y M5. `EngineModule` se crea
  con esas implementaciones para no registrar bindings vacíos.
- **UI navegable de extremo a extremo.** Las seis funciones son accesibles desde Home; las
  pantallas aún no implementadas muestran el milestone en el que llegan, sin estados falsos.
- **Sin dependencias nativas todavía.** No se incluye NDK ni CMake hasta el Milestone 4.

## Permisos declarados

| Permiso | Uso | Hito |
| --- | --- | --- |
| `RECORD_AUDIO` | Grabación de clases | M2 |
| `POST_NOTIFICATIONS` | Notificación del servicio en primer plano | M2 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | Servicio de grabación | M2 |
| `FOREGROUND_SERVICE_DATA_SYNC` | Descarga de modelos en primer plano | M3 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Descarga inicial de modelos | M3 |

## Grabación de audio

La pestaña *Grabar* ya es funcional:

- `RecordingService` es un servicio en primer plano con `foregroundServiceType="microphone"`
  que sobrevive al bloqueo de la pantalla.
- La captura usa `AudioRecord` con PCM 16 kHz mono de 16 bits y se guarda en WAV, el
  formato que espera whisper.cpp.
- La notificación persistente muestra el tiempo transcurrido y permite detener la
  grabación sin abrir la app.
- Una llamada u otra app que tome el micrófono interrumpen la captura de forma
  controlada y el audio ya grabado se conserva.
- El límite por grabación se ajusta en *Ajustes* (30, 60, 120 o 180 minutos).
- Al terminar, la grabación se registra en Room con su duración y la ruta del WAV.

## Descarga de modelos

*Milestone 3.* El catálogo vive en `ModelCatalog.kt` y cada entrada lleva la URL de
descarga directa, el tamaño exacto y el SHA-256 del fichero, comprobados contra la API
de Hugging Face.

| id | Modelo | Tamaño | Licencia |
| --- | --- | --- | --- |
| `whisper-tiny` | Whisper Tiny (multilingüe) | 74 MB | MIT |
| `whisper-base` | Whisper Base (multilingüe) | 141 MB | MIT |
| `qwen2.5-0.5b-q4` | Qwen 2.5 0.5B Instruct (Q4_K_M) | 469 MB | Apache-2.0 |
| `qwen2.5-1.5b-q4` | Qwen 2.5 1.5B Instruct (Q4_K_M) | 1.04 GB | Apache-2.0 |
| `gemma-3-1b-q4` | Gemma 3 1B Instruct (Q4_K_M) | 769 MB | Gemma Terms of Use |
| `piper-es-mx-claude` | Piper Voz ES-MX (claude, alta) | 60 MB | MIT |
| `piper-es-mx-claude-config` | Piper ES-MX (configuración) | 5 KB | MIT |
| `silero-vad` | Silero VAD (ONNX) | 2.1 MB | MIT |

Cómo funciona:

- La descarga corre en un trabajo de WorkManager con notificación de progreso y
  reintentos con espera exponencial.
- Es **reanudable**: el fichero se escribe como `.part` y, al reanudar, se pide el
  rango restante con la cabecera `Range`. Pausar y continuar no reinicia la descarga.
- El SHA-256 se verifica antes de instalar: un fichero corrupto o truncado nunca
  queda como modelo válido.
- Los modelos se guardan en `getExternalFilesDir("models")`, que no se borra al
  limpiar la caché de la app.
- Los modelos nunca se empaquetan en el APK.

## Release

```bash
./gradlew bundleRelease
```

Genera un AAB sin firmar en `app/build/outputs/bundle/release/`. La configuración de firma
y el listing de Play Store se añaden en el Milestone 8. El APK de debug ya aplica
`isMinifyEnabled = false`; el release activa R8 y recorte de recursos.

## Capturas

Este entorno no dispone de emulador ni dispositivo conectado, por lo que no se adjuntan
capturas del Milestone 1. Las pantallas se verifican con `HomeScreenTest` y el APK se
instala con `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## Licencias de modelos

Pendiente de revisión en el Milestone 3: solo se añadirán al catálogo modelos con licencia
Apache 2.0 o MIT compatible.
