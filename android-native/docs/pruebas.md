# Lista de pruebas — latencia y micrófono a distancia

Anota en cada prueba: teléfono y versión de Android, red, motor de voz, traductor y las cifras.

## Cómo leer la latencia

- **En pantalla:** chip de latencia = voz captada → traducción dibujada (o voz → texto si no se
  traduce). Muestra la última y la habitual (p50). Verde < 1 s, ámbar < 1,5 s, rojo > 1,5 s.
- **Por etapa:** `adb logcat -s FB-Latency` imprime cada 25 mediciones p50/p95 de
  `CAPTURE` (proceso de 10 ms de audio), `STT` (voz → texto), `TRANSLATION` (voz → primera palabra
  traducida) y `UI` (voz → traducción visible).
- **Objetivos:** CAPTURE p50 < 2 ms; STT parcial p50 < 500 ms; UI p50 < 1000 ms, p95 < 1500 ms
  con Deepgram + Claude Haiku en Wi-Fi.

## A. Latencia

| # | Prueba | Pasos | Esperado |
|---|---|---|---|
| A1 | Base Wi-Fi | es→en, Deepgram + Claude, 5 min de lectura continua | UI p50 < 1 s |
| A2 | Datos móviles 4G/5G | Igual que A1 sin Wi-Fi | UI p50 < 1,3 s |
| A3 | Parciales | Frase larga (> 20 palabras) | La traducción empieza antes de terminar la frase; sin vaciarse la pantalla |
| A4 | Traducción final | Comparar parcial y final | El texto atenuado pasa a normal; no hay saltos bruscos |
| A5 | Proveedores | Repetir A1 con Gemini y GPT-4o mini | Anotar p50/p95 de cada uno |
| A6 | Voz OpenAI | ht→es (criollo haitiano) | Texto cada ~2,5 s; aviso de motor sustituto |
| A7 | Detección automática | Origen «Detectar», alternar es/en en la misma charla | Se detecta y traduce cada idioma; si se habla el idioma de destino se muestra tal cual |
| A8 | Pantalla apagada | Iniciar, bloquear el teléfono 30 min | La notificación sigue; al desbloquear el texto está completo |
| A9 | Batería y calor | Sesión de 60 min con pantalla encendida | Anotar % de batería; sin cortes |

## B. Red y respaldo

| # | Prueba | Pasos | Esperado |
|---|---|---|---|
| B1 | Corte breve | Modo avión 5 s a mitad de frase y volver | «Reconectando»; no se pierde lo dicho (hasta 15 s) |
| B2 | Corte largo con modelos | Modelos Vosk + ML Kit descargados, modo avión 2 min | Pasa a «Modo sin internet» y vuelve solo a la nube entre frases |
| B3 | Corte largo sin modelos | Igual sin modelos | Aviso claro; al volver la red, reconecta |
| B4 | Cambio Wi-Fi ↔ datos | Salir del alcance del Wi-Fi | Reconexión en < 5 s |
| B5 | Cuota | Servidor con `DEVICE_DAILY_STT_SECONDS=60` | Al minuto, aviso de límite y paso a Vosk si hay modelo |
| B6 | Token | Revocar el dispositivo en la base (`revoked_at`) | La app pide un token nuevo y sigue |

## C. Micrófono a distancia (Modo Distancia)

Graba la misma lectura (2 min, voz normal de predicador) a cada distancia. Calidad = palabras
correctas / palabras dichas en el texto final.

| # | Distancia / condición | Sin Modo Distancia | Con Modo Distancia | Esperado |
|---|---|---|---|---|
| C1 | 1 m, sala silenciosa | | | > 95 % en ambos |
| C2 | 3 m | | | Con Modo Distancia ≥ sin él |
| C3 | 5 m | | | Nivel entre −30 y −12 dBFS con AGC |
| C4 | 10 m (fondo de la iglesia) | | | Texto utilizable; anotar % |
| C5 | 5 m + música de fondo | | | RNNoise reduce falsos textos |
| C6 | 5 m + murmullo de gente | | | La detección de voz no envía silencio (chip de voz) |
| C7 | Ganancia | Mover el deslizador 0→30 dB en vivo | | El nivel cambia sin cortes ni saturación (sin aviso rojo) |
| C8 | UNPROCESSED | Activar/desactivar en Ajustes | | Anotar qué da mejor resultado en ese teléfono |

## D. Entradas externas

| # | Entrada | Pasos | Esperado |
|---|---|---|---|
| D1 | Consola por interfaz USB | Elegir el dispositivo USB | Estado muestra «USB · nombre»; nivel estable |
| D2 | Consola por cable de línea a audífonos (TRRS) | Elegir «Audífonos con cable» | Sin saturación: bajar la salida de la consola si aparece el aviso |
| D3 | Micrófono Bluetooth | Conceder permiso; elegir Bluetooth | Funciona a 16 kHz; aviso de RNNoise no disponible es normal |
| D4 | Desconectar en vivo | Quitar el USB durante la sesión | Pasa al micrófono del teléfono sin cortar; al reconectar vuelve al USB |
| D5 | Otra app usa el micrófono | Abrir la grabadora durante la sesión | Aviso «Android silenció el micrófono» |

## E. Traducción, glosario y versículos

| # | Prueba | Esperado |
|---|---|---|
| E1 | Decir «Espíritu Santo», «Santa Cena», nombres (Moisés, Pablo) | Se reconocen y traducen como en el glosario |
| E2 | Editar un término del glosario y repetir | La nueva traducción se aplica en la siguiente frase |
| E3 | Instalar KJV, en Ajustes elegirla para inglés; decir «Juan 3:16 dice: porque de tal manera amó Dios al mundo…» | La traducción usa la redacción de la KJV |
| E4 | «primera de Corintios 13:4 al 7», «Salmo 23 versículos 1 al 3» | Detectados (usa la versión instalada) |
| E5 | Los 7 idiomas | Probar al menos es↔en, es→pt, es→fr, es→ht, en→ko, en→zh |
| E6 | Idioma añadido (p. ej. «de», Deutsch) | La traducción llega por el LLM |

## F. Interfaz y otros

| # | Prueba | Esperado |
|---|---|---|
| F1 | Pantalla completa en proyector (HDMI/Chromecast) | Solo traducción, blanco sobre negro, sin barras; no se apaga |
| F2 | A−/A+ y modo oscuro | Se aplican al instante y se recuerdan |
| F3 | Lectura en voz alta con audífonos | Lee cada frase final; sin audífonos no suena (por defecto) |
| F4 | Interfaz en inglés | Ajustes → Idioma de la app → English: todos los textos cambian |
| F5 | Historial | Tras detener, la sesión aparece; buscar una palabra la encuentra |
| F6 | Exportar | TXT y PDF guardados y compartidos (WhatsApp, correo) se abren bien, con acentos y CJK |
| F7 | Actualización | Instalar una versión anterior, crear glosario, actualizar: el glosario sigue (migración 1→2) |
