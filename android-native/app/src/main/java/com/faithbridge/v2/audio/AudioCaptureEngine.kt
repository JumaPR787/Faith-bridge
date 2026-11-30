package com.faithbridge.v2.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.AudioRouting
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import com.faithbridge.v2.audio.device.AudioInputDevices
import com.faithbridge.v2.audio.device.BluetoothMicRouter
import com.faithbridge.v2.audio.device.InputKind
import com.faithbridge.v2.audio.dsp.AiNoiseSuppressorFactory
import com.faithbridge.v2.audio.vad.VoiceActivityDetectorFactory
import com.faithbridge.v2.domain.model.AudioSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Captura del micrófono en un hilo dedicado de prioridad URGENT_AUDIO.
 *
 * - Lee bloques de 10 ms de AudioRecord en modo bloqueante (sin corrutinas en el camino
 *   crítico) y los pasa por [AudioProcessingChain].
 * - Publica [events] (voz lista para el motor de voz), [level] (medidor, 20 veces por segundo)
 *   y [state].
 * - Reabre la grabación sin perder la sesión si cambia el micrófono, se desconecta uno
 *   externo o el sistema invalida el AudioRecord.
 */
@Singleton
class AudioCaptureEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioManager: AudioManager,
    private val inputDevices: AudioInputDevices,
    private val bluetooth: BluetoothMicRouter,
    private val sourceSelector: AudioSourceSelector,
    private val vadFactory: VoiceActivityDetectorFactory,
    private val noiseSuppressorFactory: AiNoiseSuppressorFactory,
) : AudioEventSource {
    private val _events = MutableSharedFlow<AudioEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Audio con voz para el motor de voz. Un consumidor lento pierde lo más viejo, nunca bloquea la captura. */
    override val events: SharedFlow<AudioEvent> = _events.asSharedFlow()

    private val _level = MutableStateFlow(AudioLevel.SILENT)
    val level: StateFlow<AudioLevel> = _level.asStateFlow()

    private val _state = MutableStateFlow<CaptureState>(CaptureState.Idle)
    val state: StateFlow<CaptureState> = _state.asStateFlow()

    private val _owner = MutableStateFlow<CaptureOwner?>(null)
    val owner: StateFlow<CaptureOwner?> = _owner.asStateFlow()

    /** Tiempo medio de proceso de un bloque de 10 ms (etapa "captura" de la latencia), en ms. */
    private val _processingMs = MutableStateFlow(0f)
    val processingMs: StateFlow<Float> = _processingMs.asStateFlow()

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var captureThread: CaptureThread? = null

    @Volatile
    private var settings = AudioSettings()
    private val reopenRequested = AtomicBoolean(false)

    @Volatile
    private var currentDeviceId: Int? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val preferred = settings.preferredInputDeviceKey ?: return
            val found = inputDevices.findInfo(preferred) ?: return
            if (found.id != currentDeviceId) reopenRequested.set(true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val current = currentDeviceId ?: return
            if (removedDevices.any { it.id == current }) reopenRequested.set(true)
        }
    }

    val isRunning: Boolean get() = synchronized(lock) { captureThread?.isAlive == true }

    /**
     * Empieza a capturar. Si ya se está capturando, una sesión toma el control de una prueba
     * de micrófono sin reiniciar la grabación. Devuelve false si falta el permiso.
     */
    fun start(owner: CaptureOwner, audioSettings: AudioSettings): Boolean = synchronized(lock) {
        updateSettings(audioSettings)
        val running = captureThread
        if (running != null && running.isAlive) {
            if (owner == CaptureOwner.SESSION) _owner.value = CaptureOwner.SESSION
            return true
        }
        if (!hasRecordPermission()) {
            _state.value = CaptureState.Failed(CaptureError.PERMISSION_DENIED)
            return false
        }
        _owner.value = owner
        _state.value = CaptureState.Starting
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        captureThread = CaptureThread().also { it.start() }
        true
    }

    /** Aplica ajustes en vivo. Los que exigen reabrir el micrófono lo hacen sin cortar la sesión. */
    fun updateSettings(audioSettings: AudioSettings) {
        val old = settings
        settings = audioSettings
        if (old.preferredInputDeviceKey != audioSettings.preferredInputDeviceKey ||
            old.preferUnprocessed != audioSettings.preferUnprocessed ||
            old.systemNoiseSuppression != audioSettings.systemNoiseSuppression
        ) {
            reopenRequested.set(true)
        }
    }

    /** Detiene la captura. Una prueba de micrófono no puede detener una sesión en vivo. */
    fun stop(owner: CaptureOwner) {
        val thread: CaptureThread
        synchronized(lock) {
            if (owner == CaptureOwner.MIC_TEST && _owner.value == CaptureOwner.SESSION) return
            thread = captureThread ?: return
            captureThread = null
            _owner.value = null
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        }
        thread.requestStop()
        thread.join(STOP_JOIN_MS)
    }

    private fun hasRecordPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun emit(event: AudioEvent) {
        _events.tryEmit(event)
    }

    /** Una grabación abierta con sus efectos y escuchas. */
    private inner class RecorderSession(
        val record: AudioRecord,
        val sampleRate: Int,
        val source: Int,
        val systemNoiseSuppressor: NoiseSuppressor?,
        val preferredDeviceMissing: Boolean,
    ) : AutoCloseable {
        val blockSamples = AudioConstants.samplesFor(AudioConstants.READ_BLOCK_MS, sampleRate)

        @Volatile
        var silenced = false

        private val recordingCallback: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                    val mine = configs.firstOrNull { it.clientAudioSessionId == record.audioSessionId }
                    val nowSilenced = mine?.isClientSilenced == true
                    if (nowSilenced != silenced) {
                        silenced = nowSilenced
                        publishRunning()
                    }
                }
            }.also { audioManager.registerAudioRecordingCallback(it, mainHandler) }
        } else {
            null
        }

        private val routingListener = AudioRouting.OnRoutingChangedListener { _ -> publishRunning() }

        init {
            record.addOnRoutingChangedListener(routingListener, mainHandler)
        }

        @Volatile
        var chain: AudioProcessingChain? = null

        fun publishRunning() {
            val routed = record.routedDevice
            currentDeviceId = routed?.id
            val device = routed?.let { inputDevices.findById(it.id) }
            val c = chain
            _state.value = CaptureState.Running(
                owner = _owner.value ?: CaptureOwner.SESSION,
                device = device,
                preferredDeviceMissing = preferredDeviceMissing,
                captureRate = sampleRate,
                audioSource = AudioSourceSelector.nameOf(source),
                aiNoiseSuppressionActive = c?.aiNoiseSuppressionActive == true,
                aiNoiseSuppressionSupported = c?.aiNoiseSuppressionSupported == true,
                systemNoiseSuppressionActive = systemNoiseSuppressor?.enabled == true,
                vad = if (settings.vadEnabled) c?.vadName else null,
                silenced = silenced,
            )
        }

        override fun close() {
            record.removeOnRoutingChangedListener(routingListener)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (recordingCallback as? AudioManager.AudioRecordingCallback)
                    ?.let { runCatching { audioManager.unregisterAudioRecordingCallback(it) } }
            }
            runCatching { record.stop() }
            record.release()
            systemNoiseSuppressor?.release()
            currentDeviceId = null
        }
    }

    private inner class CaptureThread : Thread("fb-audio-capture") {
        @Volatile
        private var stopRequested = false

        fun requestStop() {
            stopRequested = true
        }

        override fun run() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var recorder: RecorderSession? = null
            var chain: AudioProcessingChain? = null
            var buffer = ShortArray(0)
            var failures = 0
            val emitter: (AudioEvent) -> Unit = ::emit
            val meter = LevelAccumulator()
            var lastAiState: Boolean? = null
            var lastVadState: Boolean? = null
            var processingAverageMs = 0f
            var failed = false

            try {
                reopenRequested.set(false)
                while (!stopRequested) {
                    if (recorder == null || reopenRequested.getAndSet(false)) {
                        chain?.flush(System.nanoTime(), emitter)
                        recorder?.close()
                        recorder = null
                        val opened = openRecorder(settings)
                        if (opened == null) {
                            failures++
                            _state.value = CaptureState.Failed(CaptureError.MIC_UNAVAILABLE)
                            if (failures >= MAX_OPEN_FAILURES) {
                                failed = true
                                break
                            }
                            Thread.sleep(RETRY_DELAY_MS)
                            continue
                        }
                        failures = 0
                        if (chain == null || chain.captureRate != opened.sampleRate) {
                            chain?.close()
                            chain = AudioProcessingChain(opened.sampleRate, noiseSuppressorFactory, vadFactory.create())
                        }
                        if (buffer.size < opened.blockSamples) buffer = ShortArray(opened.blockSamples)
                        opened.chain = chain
                        recorder = opened
                        opened.publishRunning()
                    }

                    val rec = recorder ?: continue
                    val read = rec.record.read(buffer, 0, rec.blockSamples, AudioRecord.READ_BLOCKING)
                    if (read < 0) {
                        Log.w(TAG, "AudioRecord.read returned $read; reopening")
                        reopenRequested.set(true)
                        continue
                    }
                    if (read == 0) continue

                    val now = System.nanoTime()
                    val audio = settings
                    val level = chain!!.process(buffer, read, now, ProcessingParams.from(audio), emitter)
                    val elapsedMs = (System.nanoTime() - now) / 1_000_000f
                    processingAverageMs = processingAverageMs * 0.95f + elapsedMs * 0.05f
                    meter.add(level, now)?.let {
                        _level.value = it
                        _processingMs.value = processingAverageMs
                    }

                    if (lastAiState != chain.aiNoiseSuppressionActive || lastVadState != audio.vadEnabled) {
                        lastAiState = chain.aiNoiseSuppressionActive
                        lastVadState = audio.vadEnabled
                        rec.publishRunning()
                    }
                }
            } catch (_: InterruptedException) {
                // Detención solicitada durante una espera.
            } catch (t: Throwable) {
                Log.e(TAG, "Capture thread failed", t)
                failed = true
                _state.value = CaptureState.Failed(CaptureError.UNEXPECTED)
            } finally {
                chain?.flush(System.nanoTime(), emitter)
                chain?.close()
                recorder?.close()
                bluetooth.release()
                _level.value = AudioLevel.SILENT
                if (!failed) _state.value = CaptureState.Idle
                synchronized(lock) {
                    if (captureThread === this) {
                        captureThread = null
                        _owner.value = null
                        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openRecorder(audio: AudioSettings): RecorderSession? {
        if (!hasRecordPermission()) return null
        val preferred = inputDevices.findInfo(audio.preferredInputDeviceKey)
        val preferredMissing = audio.preferredInputDeviceKey != null && preferred == null
        val isBluetooth = preferred != null && AudioInputDevices.kindOf(preferred.type) == InputKind.BLUETOOTH
        if (isBluetooth) bluetooth.route(preferred!!) else bluetooth.release()

        // Bluetooth entrega 16 kHz como máximo: capturar a 48 kHz solo añadiría remuestreo.
        val rates = if (isBluetooth) {
            listOf(AudioConstants.CAPTURE_RATE_FALLBACK, AudioConstants.CAPTURE_RATE_HIGH)
        } else {
            listOf(AudioConstants.CAPTURE_RATE_HIGH, AudioConstants.CAPTURE_RATE_FALLBACK)
        }
        for (rate in rates) {
            for (source in sourceSelector.candidates(audio.preferUnprocessed)) {
                val record = buildRecord(source, rate) ?: continue
                if (preferred != null) record.setPreferredDevice(preferred)
                val ns = if (audio.systemNoiseSuppression && NoiseSuppressor.isAvailable()) {
                    runCatching { NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
                } else {
                    null
                }
                val started = runCatching { record.startRecording() }.isSuccess &&
                    record.recordingState == AudioRecord.RECORDSTATE_RECORDING
                if (!started) {
                    ns?.release()
                    record.release()
                    continue
                }
                return RecorderSession(record, rate, source, ns, preferredMissing)
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun buildRecord(source: Int, rate: Int): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return null
        // 100 ms de margen: si el hilo se retrasa, el audio espera en el búfer en vez de perderse.
        val bufferBytes = maxOf(minBuffer, rate / 1000 * 2 * BUFFER_MS)
        val record = try {
            AudioRecord.Builder()
                .setAudioSource(source)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(bufferBytes)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "AudioRecord(source=$source, rate=$rate) failed: ${e.javaClass.simpleName}")
            return null
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        return record
    }

    /** Junta los niveles de varios bloques y publica uno cada [AudioConstants.LEVEL_UPDATE_MS]. */
    private class LevelAccumulator {
        private var lastPublish = 0L
        private var rms = AudioLevel.FLOOR_DB
        private var peak = AudioLevel.FLOOR_DB
        private var clipping = false

        fun add(level: AudioLevel, now: Long): AudioLevel? {
            if (level.rmsDb > rms) rms = level.rmsDb
            if (level.peakDb > peak) peak = level.peakDb
            clipping = clipping || level.inputClipping
            if (now - lastPublish < AudioConstants.LEVEL_UPDATE_MS * 1_000_000L) return null
            val out = level.copy(rmsDb = rms, peakDb = peak, inputClipping = clipping)
            lastPublish = now
            rms = AudioLevel.FLOOR_DB
            peak = AudioLevel.FLOOR_DB
            clipping = false
            return out
        }
    }

    private companion object {
        const val TAG = "AudioCaptureEngine"
        const val EVENT_BUFFER = 512
        const val BUFFER_MS = 100
        const val MAX_OPEN_FAILURES = 20
        const val RETRY_DELAY_MS = 500L
        const val STOP_JOIN_MS = 500L
    }
}
