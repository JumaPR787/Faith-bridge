package com.faithbridge.v2.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.faithbridge.v2.R
import com.faithbridge.v2.audio.AudioLevel
import kotlin.math.roundToInt

private const val METER_MIN_DB = -60f
private val Green = Color(0xFF2E9E5B)
private val Amber = Color(0xFFE0A100)
private val Red = Color(0xFFD93025)

private fun fraction(db: Float) = ((db - METER_MIN_DB) / -METER_MIN_DB).coerceIn(0f, 1f)

/**
 * Medidor de nivel en tiempo real: barra RMS (verde → ámbar → rojo), marca de pico que cae
 * despacio, punto de voz detectada y aviso de saturación.
 */
@Composable
fun LevelMeter(level: AudioLevel, modifier: Modifier = Modifier, showDetails: Boolean = true) {
    val rms by animateFloatAsState(fraction(level.rmsDb), animationSpec = tween(60), label = "rms")
    // Retención de pico sin estado observable: se recalcula con cada nivel nuevo (20 por segundo).
    val peakMemory = remember { FloatArray(1) }
    val peakNow = fraction(level.peakDb)
    val peakHeld = if (peakNow >= peakMemory[0]) peakNow else (peakMemory[0] - 0.02f).coerceAtLeast(peakNow)
    peakMemory[0] = peakHeld
    val track = MaterialTheme.colorScheme.surfaceVariant
    val marker = MaterialTheme.colorScheme.onSurface
    val description = stringResource(R.string.level_description, level.rmsDb.roundToInt())

    Column(modifier = modifier.semantics { contentDescription = description }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(modifier = Modifier.weight(1f).height(14.dp)) {
                val radius = CornerRadius(size.height / 2, size.height / 2)
                drawRoundRect(color = track, cornerRadius = radius)
                val width = size.width * rms
                val color = when {
                    level.rmsDb > -6f || level.inputClipping -> Red
                    level.rmsDb > -18f -> Amber
                    else -> Green
                }
                if (width > 0f) drawRoundRect(color = color, size = Size(width, size.height), cornerRadius = radius)
                val x = size.width * peakHeld
                drawLine(marker, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                // Zona ideal para el reconocimiento de voz: −30 a −12 dBFS.
                listOf(-30f, -12f).forEach { db ->
                    val gx = size.width * fraction(db)
                    drawLine(marker.copy(alpha = 0.35f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1.dp.toPx())
                }
            }
            Spacer(Modifier.width(10.dp))
            Canvas(Modifier.size(12.dp)) {
                drawCircle(if (level.speech) Green else track)
            }
        }
        if (showDetails) {
            val text = buildString {
                append(stringResource(R.string.level_db, level.rmsDb.coerceAtLeast(METER_MIN_DB).roundToInt()))
                if (level.appliedGainDb != 0f) {
                    append(" · ")
                    append(stringResource(R.string.level_gain, level.appliedGainDb.roundToInt()))
                }
                if (level.speech) {
                    append(" · ")
                    append(stringResource(R.string.level_speech))
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (level.inputClipping) {
                Text(
                    text = stringResource(R.string.level_clipping),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun LevelMeterRow(level: AudioLevel, modifier: Modifier = Modifier) {
    LevelMeter(level = level, modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
}
