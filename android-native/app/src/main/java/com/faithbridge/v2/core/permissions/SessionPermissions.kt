package com.faithbridge.v2.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Permisos en tiempo de ejecución que necesita una sesión en vivo. */
object SessionPermissions {

    /** Micrófono (obligatorio) y notificaciones en Android 13+ (para ver y detener la sesión). */
    fun forSession(): List<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** En Android 12+ hace falta para usar un micrófono Bluetooth. */
    fun forBluetoothMic(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun canRecord(context: Context): Boolean = isGranted(context, Manifest.permission.RECORD_AUDIO)

    fun missing(context: Context, permissions: List<String>): List<String> =
        permissions.filterNot { isGranted(context, it) }
}
