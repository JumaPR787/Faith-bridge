package com.faithbridge.v2.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.core.locale.UiLanguage
import com.faithbridge.v2.domain.model.AppSettings
import com.faithbridge.v2.domain.model.ConnectionMode
import com.faithbridge.v2.domain.model.CustomLanguageResult
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.domain.model.SettingsLimits
import com.faithbridge.v2.domain.model.SttProviderId
import com.faithbridge.v2.domain.model.ThemeMode
import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.ui.components.DropdownRow
import com.faithbridge.v2.ui.components.SectionHeader
import com.faithbridge.v2.ui.components.SliderRow
import com.faithbridge.v2.ui.components.SwitchRow
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: (() -> Unit)?,
    onOpenGlossary: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uiLanguage by viewModel.uiLanguage.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val current = state
        if (current == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator() }
        } else {
            SettingsContent(
                state = current,
                uiLanguage = uiLanguage,
                viewModel = viewModel,
                contentPadding = padding,
                onOpenGlossary = onOpenGlossary,
            )
        }
    }
}

@Composable
private fun SettingsContent(
    state: SettingsUiState,
    uiLanguage: UiLanguage,
    viewModel: SettingsViewModel,
    contentPadding: PaddingValues,
    onOpenGlossary: () -> Unit,
) {
    val s = state.settings
    val available = s.languages.available
    var showAddLanguage by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        // ── Idiomas ───────────────────────────────────────────────
        item { SectionHeader(stringResource(R.string.section_languages)) }
        item {
            DropdownRow(
                label = stringResource(R.string.source_language),
                options = listOf(Languages.AUTO) + available.map { it.code },
                selected = s.languages.source,
                optionLabel = { languageLabel(it, available) },
                onSelect = viewModel::setSource,
            )
        }
        item {
            DropdownRow(
                label = stringResource(R.string.target_language),
                options = available.map { it.code } + Languages.NONE,
                selected = s.languages.target,
                optionLabel = { languageLabel(it, available) },
                onSelect = viewModel::setTarget,
            )
        }
        val custom = s.languages.custom
        if (custom.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.custom_languages),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            items(custom, key = { it.code }) { language ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                ) {
                    Text(
                        text = "${language.nativeName} (${language.code})",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.removeCustomLanguage(language.code) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.remove_language, language.nativeName),
                        )
                    }
                }
            }
        }
        item {
            TextButton(
                onClick = { showAddLanguage = true },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(stringResource(R.string.add_language), modifier = Modifier.padding(start = 8.dp))
            }
        }

        // ── Servicios ─────────────────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.section_engines)) }
        item {
            DropdownRow(
                label = stringResource(R.string.connection_mode),
                options = ConnectionMode.entries,
                selected = s.engines.connectionMode,
                optionLabel = { connectionModeLabel(it) },
                onSelect = { mode -> viewModel.update { it.copy(engines = it.engines.copy(connectionMode = mode)) } },
            )
        }
        if (s.engines.connectionMode == ConnectionMode.PROXY) {
            item { BackendUrlField(initial = s.engines.backendUrl, valid = state.backendUrlValid, viewModel = viewModel) }
        }
        item {
            DropdownRow(
                label = stringResource(R.string.stt_provider),
                options = SttProviderId.entries,
                selected = s.engines.sttProvider,
                optionLabel = { sttProviderLabel(it) },
                onSelect = { id -> viewModel.update { it.copy(engines = it.engines.copy(sttProvider = id)) } },
            )
        }
        if (state.missingSttKey) {
            item {
                WarningText(
                    if (s.engines.sttProvider == SttProviderId.GOOGLE_V2) stringResource(R.string.google_proxy_only)
                    else stringResource(R.string.missing_key_warning, sttProviderLabel(s.engines.sttProvider)),
                )
            }
        }
        item {
            DropdownRow(
                label = stringResource(R.string.translation_provider),
                options = TranslationProviderId.entries,
                selected = s.engines.translationProvider,
                optionLabel = { translationProviderLabel(it) },
                onSelect = { id -> viewModel.update { it.copy(engines = it.engines.copy(translationProvider = id)) } },
            )
        }
        if (state.missingTranslationKey) {
            item {
                WarningText(
                    stringResource(R.string.missing_key_warning, translationProviderLabel(s.engines.translationProvider)),
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.offline_fallback),
                checked = s.engines.offlineFallback,
                onCheckedChange = { v -> viewModel.update { it.copy(engines = it.engines.copy(offlineFallback = v)) } },
            )
        }
        item {
            Text(
                text = stringResource(R.string.offline_models_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }
        item { OfflineModelsSection() }
        item {
            Text(
                text = stringResource(R.string.stt_test_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }
        item { TranscriptionTestSection() }

        // ── Traducción ────────────────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.section_translation)) }
        item {
            SwitchRow(
                title = stringResource(R.string.translate_interim),
                checked = s.translation.translateInterim,
                onCheckedChange = { v -> viewModel.update { it.copy(translation = it.translation.copy(translateInterim = v)) } },
            )
        }
        item {
            IntSlider(
                label = { stringResource(R.string.context_sentences, it) },
                value = s.translation.contextSentences,
                range = SettingsLimits.CONTEXT_SENTENCES,
                onCommit = { v -> viewModel.update { it.copy(translation = it.translation.copy(contextSentences = v)) } },
            )
        }

        item {
            SwitchRow(
                title = stringResource(R.string.glossary_enabled),
                checked = s.translation.glossaryEnabled,
                onCheckedChange = { v -> viewModel.update { it.copy(translation = it.translation.copy(glossaryEnabled = v)) } },
            )
        }
        item {
            TranslationResourcesSection(
                target = s.languages.target,
                available = available,
                bibleVersions = s.translation.bibleVersions,
                onOpenGlossary = onOpenGlossary,
            )
        }

        // ── Micrófono ─────────────────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.section_audio)) }
        item { AudioSection(s, viewModel) }

        // ── Pantalla ──────────────────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.section_display)) }
        item { DisplaySection(s, viewModel) }

        // ── Lectura en voz alta ───────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.section_speech_output)) }
        item { SpeechSection(s, viewModel) }

        // ── Historial ─────────────────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.history_title)) }
        item {
            SwitchRow(
                title = stringResource(R.string.history_save),
                subtitle = stringResource(R.string.history_save_desc),
                checked = s.history.saveSessions,
                onCheckedChange = { v -> viewModel.update { it.copy(history = it.history.copy(saveSessions = v)) } },
            )
        }

        // ── Idioma de la interfaz ─────────────────────────────────
        item { HorizontalDivider(modifier = Modifier.padding(top = 8.dp)) }
        item { SectionHeader(stringResource(R.string.section_interface)) }
        item {
            DropdownRow(
                label = stringResource(R.string.ui_language),
                options = UiLanguage.entries,
                selected = uiLanguage,
                optionLabel = { uiLanguageLabel(it) },
                onSelect = viewModel::setUiLanguage,
            )
        }
    }

    if (showAddLanguage) {
        AddLanguageDialog(
            onDismiss = { showAddLanguage = false },
            onAdd = { code, name ->
                val result = viewModel.addCustomLanguage(code, name)
                if (result is CustomLanguageResult.Valid) showAddLanguage = false
                result
            },
        )
    }
}

@Composable
private fun AudioSection(s: AppSettings, viewModel: SettingsViewModel) {
    val a = s.audio
    fun set(transform: (com.faithbridge.v2.domain.model.AudioSettings) -> com.faithbridge.v2.domain.model.AudioSettings) =
        viewModel.update { it.copy(audio = transform(it.audio)) }

    Column {
        MicrophoneSection()
        SwitchRow(
            title = stringResource(R.string.distance_mode),
            subtitle = stringResource(R.string.distance_mode_desc),
            checked = a.distanceMode,
            onCheckedChange = { v -> set { it.copy(distanceMode = v) } },
        )
        IntSlider(
            label = { stringResource(R.string.gain, it) },
            value = a.gainDb,
            range = SettingsLimits.GAIN_DB,
            enabled = a.distanceMode,
            onCommit = { v -> set { it.copy(gainDb = v) } },
        )
        SwitchRow(
            title = stringResource(R.string.agc),
            checked = a.agcEnabled,
            enabled = a.distanceMode,
            onCheckedChange = { v -> set { it.copy(agcEnabled = v) } },
        )
        SwitchRow(
            title = stringResource(R.string.ai_noise_suppression),
            checked = a.aiNoiseSuppression,
            enabled = a.distanceMode,
            onCheckedChange = { v -> set { it.copy(aiNoiseSuppression = v) } },
        )
        SwitchRow(
            title = stringResource(R.string.system_noise_suppression),
            checked = a.systemNoiseSuppression,
            onCheckedChange = { v -> set { it.copy(systemNoiseSuppression = v) } },
        )
        SwitchRow(
            title = stringResource(R.string.vad),
            checked = a.vadEnabled,
            onCheckedChange = { v -> set { it.copy(vadEnabled = v) } },
        )
        // La sensibilidad es lo inverso del umbral: más sensible = umbral más bajo.
        IntSlider(
            label = { stringResource(R.string.vad_sensitivity, it) },
            value = ((1f - a.vadThreshold) * 100).roundToInt(),
            range = ((1f - SettingsLimits.VAD_THRESHOLD.endInclusive) * 100).roundToInt()..
                ((1f - SettingsLimits.VAD_THRESHOLD.start) * 100).roundToInt(),
            enabled = a.vadEnabled,
            stepSize = 5,
            onCommit = { v -> set { it.copy(vadThreshold = 1f - v / 100f) } },
        )
        SwitchRow(
            title = stringResource(R.string.unprocessed_source),
            checked = a.preferUnprocessed,
            onCheckedChange = { v -> set { it.copy(preferUnprocessed = v) } },
        )
    }
}

@Composable
private fun DisplaySection(s: AppSettings, viewModel: SettingsViewModel) {
    val d = s.display
    fun set(transform: (com.faithbridge.v2.domain.model.DisplaySettings) -> com.faithbridge.v2.domain.model.DisplaySettings) =
        viewModel.update { it.copy(display = transform(it.display)) }

    Column {
        DropdownRow(
            label = stringResource(R.string.theme),
            options = ThemeMode.entries,
            selected = d.themeMode,
            optionLabel = { themeModeLabel(it) },
            onSelect = { mode -> set { it.copy(themeMode = mode) } },
        )
        IntSlider(
            label = { stringResource(R.string.transcript_font_size, it) },
            value = d.transcriptFontSp,
            range = SettingsLimits.FONT_SP,
            stepSize = 2,
            onCommit = { v -> set { it.copy(transcriptFontSp = v) } },
        )
        IntSlider(
            label = { stringResource(R.string.translation_font_size, it) },
            value = d.translationFontSp,
            range = SettingsLimits.FONT_SP,
            stepSize = 2,
            onCommit = { v -> set { it.copy(translationFontSp = v) } },
        )
        Text(
            text = stringResource(R.string.text_preview),
            fontSize = d.translationFontSp.sp,
            lineHeight = (d.translationFontSp * 1.3f).sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        SwitchRow(
            title = stringResource(R.string.keep_screen_on),
            checked = d.keepScreenOn,
            onCheckedChange = { v -> set { it.copy(keepScreenOn = v) } },
        )
        SwitchRow(
            title = stringResource(R.string.show_latency),
            checked = d.showLatency,
            onCheckedChange = { v -> set { it.copy(showLatency = v) } },
        )
    }
}

@Composable
private fun SpeechSection(s: AppSettings, viewModel: SettingsViewModel) {
    val sp = s.speech
    fun set(transform: (com.faithbridge.v2.domain.model.SpeechOutputSettings) -> com.faithbridge.v2.domain.model.SpeechOutputSettings) =
        viewModel.update { it.copy(speech = transform(it.speech)) }

    Column {
        SwitchRow(
            title = stringResource(R.string.tts_enabled),
            checked = sp.ttsEnabled,
            onCheckedChange = { v -> set { it.copy(ttsEnabled = v) } },
        )
        SwitchRow(
            title = stringResource(R.string.tts_headphones_only),
            checked = sp.headphonesOnly,
            enabled = sp.ttsEnabled,
            onCheckedChange = { v -> set { it.copy(headphonesOnly = v) } },
        )
        // Velocidad en décimas: 5..20 = 0.5×..2.0×
        IntSlider(
            label = { stringResource(R.string.tts_rate, String.format(Locale.getDefault(), "%.1f", it / 10f)) },
            value = (sp.rate * 10).roundToInt(),
            range = (SettingsLimits.TTS_RATE.start * 10).roundToInt()..(SettingsLimits.TTS_RATE.endInclusive * 10).roundToInt(),
            enabled = sp.ttsEnabled,
            onCommit = { v -> set { it.copy(rate = v / 10f) } },
        )
    }
}

/**
 * Deslizador de enteros con estado local: se mueve con fluidez y solo guarda al soltar,
 * para no escribir en DataStore en cada pixel.
 */
@Composable
private fun IntSlider(
    label: @Composable (Int) -> String,
    value: Int,
    range: IntRange,
    onCommit: (Int) -> Unit,
    enabled: Boolean = true,
    stepSize: Int = 1,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(value.toFloat()) }
    val shown = if (dragging) local else value.toFloat()
    val intervals = (range.last - range.first) / stepSize
    SliderRow(
        label = label(snap(shown, range, stepSize)),
        value = shown,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (intervals - 1).coerceAtLeast(0),
        enabled = enabled,
        onValueChange = {
            dragging = true
            local = it
        },
        onValueChangeFinished = {
            dragging = false
            onCommit(snap(local, range, stepSize))
        },
    )
}

private fun snap(value: Float, range: IntRange, stepSize: Int): Int {
    val steps = ((value - range.first) / stepSize).roundToInt()
    return (range.first + steps * stepSize).coerceIn(range)
}

@Composable
private fun BackendUrlField(initial: String, valid: Boolean, viewModel: SettingsViewModel) {
    var text by rememberSaveable { mutableStateOf(initial) }
    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            text = value
            viewModel.update { it.copy(engines = it.engines.copy(backendUrl = value)) }
        },
        label = { Text(stringResource(R.string.backend_url)) },
        singleLine = true,
        isError = !valid,
        supportingText = if (!valid) {
            { Text(stringResource(R.string.error_backend_url)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun WarningText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun AddLanguageDialog(
    onDismiss: () -> Unit,
    onAdd: (code: String, name: String) -> CustomLanguageResult,
) {
    var code by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<CustomLanguageResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_language)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.add_language_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; error = null },
                    label = { Text(stringResource(R.string.language_code)) },
                    singleLine = true,
                    isError = error == CustomLanguageResult.InvalidCode || error == CustomLanguageResult.AlreadyExists,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text(stringResource(R.string.language_name)) },
                    singleLine = true,
                    isError = error == CustomLanguageResult.EmptyName,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                val message = when (error) {
                    CustomLanguageResult.InvalidCode -> stringResource(R.string.error_language_code)
                    CustomLanguageResult.AlreadyExists -> stringResource(R.string.error_language_exists)
                    CustomLanguageResult.EmptyName -> stringResource(R.string.error_language_name)
                    else -> null
                }
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val result = onAdd(code, name)
                if (result !is CustomLanguageResult.Valid) error = result
            }) { Text(stringResource(R.string.add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
