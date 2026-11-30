package com.faithbridge.v2.core.di

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.faithbridge.v2.audio.dsp.AiNoiseSuppressorFactory
import com.faithbridge.v2.audio.dsp.RnNoise
import com.faithbridge.v2.audio.vad.EnergyVad
import com.faithbridge.v2.audio.vad.SileroVad
import com.faithbridge.v2.audio.vad.VoiceActivityDetector
import com.faithbridge.v2.audio.vad.VoiceActivityDetectorFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AudioModule {

    @Provides
    @Singleton
    fun provideAudioManager(@ApplicationContext context: Context): AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** RNNoise nativo; devuelve null si libfbrnnoise.so no existe para la ABI del teléfono. */
    @Provides
    @Singleton
    fun provideAiNoiseSuppressorFactory(): AiNoiseSuppressorFactory = RnNoise

    /** Silero VAD desde assets; si el modelo o ONNX Runtime fallan, detección por energía. */
    @Provides
    @Singleton
    fun provideVadFactory(@ApplicationContext context: Context): VoiceActivityDetectorFactory {
        val model: ByteArray? by lazy {
            runCatching { context.assets.open(SileroVad.ASSET_PATH).use { it.readBytes() } }
                .onFailure { Log.w(TAG, "Silero model not found", it) }
                .getOrNull()
        }
        return VoiceActivityDetectorFactory {
            val bytes = model
            val silero: VoiceActivityDetector? = bytes?.let {
                runCatching { SileroVad(it) }
                    .onFailure { e -> Log.w(TAG, "Silero VAD unavailable, using energy VAD", e) }
                    .getOrNull()
            }
            silero ?: EnergyVad()
        }
    }

    private const val TAG = "AudioModule"
}
