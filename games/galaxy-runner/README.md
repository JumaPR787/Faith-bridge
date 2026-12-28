# Galaxy Runner (Roblox)

Juego de carrera infinita en el espacio con Evan y su compañero Wobi.

## Cómo cargarlo en Roblox Studio

1. Abre Roblox Studio y crea un lugar nuevo con la plantilla **Baseplate**.
2. Abre **View → Command Bar** (Vista → Barra de comandos).
3. Copia todo el contenido de `studio/01_build_world.luau`, pégalo en la barra y pulsa Enter.
4. En Output debe salir: `[Galaxy Runner] World built: 432 parts, 10 track segments, 60 asteroids.`
5. Guarda el lugar (File → Save to Roblox).

Puedes volver a ejecutar el script cuando quieras: borra lo que construyó antes y lo vuelve a crear.

## Pasos

| Paso | Archivo | Estado |
|---|---|---|
| 2a Mundo | `studio/01_build_world.luau` | listo |
| 2b Bucle de juego | — | pendiente |
| 2c Progresión | — | pendiente |

## Estructura que crea el paso 2a

```
Workspace.GalaxyRunner
  Hub         SpawnPlatform, PlatformTrim, SpawnLocation, EggPedestal, SellRing, StartGate
  Track       Segment_01 … Segment_10 (Lane_Left/Center/Right, Divider_*, Rail_*, SideWall_*, Obstacles/, Coins/)
  Background  Planets/ (7 planetas y una luna), Asteroids/ (60 asteroides low-poly)
ServerStorage.GalaxyRunnerTemplates.TrackSegment
ReplicatedStorage.GalaxyRunnerShared.WorldConfig
Lighting: GR_Sky, GR_Atmosphere, GR_Bloom, GR_ColorCorrection
```

Medidas: 3 carriles de 8 studs (x = -8, 0, 8), segmentos de 64 studs, la pista sale del hub hacia -Z desde z = -30.
