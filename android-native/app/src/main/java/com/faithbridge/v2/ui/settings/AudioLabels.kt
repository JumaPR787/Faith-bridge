package com.faithbridge.v2.ui.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.faithbridge.v2.R
import com.faithbridge.v2.audio.device.AudioInputDevice
import com.faithbridge.v2.audio.device.InputKind

/** Nombre legible de un micrófono: tipo + modelo (y posición para los integrados). */
fun inputDeviceName(context: Context, device: AudioInputDevice?): String {
    if (device == null) return context.getString(R.string.mic_default)
    val kind = context.getString(
        when (device.kind) {
            InputKind.BUILT_IN -> R.string.mic_kind_builtin
            InputKind.WIRED_HEADSET -> R.string.mic_kind_wired
            InputKind.USB -> R.string.mic_kind_usb
            InputKind.BLUETOOTH -> R.string.mic_kind_bluetooth
            InputKind.LINE_IN -> R.string.mic_kind_line
            InputKind.OTHER -> R.string.mic_kind_other
        },
    )
    val detail = when (device.kind) {
        // El nombre del integrado es el del teléfono; la dirección dice cuál ("bottom", "back").
        InputKind.BUILT_IN -> device.address
        else -> device.productName
    }.trim()
    return if (detail.isEmpty()) kind else "$kind · $detail"
}

@Composable
fun inputDeviceLabel(device: AudioInputDevice?): String = inputDeviceName(LocalContext.current, device)
