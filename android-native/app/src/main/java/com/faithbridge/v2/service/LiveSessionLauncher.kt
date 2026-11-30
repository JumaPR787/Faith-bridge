package com.faithbridge.v2.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Inicia y detiene la sesión en vivo. Debe llamarse con la app visible: Android 14+ no deja
 * iniciar un servicio de micrófono desde segundo plano.
 */
object LiveSessionLauncher {
    fun start(context: Context) {
        val intent = Intent(context, LiveSessionService::class.java).setAction(LiveSessionService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, LiveSessionService::class.java).setAction(LiveSessionService.ACTION_STOP)
        context.startService(intent)
    }
}
