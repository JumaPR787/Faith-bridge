package com.faithbridge.v2.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.R
import com.faithbridge.v2.audio.CaptureError
import com.faithbridge.v2.audio.CaptureOwner
import com.faithbridge.v2.audio.CaptureState
import com.faithbridge.v2.audio.device.InputKind
import com.faithbridge.v2.core.permissions.SessionPermissions
import com.faithbridge.v2.ui.components.DropdownRow
import com.faithbridge.v2.ui.components.LevelMeterRow

/** Elegir micrófono (integrado, USB, Bluetooth, línea) y probar el nivel en vivo. */
@Composable
fun MicrophoneSection(viewModel: MicrophoneViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val selectedKey by viewModel.selectedKey.collectAsStateWithLifecycle()
    val level by viewModel.level.collectAsStateWithLifecycle()
    val state by viewModel.captureState.collectAsStateWithLifecycle()
    val owner by viewModel.owner.collectAsStateWithLifecycle()
    var permissionDenied by remember { mutableStateOf(false) }

    // Una prueba sin servicio en primer plano no debe seguir con la app en segundo plano.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.stopTest() }

    val selectedDevice = devices.firstOrNull { it.key == selectedKey }
    val needsBluetoothPermission = selectedDevice?.kind == InputKind.BLUETOOTH

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // Sin BLUETOOTH_CONNECT la prueba sigue con el micrófono que Android pueda abrir.
        val micGranted = result[android.Manifest.permission.RECORD_AUDIO] ?: SessionPermissions.canRecord(context)
        permissionDenied = !micGranted
        if (micGranted) viewModel.startTest()
    }

    fun requestAndStart() {
        val wanted = buildList {
            add(android.Manifest.permission.RECORD_AUDIO)
            if (needsBluetoothPermission) SessionPermissions.forBluetoothMic()?.let { add(it) }
        }
        val missing = SessionPermissions.missing(context, wanted)
        if (missing.isEmpty()) viewModel.startTest() else launcher.launch(missing.toTypedArray())
    }

    Column {
        val options: List<String?> = listOf<String?>(null) + devices.map { it.key }
        DropdownRow(
            label = stringResource(R.string.mic_input),
            options = if (selectedKey != null && devices.none { it.key == selectedKey }) options + selectedKey else options,
            selected = selectedKey,
            optionLabel = { key ->
                when {
                    key == null -> stringResource(R.string.mic_default)
                    else -> devices.firstOrNull { it.key == key }?.let { inputDeviceLabel(it) }
                        ?: stringResource(R.string.mic_disconnected)
                }
            },
            onSelect = viewModel::selectDevice,
        )
        Text(
            text = stringResource(R.string.mic_external_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        val testing = owner == CaptureOwner.MIC_TEST
        val sessionActive = owner == CaptureOwner.SESSION
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            when {
                sessionActive -> Text(
                    text = stringResource(R.string.mic_test_session_active),
                    style = MaterialTheme.typography.bodyMedium,
                )
                testing -> OutlinedButton(onClick = viewModel::stopTest) { Text(stringResource(R.string.mic_test_stop)) }
                else -> Button(onClick = { requestAndStart() }) { Text(stringResource(R.string.mic_test_start)) }
            }
        }
        if (permissionDenied) {
            Text(
                text = stringResource(R.string.permission_mic_denied),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (testing || sessionActive) {
            LevelMeterRow(level)
            CaptureStatusText(state)
        } else if (state is CaptureState.Failed) {
            CaptureStatusText(state)
        }
    }
}

@Composable
private fun CaptureStatusText(state: CaptureState) {
    val lines = mutableListOf<Pair<String, Boolean>>() // texto, es advertencia
    when (state) {
        CaptureState.Idle -> Unit
        CaptureState.Starting -> lines += stringResource(R.string.capture_starting) to false
        is CaptureState.Failed -> lines += stringResource(
            when (state.error) {
                CaptureError.PERMISSION_DENIED -> R.string.permission_mic_denied
                CaptureError.MIC_UNAVAILABLE -> R.string.capture_mic_unavailable
                CaptureError.UNEXPECTED -> R.string.capture_failed
            },
        ) to true
        is CaptureState.Running -> {
            lines += stringResource(
                R.string.capture_running_detail,
                inputDeviceLabel(state.device),
                state.captureRate / 1000,
                state.audioSource,
            ) to false
            val processing = buildList {
                if (state.aiNoiseSuppressionActive) add(stringResource(R.string.capture_rnnoise_on))
                if (state.systemNoiseSuppressionActive) add(stringResource(R.string.capture_system_ns_on))
                when (state.vad) {
                    "silero" -> add(stringResource(R.string.capture_vad_silero))
                    "energy" -> add(stringResource(R.string.capture_vad_energy))
                }
            }
            if (processing.isNotEmpty()) lines += processing.joinToString(" · ") to false
            if (!state.aiNoiseSuppressionSupported) lines += stringResource(R.string.capture_rnnoise_unavailable) to true
            if (state.preferredDeviceMissing) lines += stringResource(R.string.capture_preferred_missing) to true
            if (state.silenced) lines += stringResource(R.string.capture_silenced) to true
        }
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        lines.forEach { (text, warning) ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
