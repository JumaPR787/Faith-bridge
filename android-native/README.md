# Faith Bridge 2.0 — app Android nativa

App Kotlin + Jetpack Compose para transcribir y traducir voz en vivo con baja latencia.
Convive con la app Flutter (`../app`) y usa el backend existente (`../backend`) como proxy.

## Estado por módulos

| # | Módulo | Estado |
|---|---|---|
| 1 | Configuración del proyecto, manifiesto, Hilt, tema, textos es/en, ajustes (DataStore) | ✅ |
| 2 | Audio: captura, Modo Distancia, VAD, RNNoise, micrófonos externos, servicio en primer plano | ✅ |
| 3 | Voz a texto: `SpeechEngine`, Deepgram/OpenAI/Google, Vosk sin conexión, reconexión | ✅ |
| 4 | Traducción: `Translator`, LLM por streaming, estabilizador, glosario, versículos, ML Kit | ✅ |
| 5 | Interfaz: pantalla principal, pantalla completa, TTS, latencia y conexión | ✅ |
| 6 | Historial: Room, exportación TXT y PDF | ✅ |
| 7 | Guía de compilación, claves API y lista de pruebas | ✅ |

## Compilar (resumen; guía completa en [docs/compilar-y-claves.md](docs/compilar-y-claves.md))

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

## Voz a texto (módulo 3)

| Motor | Conexión | Idiomas | Parciales |
|---|---|---|---|
| Deepgram Nova-3 / Nova-2 | directa o servidor | es, en, pt, fr (Nova-3, con «multi» para detección automática); ko, zh (Nova-2) | cada ~100–300 ms |
| OpenAI `gpt-4o-transcribe` | directa o servidor | los 7, incluido criollo haitiano | cada ~2,5 s y al final de la frase |
| Google STT v2 | solo servidor (gRPC) | es, en, pt, fr, ko, zh | continuos |
| Vosk (sin internet) | en el dispositivo | es, en, pt, fr, ko, zh (modelos de 30–80 MB) | continuos |

Si el motor elegido no admite el idioma, se usa el siguiente que sí. Si se cae la red, la
app guarda hasta 15 s de voz, reconecta y la reenvía; con «modo sin internet» activo pasa a
Vosk y vuelve a la nube cuando regresa la conexión.

Modo servidor sin cuenta: el backend necesita `RELAY_ENABLED=true` y `DEVICE_TOKEN_SECRET`
(ver `backend/.env.example`). La app pide un token por dispositivo en `POST /v2/devices`.

## Traducción (módulo 4)

- **Proveedores:** Claude Haiku 5.5 (`claude-haiku-5-5`, predeterminado), Gemini 2.5 Flash, GPT-4o mini
  y ML Kit sin internet. En modo servidor todo pasa por un solo WebSocket (`/v2/translate`).
- **Incremental:** cada parcial con al menos 2 palabras nuevas se traduce tras 120 ms; la parcial
  anterior se cancela. La frase final se traduce con las 3–5 frases anteriores como contexto.
- **Sin parpadeo:** `TranslationStabilizer` mantiene el texto anterior mientras la nueva revisión lo
  alcanza y marca como estable lo que coincide entre revisiones.
- **Glosario:** 32 conceptos y nombres en los 7 idiomas (editable). También alimenta los keyterms del
  reconocimiento de voz.
- **Versículos:** se detectan citas como «Juan 3:16», «primera de Corintios 13:4 al 7», «요한복음 3장
  16절» o «约翰福音3章16节»; si hay una Biblia instalada para el idioma de destino, el modelo usa su
  redacción. Biblias: importación de archivo VPL/TSV (o .zip) y catálogo de dominio público de
  ebible.org (KJV, RV1909, LSG; direcciones sin verificar).

## Interfaz (módulo 5)

- **Pantalla principal:** idioma que se habla ⇄ idioma de traducción (con botón de intercambio),
  estado de la conexión, proveedor de traducción, latencia total en ms (verde < 1 s, ámbar < 1,5 s,
  rojo), medidor del micrófono, panel original (parcial en gris) y panel de traducción (lo que aún
  puede cambiar, atenuado), botón grande Iniciar/Detener y A−/A+.
- **Pantalla completa:** solo la traducción, blanco sobre negro, letra 1,4× más grande, sin barras
  del sistema y siempre encendida; un toque muestra los controles.
- **Lectura en voz alta:** cada frase final traducida, con la voz del idioma de destino; por defecto
  solo con audífonos (por el altavoz el micrófono volvería a captarla).
- **Latencia UI:** se mide cuando la traducción ya está dibujada (`withFrameNanos`), desde el
  instante en que se captó la voz.

## Historial (módulo 6)

Cada sesión se guarda mientras avanza (Room, base de datos versión 2 con migración desde la 1:
no se pierde el glosario ni las Biblias). Solo texto: original y traducción, nunca audio. Se
puede buscar, borrar, guardar como TXT o PDF (selector del sistema) o compartir (FileProvider).
Se desactiva en Ajustes → Historial.

## Documentación

- [docs/compilar-y-claves.md](docs/compilar-y-claves.md): Android Studio, claves API, servidor y primer uso.
- [docs/pruebas.md](docs/pruebas.md): lista de pruebas de latencia, red, micrófono a distancia, entradas
  externas, traducción, versículos e interfaz.
