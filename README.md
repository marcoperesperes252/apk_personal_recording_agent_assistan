# MinutaAI

**Tu secretaria de reuniones con IA, 100 % offline.**

MinutaAI graba reuniones, entrevistas, llamadas y notas de voz, las transcribe a texto y
genera un acta clara con los acuerdos y pendientes. La app hace el trabajo de esa persona
que todos llevamos a una reunión para tomar notas, pero de forma automática, privada y sin
subir el audio a ningún servidor.

Pensada para equipos administrativos, dirección, recursos humanos, ventas, consultoría,
abogados, profesionales independientes y cualquier persona que necesite **grabar reuniones**, **transcribir
audio a texto** y tener una **minuta de reunión** lista para compartir.

## La visión

En muchas organizaciones alguien tiene que estar presente para apuntar lo importante:
acuerdos, responsables, fechas y tareas. MinutaAI reemplaza esa tarea repetitiva con un
asistente que escucha, transcribe, resume y deja el acta lista para enviar.

No es una app de estudio: es una herramienta de trabajo para reuniones. Puede usarse en
una oficina, una dependencia pública, una consulta profesional o un aula, sin cambiar el
producto ni el lenguaje.

## Funciones

| Función | Qué hace |
| --- | --- |
| Grabación de reuniones | Captura WAV de 16 kHz mono con servicio en primer plano, incluso con la pantalla bloqueada. |
| Transcripción local | Whisper.cpp en el dispositivo convierte el audio en texto, con marcas de tiempo y progreso. |
| Acta y resumen | Extrae las ideas principales, acuerdos y puntos pendientes sin enviar datos a la nube. |
| Exportar a Word | Genera un `.docx` y lo comparte por WhatsApp, Telegram, correo o cualquier app instalada. |
| Importar audio | Convierte audios externos a WAV 16 kHz mono para transcribirlos igual que una grabación. |
| Documentos PDF | Extrae el texto de PDF digitales y lo usa como fuente para consultas y cuestionarios. |
| Cuestionarios | Genera preguntas de opción múltiple usando únicamente el texto literal de los PDFs. |
| Asistente de voz | Responde preguntas con base en tus grabaciones y documentos, y lee la respuesta en voz alta. |
| Gestión de modelos | Descarga, pausa, reanuda y elimina los modelos locales según la memoria del dispositivo. |

## Privacidad por diseño

- Todo el procesamiento ocurre en el teléfono: audio, transcripciones, resúmenes y PDFs.
- `android:allowBackup="false"` y reglas de extracción que excluyen los datos de la app.
- Sin cuentas, sin analítica y sin telemetría.
- `INTERNET` se usa únicamente para descargar los modelos de IA la primera vez.
- Los archivos exportados se generan en la caché local y se comparten solo cuando la
  persona usuaria abre la hoja de compartir de Android.

## Stack

| Capa | Tecnología |
| --- | --- |
| Lenguaje | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3 |
| Arquitectura | MVVM + Clean Architecture |
| DI | Hilt 2.52 (KSP) |
| Async | Coroutines + Flow |
| Persistencia | Room 2.6.1 + DataStore 1.1.1 |
| Navegación | Navigation Compose 2.8.3 |
| Descargas | WorkManager 2.10.0 + OkHttp 4.12.0 |
| Inferencia | whisper.cpp (JNI nativo), resumen extractivo local |
| Build | AGP 8.7.3, Gradle 8.10.2, JDK 17 |

Configuración Android: `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35` y ABIs
`arm64-v8a` + `armeabi-v7a`.

## Compilar y probar

Requisitos: JDK 17, Android SDK con `platforms;android-35` y `build-tools;35.0.0`.

```bash
# 1. SDK de Android
export ANDROID_HOME="$HOME/Android/Sdk"
# o crea local.properties con sdk.dir=/ruta/al/sdk

# 2. APK de debug
./gradlew assembleDebug

# 3. Tests unitarios
./gradlew testDebugUnitTest

# 4. Tests instrumentados en un dispositivo conectado
./gradlew connectedDebugAndroidTest
```

Salida principal: `app/build/outputs/apk/debug/app-debug.apk`.

## Estructura

```text
app/src/main/java/com/localstudy/assistant/
├── MinutaAIApp.kt                 # Application + WorkManager con Hilt
├── data/
│   ├── local/db/                  # Room: grabaciones, transcripciones, documentos, cuestionarios
│   ├── local/model/               # Catálogo, descarga y recomendación de modelos
│   ├── local/prefs/               # DataStore: modelos, duración, automatizaciones
│   ├── transcription/             # Worker y planificador de transcripción
│   └── export/                    # Exportación a Word (.docx)
├── domain/                        # Modelos puros y contratos de repositorio
├── engine/                        # Whisper JNI, resumen, PDF, audio, cuestionarios
├── service/                       # Servicio de grabación en primer plano
└── ui/
    ├── navigation/                # 7 destinos y barra inferior
    ├── components/                # Scaffold, forma de onda, estados vacíos
    └── screen/                    # Inicio, grabar, transcripción, PDF, cuestionario, voz, ajustes
```

## Permisos

| Permiso | Uso |
| --- | --- |
| `RECORD_AUDIO` | Grabar reuniones y notas de voz |
| `POST_NOTIFICATIONS` | Notificación del servicio de grabación |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | Mantener la grabación activa |
| `FOREGROUND_SERVICE_DATA_SYNC` | Descargar modelos en primer plano |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Descarga inicial de modelos |

## Modelos

El catálogo vive en `ModelCatalog.kt` y cada entrada incluye URL, tamaño y SHA-256.
Se descargan bajo demanda y se pueden borrar desde Ajustes.

| Modelo | Uso |
| --- | --- |
| Whisper Tiny / Base | Transcripción local en español y otros idiomas |
| Qwen 2.5 / Gemma 3 | Resúmenes y generación local (según dispositivo) |
| Piper ES-MX | Voz sintética para el asistente |
| Silero VAD | Detección de actividad de voz |

## Ficha de tienda (SEO / GEO)

- **Nombre:** MinutaAI
- **Título sugerido:** MinutaAI: actas de reunión con IA
- **Descripción corta:** Graba, transcribe y resume reuniones en tu dispositivo. Sin internet.
- **Palabras clave:** grabar reuniones, transcribir audio a texto, acta de reunión, minuta
  de reunión, resumen de reuniones, notas automáticas, asistente de reuniones, IA sin internet.
- **Mercado inicial:** México y Latinoamérica hispanohablante.

## Hoja de ruta

- Transcripción en tiempo real durante la grabación.
- Detección de hablantes y separación por turnos.
- Plantillas de acta por tipo de reunión.
- Exportación a PDF y envío directo por correo.
- Acciones rápidas para acuerdos y responsables.

## Licencias de modelos

Whisper (MIT), Qwen (Apache-2.0), Gemma (Gemma Terms of Use), Piper (MIT) y Silero VAD
(MIT). Los modelos no se incluyen en el APK: se descargan desde sus fuentes oficiales.
