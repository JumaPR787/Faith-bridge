# Faith Bridge 2.0 — compilar, obtener claves y poner en marcha el servidor

## 1. Compilar en Android Studio

1. Instala **Android Studio Ladybug (2024.2) o posterior**.
2. *SDK Manager → SDK Platforms*: **Android 15 (API 35)**.
3. *SDK Manager → SDK Tools*: marca **Show Package Details** e instala:
   - **NDK (Side by side) 27.0.12077973** (para RNNoise),
   - **CMake 3.22.1**.
4. *File → Open* → elige la carpeta **`android-native/`** (no la raíz del repositorio).
5. Copia `android-native/local.properties.example` como `android-native/local.properties` y
   completa al menos `FAITHBRIDGE_BACKEND_URL` (modo servidor) o las claves del modo directo.
6. Espera a que termine *Gradle Sync*. Si Android Studio ofrece actualizar AGP o librerías, acepta.
7. Conecta un teléfono con **Depuración USB** activada y pulsa **Run ▶** (configuración `app`).
   Desde terminal: `./gradlew :app:assembleDebug` → `app/build/outputs/apk/debug/`.
8. Pruebas unitarias: `./gradlew :app:testDebugUnitTest`.

El CI de GitHub (`.github/workflows/ci.yml`, job `android-native`) hace lo mismo en cada push y deja
el APK de depuración como artefacto descargable.

### Errores frecuentes

| Mensaje | Solución |
|---|---|
| `NDK not configured` / `CMake 3.22.1 not found` | Instala la versión exacta del paso 3. |
| `SDK location not found` | Abre el proyecto desde Android Studio (crea `sdk.dir` en local.properties). |
| La app dice «Revisa la dirección del servidor…» | `FAITHBRIDGE_BACKEND_URL` vacío o sin `https://`, o el servidor sin `RELAY_ENABLED`. |
| `missing_key_warning` en Ajustes | Modo directo sin la clave de ese proveedor en local.properties. |

## 2. Claves API

**Nunca** pongas claves en el código ni las subas a git. En **modo servidor** (recomendado) las claves
viven solo en el servidor; en **modo directo** van en `local.properties` y quedan dentro del APK de
depuración (cualquiera podría extraerlas: úsalo solo para pruebas propias).

| Servicio | Para qué | Dónde se crea |
|---|---|---|
| **Deepgram** | Voz a texto (predeterminado) | console.deepgram.com → *API Keys → Create a New API Key* (rol *Member*). Añade saldo en *Billing*. |
| **Anthropic** | Traducción con Claude Haiku 5.5 (predeterminado) | platform.claude.com → *API Keys → Create Key*. Configura facturación. |
| **OpenAI** | Voz a texto para criollo haitiano y traducción GPT-4o mini (opcional) | platform.openai.com → *API keys → Create new secret key*. |
| **Gemini** | Traducción con Gemini Flash (opcional) | aistudio.google.com → *Get API key*. |
| **Google Cloud STT v2** | Voz a texto con Google (opcional, solo servidor) | console.cloud.google.com → crea un proyecto → *APIs & Services → Enable APIs* → **Cloud Speech-to-Text API** → *IAM → Service Accounts → Create* con el rol **Cloud Speech Client** → *Keys → Add key → JSON*. |

En modo directo, rellena en `local.properties`: `DEEPGRAM_API_KEY`, `ANTHROPIC_API_KEY`,
`OPENAI_API_KEY`, `GEMINI_API_KEY`. Google solo funciona por el servidor.

## 3. Servidor (modo proxy sin cuenta)

El backend del repositorio (`backend/`) incluye el relé v2. Variables (ver `backend/.env.example`):

| Variable | Valor |
|---|---|
| `RELAY_ENABLED` | `true` |
| `DEVICE_TOKEN_SECRET` | secreto de ≥ 32 caracteres: `openssl rand -hex 32` |
| `DEEPGRAM_API_KEY`, `ANTHROPIC_API_KEY` | obligatorias para el uso predeterminado |
| `OPENAI_API_KEY`, `GEMINI_API_KEY` | opcionales |
| `GOOGLE_CLOUD_PROJECT`, `GOOGLE_CREDENTIALS_JSON` | opcionales (JSON completo de la cuenta de servicio) |
| `DEVICE_DAILY_STT_SECONDS` | límite diario por dispositivo (predeterminado 14400 = 4 h) |
| `DEVICE_DAILY_TRANSLATION_CHARS` | predeterminado 400000 |

Con Fly.io (ver `docs/despliegue-fly.md` del repositorio):

```bash
fly secrets set DEVICE_TOKEN_SECRET=$(openssl rand -hex 32) OPENAI_API_KEY=... GEMINI_API_KEY=...
fly secrets set RELAY_ENABLED=true
fly deploy --ha=false      # aplica la migración 0004 (tablas relay_devices y relay_usage)
```

Comprueba: `curl -X POST https://TU-SERVIDOR/v2/devices -H 'content-type: application/json' -d '{}'`
debe responder `201` con un `token`. Con ese token,
`curl https://TU-SERVIDOR/v2/devices/me -H "Authorization: Bearer TOKEN"` muestra el uso de hoy y los
proveedores disponibles. El límite de gasto diario global del servidor (`daily_cost_limit_usd` en
`app_config`) también protege el relé.

## 4. Primer uso

1. Ajustes → Servicios: *Conexión* = servidor y la dirección del servidor.
2. Ajustes → Micrófono → *Probar micrófono*: el nivel debe moverse entre −30 y −12 dBFS al hablar.
3. Ajustes → *Probar transcripción*: debe aparecer texto y la latencia.
4. Opcional sin internet: descarga el modelo Vosk del idioma hablado y los modelos de ML Kit.
5. Opcional: Ajustes → Versículos → importa o descarga una Biblia para el idioma de destino.
6. Pantalla principal → idiomas → **Iniciar**.
