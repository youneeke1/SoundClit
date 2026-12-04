package com.scd.android

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File

private data class StoredTrack(val track: Track, val file: File) {
    val bytes: Long get() = file.length().coerceAtLeast(0L)
}

@Composable
fun StorageManagerScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val saved = Downloads.downloaded
    val stored = remember(saved) {
        Downloads.tracks().mapNotNull { track ->
            Downloads.localFile(track.urn)?.takeIf { it.isFile }?.let { StoredTrack(track, it) }
        }.sortedByDescending { it.bytes }
    }
    val total = stored.sumOf { it.bytes }
    val groups = stored.groupBy { it.track.user?.username?.takeIf(String::isNotBlank) ?: "Unknown artist" }
        .toList().sortedByDescending { (_, rows) -> rows.sumOf { it.bytes } }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var pendingDelete by remember { mutableStateOf<List<StoredTrack>?>(null) }

    GlassList {
        item(key = "storage:header") {
            ScreenTop("Storage manager", onBack = { nav.pop() })
        }
        item(key = "storage:summary") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                Text("Downloaded music", style = GlassType.section, color = LocalGlass.current.text)
                Text("${stored.size} tracks · ${formatStorageBytes(total)}", style = GlassType.body, color = LocalGlass.current.text2)
                Text("Files are stored in the app's download location. Removing a track here deletes its downloaded copy, not the SoundCloud like.", style = GlassType.small, color = LocalGlass.current.text3, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (stored.isEmpty()) {
            item(key = "storage:empty") {
                EmptyState(R.drawable.ic_download, "No downloaded tracks yet")
            }
        }
        groups.forEach { (artist, rows) ->
            val bytes = rows.sumOf { it.bytes }
            item(key = "storage:artist:$artist") {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        expanded = if (artist in expanded) expanded - artist else expanded + artist
                    }.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(artist, style = GlassType.rowTitle, color = LocalGlass.current.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${rows.size} tracks · ${formatStorageBytes(bytes)}", style = GlassType.small, color = LocalGlass.current.text2)
                    }
                    GlassChip(if (artist in expanded) "Hide" else "View")
                    Spacer(Modifier.size(8.dp))
                    GlassChip("Delete", onClick = { pendingDelete = rows })
                }
            }
            if (artist in expanded) {
                items(rows, key = { "storage:track:" + it.track.urn }) { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 30.dp, end = 18.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(row.track.title, style = GlassType.body, color = LocalGlass.current.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatStorageBytes(row.bytes)} · ${row.file.extension.uppercase()}", style = GlassType.small, color = LocalGlass.current.text3)
                        }
                        IconOrb(R.drawable.ic_trash, "Remove download", size = 38.dp, iconSize = 16.dp) {
                            pendingDelete = listOf(row)
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { rows ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove downloaded files?") },
            text = { Text(if (rows.size == 1) "Delete this downloaded track from this device?" else "Delete ${rows.size} downloaded tracks from this device?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { Downloads.removeAll(rows.map { it.track.urn }, demote = true) }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

private fun formatStorageBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> "%.1f MB".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.0f KB".format(java.util.Locale.ROOT, bytes / 1024.0)
    else -> "$bytes B"
}
