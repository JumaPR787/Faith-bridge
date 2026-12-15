# Taller de Santa — diseño

## Intención
Que madres y padres generen en minutos un video navideño donde Santa saluda a cada hijo por su nombre, muestra su foto en marco dorado, menciona gustos/logros/cumpleaños, da una pista secreta del regalo y cierra con mensaje familiar.

## Metas / no-metas
- Meta: flujo completo (wizard → guion editable → carga → reproductor/descarga/WhatsApp) funcionando sin claves externas.
- Meta: servicios de servidor intercambiables (guion IA, voz TTS, avatar) listos para conectar proveedores reales.
- No-meta: backend persistente, cuentas, pagos. Anti-meta: mezclar código con la app de iglesia existente.

## Enfoque elegido
Carpeta independiente `taller-de-santa/` (Next.js App Router + TS + Tailwind). Composición del video en `<canvas>` en el navegador (mock), grabada con MediaRecorder. Alternativas descartadas: render server-side con FFmpeg/Remotion (requiere infraestructura; queda como camino de producción vía `/api/render`).

## Decisiones
- Estado del wizard en contexto React + sessionStorage; fotos redimensionadas en el cliente.
- Guion = lista de escenas (saludo → tarjeta por niño → pistas → cierre) editables.
- Proveedores por variables de entorno; sin claves se usa mock (plantillas, voz del navegador, Santa vectorial animado).
