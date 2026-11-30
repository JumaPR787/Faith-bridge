package com.faithbridge.v2.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faithbridge.v2.R
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.metrics.LatencySnapshot
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.stt.SttPhase
import com.faithbridge.v2.stt.TranscriptState
import com.faithbridge.v2.translate.TranslatedUtterance
import com.faithbridge.v2.ui.components.DropdownRow
import com.faithbridge.v2.ui.settings.languageLabel
import com.faithbridge.v2.ui.settings.sttProviderLabel
import com.faithbridge.v2.ui.settings.translationProviderLabel
import com.faithbridge.v2.ui.theme.LIVE_TEXT_LINE_HEIGHT
import com.faithbridge.v2.ui.theme.LocalLiveColors

private val Green = Color(0xFF2E9E5B)
private val Amber = Color(0xFFE0A100)
private val Red = Color(0xFFD93025)

/** Idioma que se habla ⇄ idioma de traducción. */
@Composable
fun LanguageBar(
    source: String,
    target: String,
    available: List<Language>,
    enabledSwap: Boolean,
    onSource: (String) -> Unit,
    onTarget: (String) -> Unit,
    onSwap: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        DropdownRow(
            label = stringResource(R.string.source_language),
            options = listOf(Languages.AUTO) + available.map { it.code },
            selected = source,
            optionLabel = { languageLabel(it, available) },
            onSelect = onSource,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSwap, enabled = enabledSwap) {
            Icon(Icons.Filled.SwapHoriz, contentDescription = stringResource(R.string.swap_languages))
        }
        DropdownRow(
            label = stringResource(R.string.target_language),
            options = available.map { it.code } + Languages.NONE,
            selected = target,
            optionLabel = { languageLabel(it, available) },
            onSelect = onTarget,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Estado de la conexión y latencia total (voz → traducción en pantalla). */
@Composable
fun StatusRow(state: LiveUiState, latency: LatencySnapshot, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        val (color, label) = when {
            !state.live -> MaterialTheme.colorScheme.outline to stringResource(R.string.status_stopped)
            state.stt.phase == SttPhase.LIVE -> Green to stringResource(R.string.status_live, state.stt.engine?.let { sttProviderLabel(it) }.orEmpty())
            state.stt.phase == SttPhase.OFFLINE -> Amber to stringResource(R.string.status_offline)
            state.stt.phase == SttPhase.RECONNECTING -> Amber to stringResource(R.string.status_reconnecting)
            state.stt.phase == SttPhase.FAILED -> Red to stringResource(R.string.status_failed)
            else -> Amber to stringResource(R.string.status_connecting)
        }
        Chip(color, label)
        if (state.live && state.translating) {
            state.translation.provider?.let { Chip(if (state.translation.offline) Amber else Green, translationProviderLabel(it)) }
        }
        Spacer(Modifier.weight(1f))
        if (state.settings.display.showLatency) {
            val total = latency[if (state.translating) LatencyStage.UI else LatencyStage.STT]
            if (total != null) {
                val c = when {
                    total.p50Ms < 1000 -> Green
                    total.p50Ms < 1500 -> Amber
                    else -> Red
                }
                Chip(c, stringResource(R.string.latency_chip, total.lastMs, total.p50Ms))
            }
        }
    }
}

@Composable
private fun Chip(color: Color, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Mantiene la lista pegada al final mientras la persona no se desplace hacia arriba. */
@Composable
private fun AutoScroll(state: LazyListState, itemCount: Int, lastText: String) {
    val atBottom by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
            last.index >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(itemCount, lastText) {
        if (itemCount > 0 && atBottom) state.animateScrollToItem(itemCount - 1)
    }
}

/** Panel de la transcripción original: frases finales y la parcial en gris. */
@Composable
fun TranscriptPanel(transcript: TranscriptState, fontSize: TextUnit, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val lines = transcript.finals.takeLast(MAX_LINES)
    val count = lines.size + if (transcript.partial != null) 1 else 0
    AutoScroll(listState, count, transcript.partial?.text ?: lines.lastOrNull()?.text.orEmpty())
    PanelSurface(modifier) {
        if (count == 0) {
            Placeholder(stringResource(R.string.panel_original_empty))
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(12.dp), modifier = Modifier.fillMaxSize()) {
                items(lines, key = { "f${it.id}" }) {
                    Text(it.text, fontSize = fontSize, lineHeight = fontSize * LIVE_TEXT_LINE_HEIGHT, modifier = Modifier.padding(bottom = 6.dp))
                }
                transcript.partial?.let { p ->
                    item(key = "p${p.id}") {
                        Text(
                            p.text,
                            fontSize = fontSize,
                            lineHeight = fontSize * LIVE_TEXT_LINE_HEIGHT,
                            color = LocalLiveColors.current.interimText,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Panel de la traducción: lo estable en color normal, lo que aún puede cambiar atenuado.
 * Avisa cuándo apareció cada traducción para medir la latencia total.
 */
@Composable
fun TranslationPanel(
    items: List<TranslatedUtterance>,
    fontSize: TextUnit,
    onDisplayed: (TranslatedUtterance) -> Unit,
    modifier: Modifier = Modifier,
    background: Color = Color.Unspecified,
    textColor: Color = Color.Unspecified,
    emptyText: String? = null,
) {
    val listState = rememberLazyListState()
    val visible = items.filter { it.text.isNotEmpty() || it.failed }.takeLast(MAX_LINES)
    AutoScroll(listState, visible.size, visible.lastOrNull()?.text.orEmpty())
    PanelSurface(modifier, background) {
        if (visible.isEmpty()) {
            emptyText?.let { Placeholder(it) }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                items(visible, key = { it.id }) { item ->
                    if (item.text.isNotEmpty()) {
                        LaunchedEffect(item.id) {
                            withFrameNanos { }
                            onDisplayed(item)
                        }
                    }
                    val tentativeColor = LocalLiveColors.current.interimText
                    val warning = stringResource(R.string.translation_failed_line)
                    Text(
                        text = buildAnnotatedString {
                            if (item.failed && item.text.isEmpty()) {
                                withStyle(SpanStyle(color = tentativeColor)) { append("${item.sourceText}  ($warning)") }
                            } else {
                                append(item.stable)
                                withStyle(SpanStyle(color = tentativeColor)) { append(item.tentative) }
                            }
                        },
                        fontSize = fontSize,
                        lineHeight = fontSize * LIVE_TEXT_LINE_HEIGHT,
                        color = textColor,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelSurface(modifier: Modifier, background: Color = Color.Unspecified, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (background == Color.Unspecified) MaterialTheme.colorScheme.surface else background,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) { content() }
}

@Composable
private fun Placeholder(text: String) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Botón grande de iniciar / detener. */
@Composable
fun StartStopButton(live: Boolean, starting: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(if (live) R.string.stop_session else R.string.start_session)
    Button(
        onClick = onClick,
        enabled = !starting,
        colors = if (live) ButtonDefaults.buttonColors(containerColor = Red, contentColor = Color.White) else ButtonDefaults.buttonColors(),
        contentPadding = PaddingValues(vertical = 18.dp),
        modifier = modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = label },
    ) {
        Icon(if (live) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 22.sp)
    }
}

private const val MAX_LINES = 200
