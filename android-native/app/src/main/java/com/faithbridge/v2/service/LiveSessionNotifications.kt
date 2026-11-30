package com.faithbridge.v2.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.faithbridge.v2.MainActivity
import com.faithbridge.v2.R
import com.faithbridge.v2.audio.CaptureState
import com.faithbridge.v2.ui.settings.inputDeviceName
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Notificación permanente de la sesión: muestra el micrófono en uso y permite detenerla. */
@Singleton
class LiveSessionNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(state: CaptureState): Notification {
        ensureChannel()
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            context,
            1,
            Intent(context, LiveSessionService::class.java).setAction(LiveSessionService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(describe(state))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, context.getString(R.string.notification_stop), stop)
            .build()
    }

    @SuppressLint("MissingPermission") // se comprueba arriba en Android 13+
    fun update(state: CaptureState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        manager.notify(NOTIFICATION_ID, build(state))
    }

    private fun describe(state: CaptureState): String = when (state) {
        CaptureState.Idle, CaptureState.Starting -> context.getString(R.string.capture_starting)
        is CaptureState.Failed -> context.getString(R.string.capture_failed)
        is CaptureState.Running -> when {
            state.silenced -> context.getString(R.string.capture_silenced)
            else -> context.getString(R.string.notification_listening, inputDeviceName(context, state.device))
        }
    }

    companion object {
        const val CHANNEL_ID = "live_session"
        const val NOTIFICATION_ID = 1001
    }
}
