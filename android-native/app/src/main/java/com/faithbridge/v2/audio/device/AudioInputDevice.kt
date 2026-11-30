package com.faithbridge.v2.audio.device

/** Tipo de entrada, agrupado como lo entiende una persona. */
enum class InputKind {
    BUILT_IN,
    WIRED_HEADSET,
    USB,
    BLUETOOTH,
    /** Entrada de línea: consola de sonido o sistema de la iglesia. */
    LINE_IN,
    OTHER,
}

/**
 * Micrófono disponible. [key] es estable entre reconexiones (tipo + nombre + dirección),
 * a diferencia de [deviceId], que Android cambia cada vez que se conecta el dispositivo.
 */
data class AudioInputDevice(
    val key: String,
    val deviceId: Int,
    val kind: InputKind,
    val productName: String,
    val address: String,
) {
    val isExternal: Boolean get() = kind != InputKind.BUILT_IN
    val needsBluetoothRouting: Boolean get() = kind == InputKind.BLUETOOTH
}
