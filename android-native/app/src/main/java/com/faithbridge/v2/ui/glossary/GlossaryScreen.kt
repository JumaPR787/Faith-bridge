package com.faithbridge.v2.ui.glossary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.domain.model.Language
import com.faithbridge.v2.glossary.GlossaryEntry

/** Glosario editable de términos bíblicos y nombres propios, en todos los idiomas de la app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlossaryScreen(onBack: () -> Unit, viewModel: GlossaryViewModel = hiltViewModel()) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val pair by viewModel.activePair.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<GlossaryEntry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.glossary_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    IconButton(onClick = { confirmRestore = true }) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.glossary_restore))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.glossary_add))
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 88.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text(
                    text = stringResource(R.string.glossary_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.query.value = it },
                    label = { Text(stringResource(R.string.glossary_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            items(entries, key = { it.id }) { entry ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { editing = entry }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${entry.term(pair.first) ?: "—"}  →  ${entry.term(pair.second) ?: "—"}",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = entry.terms.entries.filter { it.key != pair.first && it.key != pair.second }
                                .joinToString(" · ") { it.value },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Switch(checked = entry.enabled, onCheckedChange = { viewModel.toggle(entry, it) })
                }
                HorizontalDivider()
            }
        }
    }

    if (creating || editing != null) {
        GlossaryEntryDialog(
            entry = editing,
            languages = languages,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { terms, note ->
                viewModel.save(editing, terms, note)
                creating = false
                editing = null
            },
            onDelete = editing?.let { e ->
                {
                    viewModel.delete(e)
                    editing = null
                }
            },
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.glossary_restore)) },
            text = { Text(stringResource(R.string.glossary_restore_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restoreDefaults()
                    confirmRestore = false
                }) { Text(stringResource(R.string.glossary_restore)) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun GlossaryEntryDialog(
    entry: GlossaryEntry?,
    languages: List<Language>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>, String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val values = remember(entry) { mutableStateMapOf<String, String>().apply { entry?.terms?.let { putAll(it) } } }
    var note by remember(entry) { mutableStateOf(entry?.note.orEmpty()) }
    val canSave = values.values.count { it.isNotBlank() } >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (entry == null) R.string.glossary_add else R.string.glossary_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                languages.forEach { lang ->
                    OutlinedTextField(
                        value = values[lang.code].orEmpty(),
                        onValueChange = { values[lang.code] = it },
                        label = { Text(lang.nativeName) },
                        singleLine = true,
                    )
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.glossary_note)) })
                if (!canSave) {
                    Text(stringResource(R.string.glossary_need_two), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = { onSave(values.toMap().filterValues { it.isNotBlank() }, note) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
