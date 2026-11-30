package com.faithbridge.v2.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import com.faithbridge.v2.core.di.ApplicationScope
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.translate.TranslationController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lee en voz alta cada frase traducida terminada.
 * Por defecto solo con audífonos conectados: por el altavoz, el micrófono volvería a captar
 * la traducción y la transcribiría. Si se acumulan frases, se saltan las viejas para seguir
 * al ritmo de quien habla.
 */
@Singleton
class TranslationSpeaker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioManager: AudioManager,
    private val translation: TranslationController,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var tts: TextToSpeech? = null

    @Volatile
    private var ready = false
    private var job: Job? = null
    private val spoken = HashSet<Long>()
    private var pending = 0
    private var currentLanguage: String? = null

    fun start() {
        if (job != null) return
        spoken.clear()
        // Las frases que ya estaban traducidas al empezar no se leen.
        translation.state.value.items.forEach { spoken += it.id }
        tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (!ready) Log.w(TAG, "TextToSpeech init failed: $status")
        }.apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    synchronized(this@TranslationSpeaker) { pending = (pending - 1).coerceAtLeast(0) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = onDone(utteranceId)
            })
        }
        job = scope.launch {
            combine(settings.settings, translation.state) { s, state -> s to state }.collect { (s, state) ->
                val engine = tts ?: return@collect
                val target = s.languages.target
                for (item in state.items) {
                    if (!item.final || item.failed || item.id in spoken) continue
                    spoken += item.id
                    if (!ready || !s.speech.ttsEnabled || target == Languages.NONE) continue
                    if (s.speech.headphonesOnly && !headphonesConnected()) continue
                    if (currentLanguage != target) {
                        engine.setLanguage(Locale.forLanguageTag(target))
                        currentLanguage = target
                    }
                    engine.setSpeechRate(s.speech.rate)
                    val mode = synchronized(this@TranslationSpeaker) {
                        if (pending >= MAX_QUEUE) {
                            pending = 0
                            TextToSpeech.QUEUE_FLUSH
                        } else {
                            TextToSpeech.QUEUE_ADD
                        }
                    }
                    synchronized(this@TranslationSpeaker) { pending++ }
                    engine.speak(item.text, mode, Bundle(), "fb-${item.id}")
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
        currentLanguage = null
        pending = 0
    }

    private fun headphonesConnected(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }

    private companion object {
        const val TAG = "TranslationSpeaker"
        const val MAX_QUEUE = 3
        val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
    }
}
