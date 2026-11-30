package com.faithbridge.v2.service

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.faithbridge.v2.audio.AudioCaptureEngine
import com.faithbridge.v2.audio.CaptureOwner
import com.faithbridge.v2.audio.CaptureState
import com.faithbridge.v2.core.permissions.SessionPermissions
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.glossary.GlossaryRepository
import com.faithbridge.v2.stt.SpeechRecognitionController
import com.faithbridge.v2.translate.TranslationController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Servicio en primer plano de tipo "microphone": mantiene la captura viva con la pantalla
 * apagada o la app en segundo plano. Los módulos de voz y traducción se conectan a la
 * captura a través de [AudioCaptureEngine.events].
 */
@AndroidEntryPoint
class LiveSessionService : LifecycleService() {

    @Inject lateinit var engine: AudioCaptureEngine
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var status: LiveSessionStatus
    @Inject lateinit var notifications: LiveSessionNotifications
    @Inject lateinit var speech: SpeechRecognitionController
    @Inject lateinit var translation: TranslationController
    @Inject lateinit var glossary: GlossaryRepository
    @Inject lateinit var speaker: TranslationSpeaker
    @Inject lateinit var recorder: com.faithbridge.v2.history.SessionRecorder

    private var sessionJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startSession()
            ACTION_STOP -> stopSession()
            // Reinicio del sistema sin intent: un servicio de micrófono no puede volver solo.
            else -> stopSession()
        }
        return START_NOT_STICKY
    }

    private fun startSession() {
        if (sessionJob != null) return
        status.starting()
        if (!SessionPermissions.canRecord(this)) {
            status.failed(SessionFailure.PERMISSION)
            stopSelf()
            return
        }
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                LiveSessionNotifications.NOTIFICATION_ID,
                notifications.build(CaptureState.Starting),
                type,
            )
        } catch (e: Exception) {
            // ForegroundServiceStartNotAllowedException (Android 12+) o SecurityException (14+).
            Log.w(TAG, "startForeground refused", e)
            status.failed(SessionFailure.FOREGROUND_NOT_ALLOWED)
            stopSelf()
            return
        }
        acquireWakeLock()

        sessionJob = lifecycleScope.launch {
            val initial = settingsRepository.settings.first()
            if (!engine.start(CaptureOwner.SESSION, initial.audio)) {
                status.failed(SessionFailure.PERMISSION)
                stopSession()
                return@launch
            }
            status.running()
            // Los términos del glosario ayudan al motor de voz a reconocer nombres y términos bíblicos.
            speech.start(initial, glossary.keyterms(initial.languages.source))
            translation.start(initial)
            speaker.start()
            recorder.start(initial)
            launch {
                settingsRepository.settings
                    .map { it.audio }
                    .distinctUntilChanged()
                    .collect { engine.updateSettings(it) }
            }
            // Cambiar idioma, motor o conexión a mitad de sesión reconecta sin borrar el texto.
            launch {
                settingsRepository.settings
                    .map { SpeechKey(it.languages.source, it.engines.sttProvider.name, it.engines.connectionMode.name, it.engines.backendUrl, it.engines.offlineFallback) }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect {
                        val now = settingsRepository.settings.first()
                        speech.reconfigure(now, glossary.keyterms(now.languages.source))
                    }
            }
            // Idioma de destino, proveedor o ajustes de traducción: se aplican sin cortar la sesión.
            launch {
                settingsRepository.settings
                    .map { Triple(it.languages, it.engines, it.translation) }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { translation.reconfigure(settingsRepository.settings.first()) }
            }
            launch { engine.state.collect { notifications.update(it) } }
            // Si el hilo de captura termina por su cuenta (micrófono imposible de abrir o error),
            // el dueño vuelve a null: la sesión no puede seguir.
            launch {
                engine.owner.first { it == null }
                status.failed(SessionFailure.MICROPHONE)
                stopSession()
            }
        }
    }

    private fun stopSession() {
        sessionJob?.cancel()
        sessionJob = null
        recorder.stop()
        speaker.stop()
        translation.stop()
        speech.stop()
        engine.stop(CaptureOwner.SESSION)
        releaseWakeLock()
        if (status.state.value != SessionRunState.FAILED) status.idle()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Mantiene la CPU despierta con la pantalla apagada; el límite evita una fuga si algo falla. */
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FaithBridge:LiveSession").apply {
            setReferenceCounted(false)
            acquire(MAX_SESSION_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        if (sessionJob != null) {
            sessionJob?.cancel()
            sessionJob = null
            recorder.stop()
            speaker.stop()
            translation.stop()
            speech.stop()
            engine.stop(CaptureOwner.SESSION)
            if (status.state.value != SessionRunState.FAILED) status.idle()
        }
        releaseWakeLock()
        super.onDestroy()
    }

    private data class SpeechKey(val source: String, val provider: String, val mode: String, val url: String, val offline: Boolean)

    companion object {
        const val ACTION_START = "com.faithbridge.v2.action.START_SESSION"
        const val ACTION_STOP = "com.faithbridge.v2.action.STOP_SESSION"
        private const val TAG = "LiveSessionService"
        private const val MAX_SESSION_MS = 6L * 60 * 60 * 1000
    }
}
