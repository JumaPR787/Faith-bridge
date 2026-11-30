package com.faithbridge.v2.audio.device

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abre el canal de voz Bluetooth (SCO o LE Audio) para grabar desde un micrófono inalámbrico.
 * Android 12+: setCommunicationDevice. Android 8–11: startBluetoothSco.
 * El micrófono Bluetooth trabaja a 16 kHz como máximo (8 kHz en auriculares antiguos).
 */
@Singleton
class BluetoothMicRouter @Inject constructor(
    private val audioManager: AudioManager,
) {
    private var active = false

    @SuppressLint("MissingPermission")
    fun route(device: AudioDeviceInfo): Boolean {
        release()
        active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val target = audioManager.availableCommunicationDevices.firstOrNull { it.id == device.id }
                ?: audioManager.availableCommunicationDevices.firstOrNull { it.type == device.type }
            target != null && runCatching { audioManager.setCommunicationDevice(target) }.getOrDefault(false)
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
                true
            }.getOrDefault(false)
        }
        return active
    }

    fun release() {
        if (!active) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
        }
        active = false
    }
}
