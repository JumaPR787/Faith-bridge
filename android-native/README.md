# Faith Bridge 2.0 — app Android nativa

App Kotlin + Jetpack Compose para transcribir y traducir voz en vivo con baja latencia.
Convive con la app Flutter (`../app`) y usa el backend existente (`../backend`) como proxy.

## Estado por módulos

| # | Módulo | Estado |
|---|---|---|
| 1 | Configuración del proyecto, manifiesto, Hilt, tema, textos es/en, ajustes (DataStore) | ✅ |
| 2 | Audio: captura, Modo Distancia, VAD, RNNoise, micrófonos externos, servicio en primer plano | pendiente |
| 3 | Voz a texto: `SpeechEngine`, Deepgram/OpenAI/Google, Vosk sin conexión, reconexión | pendiente |
| 4 | Traducción: `Translator`, LLM por streaming, estabilizador, glosario, versículos, ML Kit | pendiente |
| 5 | Interfaz: pantalla principal, pantalla completa, TTS, latencia y conexión | pendiente |
| 6 | Historial: Room, exportación TXT y PDF | pendiente |
| 7 | Guía de compilación, claves API y lista de pruebas | pendiente |

## Compilar (resumen; la guía completa llega en el módulo 7)

1. Android Studio Ladybug (2024.2) o posterior, con JDK 17+ y Android SDK 35.
2. Abrir la carpeta `android-native/` (no la raíz del repositorio).
3. Copiar `local.properties.example` a `local.properties` y completar `FAITHBRIDGE_BACKEND_URL`.
4. Ejecutar la configuración `app` o `./gradlew :app:assembleDebug`.
5. Pruebas unitarias: `./gradlew :app:testDebugUnitTest`.

## Claves API

Nunca van en el código. En modo **proxy** (predeterminado) viven en el servidor.
El modo **directo** lee `local.properties` → `BuildConfig` y solo se llena en compilaciones
*debug*; en *release* quedan vacías salvo `faithbridge.allowDirectKeysInRelease=true`.
