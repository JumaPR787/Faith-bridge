# Taller de Santa

Web app (Next.js App Router + TypeScript + Tailwind v4) para que madres y padres creen un video navideño donde Santa
saluda a cada hijo por su nombre: foto en marco dorado, gustos y logros, pista secreta del regalo y cierre familiar.

Funciona **de inmediato y sin claves**: guion por plantillas, voz del navegador y un Santa animado compuesto en `<canvas>`.
Los servicios de servidor están listos para cambiar a IA / ElevenLabs / HeyGen con variables de entorno.

```bash
npm install
npm run dev        # http://localhost:3000
npm run build && npm start
```

## Flujo

1. **Destinatarios** — 1 a 5 niños en el mismo video.
2. **Niños** — nombre (+ pronunciación), foto, gustos, logros, ocasión especial, pista secreta; vista previa en vivo.
   Foto familiar/con Santa para el cierre.
3. **Idioma y tono** — español, inglés o bilingüe (saludo/pistas en uno, cierre en el otro); tono cariñoso, divertido o mágico.
4. **Guion** — `POST /api/script` genera las escenas (saludo → tarjeta de cada niño → pistas → cierre). Todo es editable.
5. **Generar** — `POST /api/render` + `POST /api/voice` por escena, con pantalla de carga del Polo Norte.
6. **Resultado** — reproductor con subtítulos, voz y música; descarga (MediaRecorder) y compartir por WhatsApp.

## Arquitectura

```
app/
  page.tsx                landing
  crear/page.tsx          wizard de 4 pasos + pantalla de carga
  resultado/page.tsx      reproductor, descarga, WhatsApp
  api/script|voice|avatar|render/route.ts   endpoints de servidor
components/
  steps/                  StepRecipients, StepChildren, StepStyle, StepScript
  ChildPreview, PhotoInput, TagPicker, GeneratingScreen, VideoPlayer, SantaIllustration
lib/
  types.ts  utils.ts  samples.ts  store.tsx (contexto + sessionStorage)
  script.ts               plantillas de guion (es/en × 3 tonos); esqueleto para la IA
  renderer.ts             compositor canvas: taller, Santa, marcos dorados, regalos, pergamino, subtítulos
  player.ts               motor de reproducción (línea de tiempo, voz, música, grabación)
  music.ts  image.ts  api.ts
  services/               interfaces + proveedores (mock / reales)
    types.ts config.ts script.ts voice.ts avatar.ts render.ts
```

## Conectar proveedores reales

Copia `.env.example` a `.env.local`. Cada servicio se activa si hay clave y vuelve al mock si falla o si pones
`*_PROVIDER=mock`.

| Servicio | Variables | Archivo | Endpoint |
|---|---|---|---|
| Guion con IA (Anthropic) | `ANTHROPIC_API_KEY`, `SCRIPT_MODEL` | `lib/services/script.ts` | `POST /api/script` |
| Voz de Santa (ElevenLabs) | `ELEVENLABS_API_KEY`, `ELEVENLABS_VOICE_ID_ES/EN` | `lib/services/voice.ts` | `POST /api/voice` |
| Avatar + lip-sync (HeyGen) | `HEYGEN_API_KEY`, `HEYGEN_AVATAR_ID` | `lib/services/avatar.ts` | `POST/GET /api/avatar` |
| Composición final | — | `lib/services/render.ts` | `POST /api/render` |

**Estado de cada integración (importante):**

- Probado de punta a punta: todo el flujo mock, los cuatro endpoints en modo mock, la reproducción, la grabación y la descarga.
- **Sin probar contra las APIs reales** (no había claves en el entorno de desarrollo): los adaptadores de Anthropic,
  ElevenLabs y HeyGen están escritos según sus APIs públicas; verifica campos y modelos con su documentación vigente.
- Con ElevenLabs activo, el cliente recibe un MP3 por escena, lo reproduce y lo mezcla en la grabación (ruta de código sin probar).
- HeyGen exige una `audioUrl` pública: falta el paso de subir el audio a tu almacenamiento (S3, Vercel Blob…) y
  el compositor aún no pinta el clip del avatar (hoy se dibuja el Santa vectorial). Es el siguiente paso natural.
- Para MP4 de calidad de producción, enviar el manifiesto de `/api/render` a un worker (Remotion / FFmpeg) que combine
  fotos, audio y clips; hoy la composición se hace en el navegador.

## Límites del modo demostración

- La voz de la vista previa es `speechSynthesis` (depende de las voces del dispositivo) y **no queda en el archivo**;
  el archivo descargado lleva imagen, subtítulos y música.
- La grabación es en tiempo real (el video dura ~1–2 min) y requiere mantener la pestaña visible.
  Se descarga MP4 (H.264) si el navegador lo permite; si no, WebM (en el Chromium de pruebas, sin H.264, salió WebM; MP4 no se pudo verificar aquí).
- Los navegadores no pueden adjuntar un archivo a WhatsApp con un enlace: en móvil se usa la hoja de compartir del sistema;
  en escritorio se abre WhatsApp con el texto y se adjunta el archivo descargado.
- Estado en `sessionStorage` (las fotos se reducen a ≤900 px). No hay cuentas ni base de datos.

## Privacidad

Las fotos de los niños **no se envían** a ningún endpoint del servidor en este código (se quitan antes de llamar a
`/api/script` y `/api/render`). Si conectas un avatar remoto que reciba fotos, pide consentimiento parental y define retención.
