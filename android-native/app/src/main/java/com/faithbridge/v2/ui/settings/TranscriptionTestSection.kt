package com.faithbridge.v2.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.audio.CaptureOwner
import com.faithbridge.v2.core.permissions.SessionPermissions
import com.faithbridge.v2.metrics.LatencyStage
import com.faithbridge.v2.stt.SpeechErrorKind
import com.faithbridge.v2.stt.SttPhase
import com.faithbridge.v2.ui.theme.LocalLiveColors

@Composable
fun TranscriptionTestSection(viewModel: TranscriptionTestViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val running by viewModel.running.collectAsStateWithLifecycle()
    val owner by viewModel.owner.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val latency by viewModel.latency.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.stop() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.start()
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        when {
            owner == CaptureOwner.SESSION && !running -> Text(stringResource(R.string.mic_test_session_active))
            running -> OutlinedButton(onClick = viewModel::stop) { Text(stringResource(R.string.stt_test_stop)) }
            else -> Button(onClick = {
                if (SessionPermissions.canRecord(context)) viewModel.start()
                else launcher.launch(android.Manifest.permission.RECORD_AUDIO)
            }) { Text(stringResource(R.string.stt_test_start)) }
        }
        if (running) {
            Text(
                text = sttStatusText(status.phase, status.engine?.let { sttProviderLabel(it) }, status.error),
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.phase == SttPhase.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            val requested = status.requested
            if (requested != null && status.engine != null && status.phase != SttPhase.OFFLINE) {
                Text(
                    text = stringResource(R.string.stt_substituted, sttProviderLabel(requested)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            latency[LatencyStage.STT]?.let {
                Text(
                    text = stringResource(R.string.stt_latency, it.p50Ms, it.p95Ms),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            latency[LatencyStage.TRANSLATION]?.let {
                Text(
                    text = stringResource(R.string.translation_latency, it.p50Ms, it.p95Ms),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            transcript.finals.takeLast(3).forEach {
                Text(it.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
            }
            transcript.partial?.let {
                Text(it.text, style = MaterialTheme.typography.bodyLarge, color = LocalLiveColors.current.interimText)
            }
            translations.items.takeLast(3).forEach { t ->
                Text(
                    text = androidx.compose.ui.text.buildAnnotatedString {
                        append(t.stable)
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = LocalLiveColors.current.interimText))
                        append(t.tentative)
                        pop()
                        if (t.failed) append(" ⚠")
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
fun sttStatusText(phase: SttPhase, engineName: String?, error: SpeechErrorKind?): String = when (phase) {
    SttPhase.IDLE -> stringResource(R.string.stt_idle)
    SttPhase.CONNECTING -> stringResource(R.string.stt_connecting, engineName.orEmpty())
    SttPhase.LIVE -> stringResource(R.string.stt_live, engineName.orEmpty())
    SttPhase.RECONNECTING -> stringResource(R.string.stt_reconnecting)
    SttPhase.OFFLINE -> stringResource(R.string.stt_offline)
    SttPhase.FAILED -> stringResource(
        when (error) {
            SpeechErrorKind.QUOTA -> R.string.stt_error_quota
            SpeechErrorKind.SERVICE_UNAVAILABLE -> R.string.stt_error_service
            SpeechErrorKind.UNSUPPORTED_LANGUAGE -> R.string.stt_error_language
            SpeechErrorKind.AUTH -> R.string.stt_error_auth
            SpeechErrorKind.CONFIG, SpeechErrorKind.NETWORK, null -> R.string.stt_error_config
        },
    )
}
