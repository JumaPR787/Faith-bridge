package com.faithbridge.v2.audio.vad

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Silero VAD v5 (MIT) con ONNX Runtime. Ventanas de 512 muestras a 16 kHz (32 ms) más
 * 64 muestras de contexto de la ventana anterior, como hace la implementación oficial.
 * Tarda menos de 1 ms por ventana en un teléfono reciente, así que corre en el hilo de audio.
 */
class SileroVad(modelBytes: ByteArray) : VoiceActivityDetector {

    override val name: String = "silero"
    override val windowSamples: Int = WINDOW

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(1)
        options.setInterOpNumThreads(1)
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        env.createSession(modelBytes, options)
    }

    private val input = FloatArray(CONTEXT + WINDOW)
    private val state = FloatArray(STATE_SIZE)
    private val inputShape = longArrayOf(1, (CONTEXT + WINDOW).toLong())
    private val stateShape = longArrayOf(2, 1, 128)
    private val sampleRateTensor: OnnxTensor =
        OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(SAMPLE_RATE)), longArrayOf())

    override fun speechProbability(window: FloatArray): Float {
        require(window.size >= WINDOW) { "window must have $WINDOW samples" }
        System.arraycopy(window, 0, input, CONTEXT, WINDOW)

        val probability: Float
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), inputShape).use { inputTensor ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(state), stateShape).use { stateTensor ->
                val feeds = mapOf(
                    "input" to inputTensor,
                    "state" to stateTensor,
                    "sr" to sampleRateTensor,
                )
                session.run(feeds).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    val out = result.get(0).value as Array<FloatArray>
                    probability = out[0][0]
                    val newState = (result.get(1) as OnnxTensor).floatBuffer
                    newState.get(state, 0, STATE_SIZE)
                }
            }
        }
        // El contexto de la próxima ventana son las últimas 64 muestras de esta.
        System.arraycopy(window, WINDOW - CONTEXT, input, 0, CONTEXT)
        return probability.coerceIn(0f, 1f)
    }

    override fun reset() {
        state.fill(0f)
        input.fill(0f)
    }

    override fun close() {
        sampleRateTensor.close()
        session.close()
    }

    companion object {
        const val WINDOW = 512
        const val CONTEXT = 64
        private const val STATE_SIZE = 2 * 1 * 128
        private const val SAMPLE_RATE = 16_000L
        const val ASSET_PATH = "vad/silero_vad.onnx"
    }
}
