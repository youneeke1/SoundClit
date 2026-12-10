package com.scd.android

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun Modifier.copyProfileLink(): Modifier {
    val urn = Prefs.userUrn ?: return this
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return clickable(onClickLabel = stringResource(R.string.copy_profile_link)) {
        scope.launch {
            if (Prefs.profileLink(urn) == null && !Prefs.offline) {
                val me = try { Api.me() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                if (me?.urn == urn) Prefs.saveProfileLink(urn, me.permalink_url)
            }
            if (Prefs.userUrn == urn) Prefs.profileLink(urn)?.let { Support.copy(context, it) }
        }
    }
}

@Composable
internal fun AccountSubtitle() {
    Text(stringResource(R.string.account_signed_in), style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
}
