# Changelog

Todos los cambios notables de este proyecto se documentan en este archivo.
El formato se basa en [Keep a Changelog](https://keepachangelog.com/es/1.1.0/) y el
versionado en [SemVer](https://semver.org/lang/es/).

## [No publicado]

### Cambiado (identidad y posicionamiento)

- La app pasa a llamarse **MinutaAI**, con el posicionamiento «Tu secretaria de reuniones
  con IA». El nombre combina «minuta» (acta de reunión) con «AI» para comunicar de forma
  directa qué hace la app y mejorar su descubrimiento en tiendas y buscadores.
- El producto deja de presentarse como una herramienta exclusiva de estudio. Ahora se
  dirige a equipos administrativos, dirección, recursos humanos, ventas, consultoría y
  cualquier persona que necesite grabar, transcribir y resumir reuniones.
- Se reemplazan las referencias a «clases», «estudiantes», «apuntes» y «exámenes» por
  «reuniones», «grabaciones», «documentos» y «cuestionarios» en la interfaz, las
  notificaciones, la exportación a Word y los textos de ayuda.
- Se actualiza la marca visible: nombre de la app, icono de cabecera, tema interno,
  metadatos de Word y documentación.

### Añadido (exportación y experiencia de reuniones)

- Exportación del resumen de la reunión a Word (`.docx`) con las correcciones del usuario
  aplicadas, y hoja de compartir de Android para enviarlo por WhatsApp, Telegram, correo
  o cualquier app instalada. El documento no incluye los segmentos.
- Reproducción de cada segmento desde su marca de tiempo, con pausa automática al
  terminar el segmento.
- Corrección manual del texto de cada segmento; la transcripción completa y el resumen
  se actualizan con la corrección.
- Acceso directo a la transcripción tocando una grabación, con etiquetas «Ver
  transcripción» y «Ver progreso» según el estado.
- Selección persistente de los modelos de voz y detección de actividad de voz.
- Formato de memoria RAM con dos decimales y motivos de compatibilidad más claros.

### Añadido (Milestone 2: grabación de audio)

- `RecordingService`: servicio en primer plano con `foregroundServiceType="microphone"` que
  captura con `AudioRecord` a PCM 16 kHz mono 16 bits y escribe WAV (cabecera RIFF de 44 bytes).
- Notificación persistente con el tiempo transcurrido y acción "Detener" para cortar la
  grabación sin abrir la app.
- Detección de interrupciones mediante `AudioManager.AudioRecordingCallback` (API 29+),
  con los errores de lectura de `AudioRecord` como respaldo en versiones anteriores.
- Límite de grabación configurable (30/60/120/180 minutos) leído de DataStore.
- Pantalla de grabación con temporizador, forma de onda en vivo, permisos en tiempo de
  ejecución y lista de grabaciones con eliminación.
- `WavWriter` con reescritura de la cabecera al finalizar, y `RecordingSession` como
  fuente de verdad compartida entre el servicio y la UI.
- Cada grabación se registra en Room con estado `RECORDED` y su ruta al fichero WAV.

### Añadido (Milestone 3: gestor de modelos)

- `ModelCatalog` con 8 modelos y datos verificados contra la API de Hugging Face
  (URL de descarga directa, tamaño exacto y SHA-256).
- `ModelDownloader`: descarga reanudable con OkHttp y cabecera `Range`, escritura en un
  fichero `.part` y verificación SHA-256 antes de instalar el modelo.
- `ModelDownloadWorker` (WorkManager + Hilt) con notificación de progreso, reintentos
  con espera exponencial yForeground service de tipo `dataSync`.
- `ModelManager` que expone el estado de cada modelo (descargando, pausado, instalado,
  fallido) como `StateFlow`.
- Pantalla de Ajustes con el catálogo grouped por tipo, barra de progreso, pausa,
  reanudación, eliminación y selección del modelo de STT y de LLM.
- Preferencias de duración máxima de grabación y resumen del apartado de privacidad.
- `NetworkModule` de Hilt con el cliente OkHttp y WorkManager.

### Añadido (infraestructura)

- `.gitattributes` para normalizar los finales de línea a LF y que el CI funcione en Linux.
- Dependencias `okhttp` 4.12.0, `work-runtime-ktx` 2.10.0 y `androidx.hilt:hilt-work` 1.2.0.

## [0.1.0] - 2026-11-29

### Añadido (Milestone 1)

- Proyecto Android con Gradle 8.10.2, AGP 8.7.3 y Kotlin 2.0.21.
- `compileSdk`/`targetSdk` 35, `minSdk` 26 y filtro `arm64-v8a`.
- Jetpack Compose con Material 3, tema claro/oscuro y tipografía propia.
- Navegación con 7 destinos, barra inferior de 4 pestañas y rutas con argumentos opcionales.
- Pantalla de Home con tarjeta de privacidad, contadores en vivo y acceso a las 6 funciones.
- Pantallas de grabadora, transcripción, documentos, cuestionario, voz y ajustes como estados
  vacíos que indican su milestone.
- Hilt con `DatabaseModule` y `RepositoryModule`.
- Room con 5 entidades, 4 DAOs, relaciones en cascada e índices en claves foráneas.
- Esquema de Room exportado a `app/schemas` para migraciones futuras.
- DataStore con preferencias de modelos y duración máxima de grabación.
- Contratos `WhisperEngine` y `LlamaEngine` con las firmas de la especificación.
- Gramática GBNF `assets/grammars/quiz.gbnf` y prompt de sistema de cuestionarios.
- Tests unitarios JUnit 5 (mappers, rutas y `HomeViewModel` con Turbine).
- Tests instrumentados compilables: Room en memoria y UI de Home con Compose Test.
- Workflow de CI con `assembleDebug` y `testDebugUnitTest`.

### Notas

- `INTERNET` está declarado para el Milestone 3; el Milestone 1 no hace peticiones de red.
- No se incluye NDK ni código nativo hasta el Milestone 4.
