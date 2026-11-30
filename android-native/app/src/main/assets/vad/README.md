# Silero VAD v5

`silero_vad.onnx` descargado de https://github.com/snakers4/silero-vad
(`src/silero_vad/data/silero_vad.onnx`, SHA-256
f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31). Licencia MIT, © Silero Team.

Entradas: `input` float [1, 64 + 512] (contexto + ventana a 16 kHz), `state` float [2, 1, 128],
`sr` int64 escalar. Salidas: `output` [1, 1] (probabilidad de voz), `stateN` [2, 1, 128].
