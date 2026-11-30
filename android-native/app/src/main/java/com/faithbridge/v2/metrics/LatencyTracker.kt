package com.faithbridge.v2.metrics

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Etapas medidas, todas desde el momento en que se captó el audio:
 * - CAPTURE: proceso de un bloque de 10 ms en el hilo de audio.
 * - STT: voz → primer texto de esa voz recibido del motor.
 * - TRANSLATION: texto original → traducción recibida (módulo 4).
 * - UI: voz → texto traducido dibujado en pantalla (módulo 5). Es la latencia total.
 */
enum class LatencyStage { CAPTURE, STT, TRANSLATION, UI }

data class StageStats(val lastMs: Long, val p50Ms: Long, val p95Ms: Long, val count: Int)

data class LatencySnapshot(val stages: Map<LatencyStage, StageStats> = emptyMap()) {
    operator fun get(stage: LatencyStage): StageStats? = stages[stage]
}

/** Estadística móvil de las últimas [window] mediciones de cada etapa; se registra también en Logcat. */
class LatencyStats(private val window: Int = 100) {
    private val values = ArrayDeque<Long>(window)

    fun add(ms: Long) {
        if (values.size == window) values.removeFirst()
        values.addLast(ms)
    }

    fun snapshot(): StageStats? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        fun pct(p: Double) = sorted[((sorted.size - 1) * p).toInt()]
        return StageStats(values.last(), pct(0.5), pct(0.95), values.size)
    }

    fun clear() = values.clear()
}

@Singleton
class LatencyTracker @Inject constructor() {
    private val stats = LatencyStage.entries.associateWith { LatencyStats() }
    private val _snapshot = MutableStateFlow(LatencySnapshot())
    val snapshot: StateFlow<LatencySnapshot> = _snapshot.asStateFlow()
    private var recorded = 0

    @Synchronized
    fun record(stage: LatencyStage, ms: Long) {
        if (ms < 0 || ms > MAX_PLAUSIBLE_MS) return
        stats.getValue(stage).add(ms)
        _snapshot.value = LatencySnapshot(stats.mapNotNull { (k, v) -> v.snapshot()?.let { k to it } }.toMap())
        if (++recorded % LOG_EVERY == 0) {
            Log.i(TAG, _snapshot.value.stages.entries.joinToString(" ") { (k, v) -> "$k p50=${v.p50Ms} p95=${v.p95Ms}" })
        }
    }

    @Synchronized
    fun reset() {
        stats.values.forEach { it.clear() }
        _snapshot.value = LatencySnapshot()
    }

    private companion object {
        const val TAG = "FB-Latency"
        const val LOG_EVERY = 25
        const val MAX_PLAUSIBLE_MS = 60_000L
    }
}
