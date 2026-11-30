package com.faithbridge.v2.audio

import com.faithbridge.v2.audio.dsp.AiNoiseSuppressor
import com.faithbridge.v2.audio.dsp.AiNoiseSuppressorFactory
import com.faithbridge.v2.audio.dsp.AutomaticGainControl
import com.faithbridge.v2.audio.dsp.Decimator
import com.faithbridge.v2.audio.dsp.SignalOps
import com.faithbridge.v2.audio.vad.VadWindower
import com.faithbridge.v2.audio.vad.VoiceActivityDetector
import com.faithbridge.v2.audio.vad.VoiceGate
import com.faithbridge.v2.domain.model.AudioSettings

/** Parámetros que pueden cambiar en vivo (el deslizador de ganancia, por ejemplo). */
data class ProcessingParams(
    val distanceMode: Boolean,
    val gainDb: Int,
    val agcEnabled: Boolean,
    val aiNoiseSuppression: Boolean,
    val vadEnabled: Boolean,
    val vadThreshold: Float,
) {
    companion object {
        fun from(audio: AudioSettings) = ProcessingParams(
            distanceMode = audio.distanceMode,
            gainDb = audio.gainDb,
            agcEnabled = audio.agcEnabled,
            aiNoiseSuppression = audio.aiNoiseSuppression,
            vadEnabled = audio.vadEnabled,
            vadThreshold = audio.vadThreshold,
        )
    }
}

/**
 * Cadena de procesamiento, en el hilo de audio, por cuadros de 10 ms:
 *
 * captura (48 o 16 kHz) → RNNoise (48 kHz, Modo Distancia) → filtro y reducción a 16 kHz
 * → ganancia manual → AGC (Modo Distancia) → limitador suave → medidor → VAD
 * → bloques de [frameMs] → compuerta de voz → eventos.
 *
 * No reserva memoria por bloque salvo el PCM de cada AudioFrame emitido.
 */
class AudioProcessingChain(
    val captureRate: Int,
    private val noiseSuppressorFactory: AiNoiseSuppressorFactory,
    vad: VoiceActivityDetector?,
    private val frameMs: Int = AudioConstants.FRAME_MS,
) : AutoCloseable {

    init {
        require(captureRate == AudioConstants.CAPTURE_RATE_HIGH || captureRate == AudioConstants.OUTPUT_SAMPLE_RATE) {
            "unsupported capture rate $captureRate"
        }
        require(frameMs in AudioConstants.FRAME_MS_RANGE) { "frameMs out of range" }
    }

    private val outRate = AudioConstants.OUTPUT_SAMPLE_RATE
    private val captureChunk = AudioConstants.samplesFor(AudioConstants.READ_BLOCK_MS, captureRate)
    private val outChunk = AudioConstants.samplesFor(AudioConstants.READ_BLOCK_MS, outRate)

    private val decimator = if (captureRate == outRate) null else Decimator(factor = captureRate / outRate, inputRate = captureRate)
    private val agc = AutomaticGainControl(outRate)
    private val vadDetector = vad
    private val windower = vad?.let { VadWindower(it) }
    private val gate = VoiceGate(frameMs, AudioConstants.PRE_ROLL_MS, AudioConstants.HANGOVER_MS)

    private var denoiser: AiNoiseSuppressor? = null
    private var denoiserUnavailable = false

    private val chunk = FloatArray(captureChunk)
    private var chunkFill = 0
    private val chunk16 = FloatArray(outChunk + 1)

    private val frameSamples = AudioConstants.samplesFor(frameMs, outRate)
    private val frameBuffer = FloatArray(frameSamples)
    private var frameFill = 0
    private var sequence = 0L

    // Acumuladores del medidor para el bloque actual.
    private var levelSumSquares = 0.0
    private var levelCount = 0
    private var levelPeak = 0f

    /** true si RNNoise está limpiando el audio en este momento. */
    var aiNoiseSuppressionActive: Boolean = false
        private set

    /** false si se pidió RNNoise pero no se pudo usar (librería ausente o captura a 16 kHz). */
    val aiNoiseSuppressionSupported: Boolean
        get() = captureRate == AudioConstants.CAPTURE_RATE_HIGH && !denoiserUnavailable

    val vadName: String? get() = vadDetector?.name

    /**
     * Procesa [length] muestras recién capturadas. [captureTimeNanos] = momento de la última.
     * Devuelve el nivel del bloque para el medidor.
     */
    fun process(
        input: ShortArray,
        length: Int,
        captureTimeNanos: Long,
        params: ProcessingParams,
        emit: (AudioEvent) -> Unit,
    ): AudioLevel {
        levelSumSquares = 0.0
        levelCount = 0
        levelPeak = 0f
        var rawPeak = 0f

        val useAi = params.distanceMode && params.aiNoiseSuppression && ensureDenoiser()
        aiNoiseSuppressionActive = useAi
        val nanosPerSample = 1_000_000_000.0 / captureRate

        for (i in 0 until length) {
            val sample = input[i] / 32768f
            val a = if (sample < 0) -sample else sample
            if (a > rawPeak) rawPeak = a
            chunk[chunkFill++] = sample
            if (chunkFill == captureChunk) {
                val remaining = length - 1 - i
                val chunkTime = captureTimeNanos - (remaining * nanosPerSample).toLong()
                processChunk(useAi, chunkTime, params, emit)
                chunkFill = 0
            }
        }

        val rms = if (levelCount == 0) 0f else kotlin.math.sqrt(levelSumSquares / levelCount).toFloat()
        return AudioLevel(
            rmsDb = SignalOps.toDb(rms, AudioLevel.FLOOR_DB),
            peakDb = SignalOps.toDb(levelPeak, AudioLevel.FLOOR_DB),
            inputClipping = rawPeak >= CLIP_LEVEL,
            speech = gate.speaking,
            appliedGainDb = if (params.distanceMode) params.gainDb + (if (params.agcEnabled) agc.currentGainDb else 0f) else 0f,
        )
    }

    private fun processChunk(useAi: Boolean, timeNanos: Long, params: ProcessingParams, emit: (AudioEvent) -> Unit) {
        val count: Int
        if (decimator != null) {
            if (useAi) denoiser?.process(chunk)
            count = decimator.process(chunk, captureChunk, chunk16)
        } else {
            System.arraycopy(chunk, 0, chunk16, 0, captureChunk)
            count = captureChunk
        }

        if (params.distanceMode) {
            SignalOps.applyGain(chunk16, count, AutomaticGainControl.dbToLinear(params.gainDb.toFloat()))
            if (params.agcEnabled) {
                val speechHint = !params.vadEnabled || windower == null ||
                    gate.speaking || windower.lastProbability >= params.vadThreshold
                agc.process(chunk16, count, speechHint)
            }
        }
        SignalOps.softLimit(chunk16, count)

        for (i in 0 until count) {
            val s = chunk16[i]
            levelSumSquares += s * s
            val a = if (s < 0) -s else s
            if (a > levelPeak) levelPeak = a
        }
        levelCount += count

        val vadActive = params.vadEnabled && windower != null
        if (vadActive) windower!!.feed(chunk16, count)

        var offset = 0
        while (offset < count) {
            val n = minOf(frameSamples - frameFill, count - offset)
            System.arraycopy(chunk16, offset, frameBuffer, frameFill, n)
            frameFill += n
            offset += n
            if (frameFill == frameSamples) {
                val pcm = ShortArray(frameSamples)
                SignalOps.floatsToShorts(frameBuffer, 0, frameSamples, pcm, 0)
                val probability = if (vadActive) windower!!.takeMax() else 1f
                val frame = AudioFrame(
                    pcm = pcm,
                    sampleRate = outRate,
                    sequence = sequence++,
                    captureTimeNanos = timeNanos,
                    speechProbability = probability,
                )
                gate.process(frame, probability, vadActive, params.vadThreshold, emit)
                frameFill = 0
            }
        }
    }

    private fun ensureDenoiser(): Boolean {
        if (captureRate != AudioConstants.CAPTURE_RATE_HIGH || denoiserUnavailable) return false
        if (denoiser == null) {
            val created = noiseSuppressorFactory.create()
            if (created == null || created.frameSize != captureChunk || created.sampleRate != captureRate) {
                created?.close()
                denoiserUnavailable = true
                return false
            }
            denoiser = created
        }
        return true
    }

    /** Cierra la frase abierta y descarta el audio parcial (al detener o cambiar de micrófono). */
    fun flush(timeNanos: Long, emit: (AudioEvent) -> Unit) {
        gate.flush(timeNanos, emit)
        chunkFill = 0
        frameFill = 0
        decimator?.reset()
        windower?.reset()
    }

    override fun close() {
        denoiser?.close()
        denoiser = null
        vadDetector?.close()
    }

    private companion object {
        const val CLIP_LEVEL = 0.99f
    }
}
