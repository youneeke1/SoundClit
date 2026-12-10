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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.scd.android.Prefs
import com.scd.android.R
import com.scd.android.SoundCloudLoginDialog
import com.scd.android.SoundCloudWebAuth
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

/** Текст ошибки: служебные метки переводим, остальное показываем как есть. */
private fun messageText(state: CloudState): String? = when (state) {
    is CloudState.Ready -> state.name.takeIf { it.isNotBlank() }
    is CloudState.Expired -> state.message
    is CloudState.Error -> state.message
    else -> null
}

private fun wrongClipboard(context: android.content.Context) {
    android.widget.Toast.makeText(context, context.getString(R.string.cloud_paste_empty), android.widget.Toast.LENGTH_SHORT).show()
}

/** Кнопка переносит токен из буфера обмена: пригодится, если вход был в браузере. */
@Composable
private fun PasteButton(onToken: (String) -> Unit) {
    val context = LocalContext.current
    TextButton(onClick = {
        val value = SoundCloudWebAuth.fromClipboard(context)
        if (value != null) onToken(value) else wrongClipboard(context)
    }) { Text(stringResource(R.string.cloud_paste)) }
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

/** Строка состояния: подпись плюс подробность, если она есть. */
@Composable
private fun StatusLine(state: CloudState) {
    val label = stringResource(statusText(state))
    val detail = messageText(state)?.let { if (it == "short") stringResource(R.string.cloud_token_short) else it }
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (state is CloudState.Ready) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun CloudSettingsPage() {
    val state = Cloud.state
    val busy = Cloud.busy
    val on = Prefs.cloudSync
    val saved = Prefs.cloudToken.isNotBlank()
    var token by remember { mutableStateOf("") }
    var intro by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf(false) }
    if (intro) CloudOnboarding(onLater = { intro = false })
    if (login) SoundCloudLoginDialog(onDismiss = { login = false }) { value ->
        login = false
        Cloud.start { Cloud.connect(value) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.cloud_warn), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.cloud_guide), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        StatusLine(state)
        if (Cloud.lastSync > 0) {
            val stamp = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(Cloud.lastSync))
            Text(stringResource(R.string.cloud_last_sync, stamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (busy) Text(stringResource(R.string.cloud_busy, Cloud.progress), style = MaterialTheme.typography.bodySmall)
        if (on) {
            if (Cloud.tracks.isNotEmpty()) {
                Text(
                    stringResource(R.string.cloud_stats, Cloud.tracks.size, Cloud.playlists.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Cloud.start { Cloud.sync(full = false) } }, enabled = !busy) {
                    Text(stringResource(R.string.cloud_update))
                }
                OutlinedButton(onClick = { Cloud.start { Cloud.sync(full = true) } }, enabled = !busy) {
                    Text(stringResource(R.string.cloud_update_full))
                }
            }
            TextButton(onClick = { Cloud.off() }, enabled = !busy) { Text(stringResource(R.string.cloud_off)) }
        } else if (saved) {
            Text(stringResource(R.string.cloud_saved_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { Cloud.start { Cloud.enable() } }, enabled = !busy) {
                Text(stringResource(R.string.cloud_enable))
            }
        }
        Spacer(Modifier.height(4.dp))
        Button(onClick = { login = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
            Text(stringResource(R.string.cloud_sign_in))
        }
        Text(stringResource(R.string.cloud_sign_in_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (saved) stringResource(R.string.cloud_new_token) else stringResource(R.string.cloud_connect),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TokenField(token, { token = it }, enabled = !busy)
        PasteButton(onToken = { token = it })
        Button(
            onClick = {
                val value = token.trim()
                if (value.isNotEmpty()) {
                    Cloud.start { Cloud.connect(value) }
                    token = ""
                }
            },
            enabled = !busy && token.isNotBlank(),
        ) { Text(stringResource(R.string.cloud_connect)) }
        TextButton(onClick = { intro = true }, enabled = !busy) { Text(stringResource(R.string.cloud_intro_open)) }
        if (saved) TextButton(onClick = { Cloud.forget() }, enabled = !busy) { Text(stringResource(R.string.cloud_forget)) }
    }
}

/**
 * Первый запуск: предупреждение о рисках и тот же ввод токена, что и в настройках.
 * Работа запускается в фоновой области [Cloud], поэтому закрытие окна её не отменяет.
 */
@Composable
fun CloudOnboarding(onLater: () -> Unit) {
    val busy = Cloud.busy
    var token by remember { mutableStateOf("") }
    var login by remember { mutableStateOf(false) }
    if (login) SoundCloudLoginDialog(onDismiss = { login = false }) { value ->
        login = false
        Cloud.start { Cloud.connect(value) }
        onLater()
    }
    AlertDialog(
        onDismissRequest = { onLater() },
        title = { Text(stringResource(R.string.cloud_onboard_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cloud_onboard_body), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.cloud_guide), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { login = true }, enabled = !busy) { Text(stringResource(R.string.cloud_sign_in)) }
                TokenField(token, { token = it }, enabled = !busy)
                PasteButton(onToken = { token = it })
                if (busy) Text(stringResource(R.string.cloud_busy, Cloud.progress), style = MaterialTheme.typography.bodySmall)
                val state = Cloud.state
                if (state is CloudState.Expired || state is CloudState.Error) {
                    Text(stringResource(statusText(state)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    messageText(state)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && token.isNotBlank(),
                onClick = {
                    val value = token.trim()
                    token = ""
                    Cloud.start { Cloud.connect(value) }
                    onLater()
                },
            ) { Text(stringResource(R.string.cloud_connect)) }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text(stringResource(R.string.cloud_onboard_later)) }
        },
    )
}
