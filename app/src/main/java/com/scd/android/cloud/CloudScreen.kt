package com.scd.android.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.scd.android.R
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun statusText(state: CloudState): Int = when (state) {
    CloudState.Off -> R.string.cloud_status_off
    CloudState.NoToken -> R.string.cloud_status_no_token
    CloudState.Checking -> R.string.cloud_status_checking
    is CloudState.Ready -> R.string.cloud_status_ready
    is CloudState.Expired -> R.string.cloud_status_expired
    is CloudState.Error -> R.string.cloud_status_error
}

@Composable
private fun TokenField(value: String, onValue: (String) -> Unit, enabled: Boolean) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = false,
        maxLines = 3,
        label = { Text(stringResource(R.string.cloud_token_label)) },
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { shown = !shown }) {
                Text(stringResource(if (shown) R.string.cloud_hide else R.string.cloud_show))
            }
        },
    )
}

@Composable
fun CloudSettingsPage() {
    val scope = rememberCoroutineScope()
    val state = Cloud.state
    val busy = Cloud.busy
    var token by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.cloud_warn), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.cloud_guide), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        TokenField(token, { token = it }, enabled = !busy)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scope.launch { Cloud.connect(token); if (Cloud.state is CloudState.Ready) token = "" } }, enabled = !busy) {
                Text(stringResource(R.string.cloud_connect))
            }
        }
        val label = stringResource(statusText(state))
        Text(
            when (state) {
                is CloudState.Ready -> if (state.name.isNotBlank()) "$label · ${state.name}" else label
                is CloudState.Expired -> "$label · ${state.message}"
                is CloudState.Error -> "$label · ${state.message}"
                else -> label
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        if (Cloud.lastSync > 0) {
            val stamp = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(Cloud.lastSync))
            Text(stringResource(R.string.cloud_last_sync, stamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (Cloud.enabled) {
            if (Cloud.tracks.isNotEmpty()) {
                Text(
                    stringResource(R.string.cloud_stats, Cloud.tracks.size, Cloud.playlists.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (busy) Text(stringResource(R.string.cloud_busy, Cloud.progress), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { scope.launch { Cloud.sync(full = false) } }, enabled = !busy) {
                    Text(stringResource(R.string.cloud_update))
                }
                OutlinedButton(onClick = { scope.launch { Cloud.sync(full = true) } }, enabled = !busy) {
                    Text(stringResource(R.string.cloud_update_full))
                }
            }
            TextButton(onClick = { Cloud.disconnect() }, enabled = !busy) { Text(stringResource(R.string.cloud_disconnect)) }
        }
    }
}

/** Первый запуск: предупреждение о рисках и тот же ввод токена, что и в настройках. */
@Composable
fun CloudOnboarding(onLater: () -> Unit) {
    val scope = rememberCoroutineScope()
    val busy = Cloud.busy
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onLater() },
        title = { Text(stringResource(R.string.cloud_onboard_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cloud_onboard_body), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.cloud_guide), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TokenField(token, { token = it }, enabled = !busy)
                if (busy) Text(stringResource(R.string.cloud_busy, Cloud.progress), style = MaterialTheme.typography.bodySmall)
                val state = Cloud.state
                if (state is CloudState.Expired || state is CloudState.Error) {
                    Text(stringResource(statusText(state)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                scope.launch {
                    Cloud.connect(token)
                    if (Cloud.state is CloudState.Ready) onLater()
                }
            }) { Text(stringResource(R.string.cloud_connect)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onLater) { Text(stringResource(R.string.cloud_onboard_later)) }
        },
    )
}
