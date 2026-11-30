package com.faithbridge.v2.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.translate.offline.MlKitModelState
import com.faithbridge.v2.ui.components.DropdownRow

/** Glosario, versión bíblica del idioma de destino, Biblias instaladas y modelos de ML Kit. */
@Composable
fun TranslationResourcesSection(
    target: String,
    available: List<Language>,
    bibleVersions: Map<String, String>,
    onOpenGlossary: () -> Unit,
    viewModel: TranslationResourcesViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val versions by viewModel.versions.collectAsStateWithLifecycle()
    val task by viewModel.task.collectAsStateWithLifecycle()
    val models by viewModel.mlKitStates.collectAsStateWithLifecycle()
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingImport = uri }
    val name: (String) -> String = { code -> available.firstOrNull { it.code == code }?.nativeName ?: code }

    Column {
        OutlinedButton(onClick = onOpenGlossary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(stringResource(R.string.glossary_open))
        }

        // ── Biblia ──
        Text(
            text = stringResource(R.string.bible_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        Text(
            text = stringResource(R.string.bible_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (target != Languages.NONE) {
            val forTarget = versions.filter { it.language == target || it.language == target.substringBefore('-') }
            DropdownRow(
                label = stringResource(R.string.bible_version_for, name(target)),
                options = listOf<String?>(null) + forTarget.map { it.id },
                selected = bibleVersions[target]?.takeIf { id -> forTarget.any { it.id == id } },
                optionLabel = { id -> forTarget.firstOrNull { it.id == id }?.let { "${it.name} (${it.abbreviation})" } ?: stringResource(R.string.bible_none) },
                onSelect = { viewModel.select(target, it) },
            )
        }
        versions.forEach { v ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)) {
                Text(
                    text = stringResource(R.string.bible_installed, v.name, name(v.language), v.verseCount),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.delete(v) }) { Text(stringResource(R.string.delete)) }
            }
        }
        viewModel.catalog.filter { c -> versions.none { it.id == c.id } }.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)) {
                Text("${c.name} · ${name(c.language)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(enabled = task !is BibleTask.Working, onClick = { viewModel.download(c) }) {
                    Text(stringResource(R.string.offline_model_download))
                }
            }
        }
        OutlinedButton(
            enabled = task !is BibleTask.Working,
            onClick = { picker.launch(arrayOf("text/plain", "text/tab-separated-values", "application/zip")) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        ) { Text(stringResource(R.string.bible_import)) }
        when (val t = task) {
            is BibleTask.Working -> {
                Text(stringResource(R.string.bible_working, t.name), modifier = Modifier.padding(horizontal = 16.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            is BibleTask.Done -> Text(stringResource(R.string.bible_done, t.verses), modifier = Modifier.padding(horizontal = 16.dp))
            is BibleTask.Failed -> Text(
                stringResource(R.string.bible_failed, t.reason),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            BibleTask.Idle -> Unit
        }

        // ── ML Kit ──
        Text(
            text = stringResource(R.string.mlkit_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        Text(
            text = stringResource(R.string.mlkit_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        viewModel.mlKitLanguages.forEach { lang ->
            val state = models[lang] ?: MlKitModelState.NOT_DOWNLOADED
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(name(lang), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(
                            when (state) {
                                MlKitModelState.READY -> R.string.offline_model_ready
                                MlKitModelState.DOWNLOADING -> R.string.mlkit_downloading
                                MlKitModelState.FAILED -> R.string.offline_model_failed
                                MlKitModelState.NOT_DOWNLOADED -> R.string.mlkit_size
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state == MlKitModelState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (state) {
                    MlKitModelState.READY -> TextButton(onClick = { viewModel.deleteModel(lang) }) { Text(stringResource(R.string.delete)) }
                    MlKitModelState.DOWNLOADING -> Unit
                    else -> TextButton(onClick = { viewModel.downloadModel(lang) }) { Text(stringResource(R.string.offline_model_download)) }
                }
            }
        }
    }

    pendingImport?.let { uri ->
        BibleImportDialog(
            available = available,
            defaultLanguage = target.takeIf { it != Languages.NONE } ?: "es",
            onDismiss = { pendingImport = null },
            onImport = { lang, title, abbreviation ->
                viewModel.import(context.contentResolver, uri, lang, title, abbreviation)
                pendingImport = null
            },
        )
    }
}

@Composable
private fun BibleImportDialog(
    available: List<Language>,
    defaultLanguage: String,
    onDismiss: () -> Unit,
    onImport: (String, String, String) -> Unit,
) {
    var language by remember { mutableStateOf(defaultLanguage) }
    var title by remember { mutableStateOf("") }
    var abbreviation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bible_import)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.bible_import_hint), style = MaterialTheme.typography.bodyMedium)
                DropdownRow(
                    label = stringResource(R.string.bible_language),
                    options = available.map { it.code },
                    selected = language,
                    optionLabel = { code -> available.firstOrNull { it.code == code }?.nativeName ?: code },
                    onSelect = { language = it },
                )
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.bible_name)) }, singleLine = true)
                OutlinedTextField(value = abbreviation, onValueChange = { abbreviation = it.take(12) }, label = { Text(stringResource(R.string.bible_abbreviation)) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && abbreviation.isNotBlank(), onClick = { onImport(language, title.trim(), abbreviation.trim()) }) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
