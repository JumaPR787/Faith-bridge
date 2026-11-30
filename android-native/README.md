# Faith Bridge 2.0 — app Android nativa

App Kotlin + Jetpack Compose para transcribir y traducir voz en vivo con baja latencia.
Convive con la app Flutter (`../app`) y usa el backend existente (`../backend`) como proxy.

## Estado por módulos

| # | Módulo | Estado |
|---|---|---|
| 1 | Configuración del proyecto, manifiesto, Hilt, tema, textos es/en, ajustes (DataStore) | ✅ |
| 2 | Audio: captura, Modo Distancia, VAD, RNNoise, micrófonos externos, servicio en primer plano | ✅ |
| 3 | Voz a texto: `SpeechEngine`, Deepgram/OpenAI/Google, Vosk sin conexión, reconexión | pendiente |
| 4 | Traducción: `Translator`, LLM por streaming, estabilizador, glosario, versículos, ML Kit | pendiente |
| 5 | Interfaz: pantalla principal, pantalla completa, TTS, latencia y conexión | pendiente |
| 6 | Historial: Room, exportación TXT y PDF | pendiente |
| 7 | Guía de compilación, claves API y lista de pruebas | pendiente |

## Compilar (resumen; la guía completa llega en el módulo 7)

1. Android Studio Ladybug (2024.2) o posterior, con JDK 17+, Android SDK 35, NDK 27.0.12077973 y CMake 3.22.1
   (SDK Manager → SDK Tools → «NDK (Side by side)» y «CMake»).
2. Abrir la carpeta `android-native/` (no la raíz del repositorio).
3. Copiar `local.properties.example` a `local.properties` y completar `FAITHBRIDGE_BACKEND_URL`.
4. Ejecutar la configuración `app` o `./gradlew :app:assembleDebug`.
5. Pruebas unitarias: `./gradlew :app:testDebugUnitTest`.

## Claves API

Nunca van en el código. En modo **proxy** (predeterminado) viven en el servidor.
El modo **directo** lee `local.properties` → `BuildConfig` y solo se llena en compilaciones
*debug*; en *release* quedan vacías salvo `faithbridge.allowDirectKeysInRelease=true`.

## Audio (módulo 2)

```
AudioRecord 48 kHz (UNPROCESSED o VOICE_RECOGNITION), bloques de 10 ms, hilo URGENT_AUDIO
  → RNNoise (Modo Distancia) → FIR 48→16 kHz → ganancia → AGC → limitador
  → medidor → Silero VAD → bloques de 40 ms → compuerta con 240 ms de audio previo
  → AudioCaptureEngine.events (SpeechStarted / Frame / SpeechEnded)
```

Código de terceros incluido: RNNoise v0.1.1 (BSD-3) en `app/src/main/cpp/rnnoise/` y
Silero VAD v5 (MIT) en `app/src/main/assets/vad/`.
