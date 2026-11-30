package com.faithbridge.v2.audio.dsp

/**
 * RNNoise (Xiph/Mozilla, BSD) compilado con el NDK como libfbrnnoise.so.
 * Una instancia por hilo: no es seguro compartirla entre hilos.
 */
class RnNoise private constructor(private var handle: Long) : AiNoiseSuppressor {

    override val sampleRate: Int = 48_000
    override val frameSize: Int = FRAME_SIZE
    private val scaled = FloatArray(FRAME_SIZE)

    override fun process(frame: FloatArray): Float {
        check(handle != 0L) { "RnNoise closed" }
        require(frame.size >= FRAME_SIZE) { "frame must have $FRAME_SIZE samples" }
        // RNNoise espera la escala de un short (±32768).
        for (i in 0 until FRAME_SIZE) scaled[i] = frame[i] * SCALE
        val vad = nativeProcess(handle, scaled)
        for (i in 0 until FRAME_SIZE) frame[i] = scaled[i] / SCALE
        return vad
    }

    override fun close() {
        if (handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    companion object : AiNoiseSuppressorFactory {
        const val FRAME_SIZE = 480
        private const val SCALE = 32768f

        /** true si libfbrnnoise.so se cargó (no existe en ABIs sin compilar). */
        val isAvailable: Boolean by lazy {
            try {
                System.loadLibrary("fbrnnoise")
                nativeFrameSize() == FRAME_SIZE
            } catch (_: UnsatisfiedLinkError) {
                false
            }
        }

        override fun create(): AiNoiseSuppressor? {
            if (!isAvailable) return null
            val handle = nativeCreate()
            return if (handle == 0L) null else RnNoise(handle)
        }

        @JvmStatic private external fun nativeFrameSize(): Int
        @JvmStatic private external fun nativeCreate(): Long
        @JvmStatic private external fun nativeDestroy(handle: Long)
        @JvmStatic private external fun nativeProcess(handle: Long, inOut: FloatArray): Float
    }
}
