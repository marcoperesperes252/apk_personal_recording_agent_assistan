# Changelog

Todos los cambios notables de este proyecto se documentan en este archivo.
El formato se basa en [Keep a Changelog](https://keepachangelog.com/es/1.1.0/) y el
versionado en [SemVer](https://semver.org/lang/es/).

## [0.1.0] - 2026-11-29

### Añadido (Milestone 1)

- Proyecto Android con Gradle 8.10.2, AGP 8.7.3 y Kotlin 2.0.21.
- `compileSdk`/`targetSdk` 35, `minSdk` 26 y filtro `arm64-v8a`.
- Jetpack Compose con Material 3, tema claro/oscuro y tipografía propia.
- Navegación con 7 destinos, barra inferior de 4 pestañas y rutas con argumentos opcionales.
- Pantalla de Home con tarjeta de privacidad, contadores en vivo y acceso a las 6 funciones.
- Pantallas de grabadora, transcripción, documentos, examen, voz y ajustes como estados
  vacíos que indican su milestone.
- Hilt con `DatabaseModule` y `RepositoryModule`.
- Room con 5 entidades, 4 DAOs, relaciones en cascada e índices en claves foráneas.
- Esquema de Room exportado a `app/schemas` para migraciones futuras.
- DataStore con preferencias de modelos y duración máxima de grabación.
- Contratos `WhisperEngine` y `LlamaEngine` con las firmas de la especificación.
- Gramática GBNF `assets/grammars/quiz.gbnf` y prompt de sistema de exámenes.
- Tests unitarios JUnit 5 (mappers, rutas y `HomeViewModel` con Turbine).
- Tests instrumentados compilables: Room en memoria y UI de Home con Compose Test.
- Workflow de CI con `assembleDebug` y `testDebugUnitTest`.

### Notas

- `INTERNET` está declarado para el Milestone 3; el Milestone 1 no hace peticiones de red.
- No se incluye NDK ni código nativo hasta el Milestone 4.
