package com.faithbridge.v2.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.domain.model.Languages
import com.faithbridge.v2.stt.offline.VoskModelState

/** Modelos de Vosk para transcribir sin internet, uno por idioma. */
@Composable
fun OfflineModelsSection(viewModel: OfflineModelsViewModel = hiltViewModel()) {
    val states by viewModel.states.collectAsStateWithLifecycle()
    Column {
        Text(
            text = stringResource(R.string.offline_models_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        viewModel.catalog.forEach { info ->
            val state = states[info.language] ?: VoskModelState.NotDownloaded
            val name = Languages.builtIn.firstOrNull { it.code == info.language }?.nativeName ?: info.language
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = when (state) {
                                VoskModelState.Ready -> stringResource(R.string.offline_model_ready)
                                is VoskModelState.Downloading -> stringResource(R.string.offline_model_downloading, (state.progress * 100).toInt())
                                is VoskModelState.Failed -> stringResource(R.string.offline_model_failed)
                                VoskModelState.NotDownloaded -> stringResource(R.string.offline_model_size, info.approxSizeMb)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state is VoskModelState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when (state) {
                        VoskModelState.Ready -> TextButton(onClick = { viewModel.delete(info.language) }) {
                            Text(stringResource(R.string.offline_model_delete))
                        }
                        is VoskModelState.Downloading -> TextButton(onClick = { viewModel.cancel(info.language) }) {
                            Text(stringResource(R.string.cancel))
                        }
                        else -> TextButton(onClick = { viewModel.download(info.language) }) {
                            Text(stringResource(R.string.offline_model_download))
                        }
                    }
                }
                if (state is VoskModelState.Downloading) {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Text(
            text = stringResource(R.string.offline_models_no_creole),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}
