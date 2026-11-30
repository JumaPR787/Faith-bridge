package com.faithbridge.v2.audio.device

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** Lista y vigila los micrófonos: integrado, USB, Bluetooth, cable y entrada de línea. */
@Singleton
class AudioInputDevices @Inject constructor(
    private val audioManager: AudioManager,
) {
    fun current(): List<AudioInputDevice> =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .mapNotNull { it.toInputDevice() }
            .distinctBy { it.key }
            .sortedWith(compareBy({ it.kind.ordinal }, { it.productName }))

    /** Emite la lista al suscribirse y cada vez que se conecta o desconecta un micrófono. */
    val devices: Flow<List<AudioInputDevice>> = callbackFlow {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                trySend(current())
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                trySend(current())
            }
        }
        trySend(current())
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        awaitClose { audioManager.unregisterAudioDeviceCallback(callback) }
    }.distinctUntilChanged()

    /** AudioDeviceInfo actual para una clave guardada, o null si no está conectado. */
    fun findInfo(key: String?): AudioDeviceInfo? {
        if (key.isNullOrEmpty()) return null
        return audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.toInputDevice()?.key == key }
    }

    fun findById(deviceId: Int): AudioInputDevice? =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.id == deviceId }
            ?.toInputDevice()

    companion object {
        /** Clasifica un AudioDeviceInfo; null para entradas que no son micrófonos (telefonía, FM…). */
        fun kindOf(type: Int): InputKind? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> InputKind.BUILT_IN
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> InputKind.WIRED_HEADSET
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_USB_HEADSET -> InputKind.USB
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> InputKind.BLUETOOTH
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE -> InputKind.LINE_IN
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_DOCK -> InputKind.OTHER
            else -> null
        }

        fun keyOf(kind: InputKind, type: Int, productName: String, address: String): String =
            listOf(kind.name, type.toString(), productName, address).joinToString("|")

        private fun AudioDeviceInfo.toInputDevice(): AudioInputDevice? {
            if (!isSource) return null
            val kind = kindOf(type) ?: return null
            val name = productName?.toString()?.trim().orEmpty()
            val addr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) address.orEmpty() else ""
            return AudioInputDevice(
                key = keyOf(kind, type, name, addr),
                deviceId = id,
                kind = kind,
                productName = name,
                address = addr,
            )
        }
    }
}
