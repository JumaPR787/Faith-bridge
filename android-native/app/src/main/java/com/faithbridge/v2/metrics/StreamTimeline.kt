package com.faithbridge.v2.metrics

/**
 * Relaciona el tiempo del stream de un proveedor (ms de audio enviados desde que se abrió
 * la conexión) con el momento real en que se captó ese audio. Como la detección de voz no
 * envía los silencios, el tiempo del stream no coincide con el reloj.
 */
class StreamTimeline(private val capacity: Int = 4096) {
    private val endMs = LongArray(capacity)
    private val captureNanos = LongArray(capacity)
    private var size = 0
    private var head = 0

    /** Fin del bloque más viejo que ya salió de la ventana: antes de esto no se sabe nada. */
    private var evictedUntilMs = 0L

    var totalMs: Long = 0
        private set

    var lastCaptureNanos: Long = 0
        private set

    fun record(durationMs: Int, captureTimeNanos: Long) {
        totalMs += durationMs
        lastCaptureNanos = captureTimeNanos
        val index = (head + size) % capacity
        endMs[index] = totalMs
        captureNanos[index] = captureTimeNanos
        if (size < capacity) {
            size++
        } else {
            evictedUntilMs = endMs[head]
            head = (head + 1) % capacity
        }
    }

    /** Momento de captura del bloque que contiene [streamMs], o null si es más viejo que la ventana. */
    fun captureTimeAt(streamMs: Long): Long? {
        if (size == 0 || streamMs < evictedUntilMs) return null
        if (streamMs >= totalMs) return lastCaptureNanos
        var lo = 0
        var hi = size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (endMs[(head + mid) % capacity] < streamMs) lo = mid + 1 else hi = mid
        }
        val i = (head + lo) % capacity
        return if (endMs[i] >= streamMs) captureNanos[i] else null
    }

    fun reset() {
        size = 0
        head = 0
        totalMs = 0
        lastCaptureNanos = 0
        evictedUntilMs = 0
    }
}
