package com.faithbridge.v2.core.di

import com.faithbridge.v2.audio.AudioCaptureEngine
import com.faithbridge.v2.audio.AudioEventSource
import com.faithbridge.v2.net.ConnectivityMonitor
import com.faithbridge.v2.net.NetworkState
import com.faithbridge.v2.stt.SpeechRecognitionController
import com.faithbridge.v2.translate.UtteranceSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    /**
     * Un solo cliente para toda la app: reutiliza conexiones TLS y el pool de hilos.
     * - pingInterval: detecta en ~10 s una conexión muerta (Wi-Fi que cambia, túnel caído).
     * - readTimeout 0: los WebSocket de voz pasan minutos sin que el servidor escriba.
     */
    /** La traducción escucha las frases que produce el reconocimiento de voz. */
    @Provides
    fun provideUtteranceSource(speech: SpeechRecognitionController): UtteranceSource = UtteranceSource { speech.updates }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SourcesModule {
    @Binds
    abstract fun bindAudioEventSource(impl: AudioCaptureEngine): AudioEventSource

    @Binds
    abstract fun bindNetworkState(impl: ConnectivityMonitor): NetworkState
}
