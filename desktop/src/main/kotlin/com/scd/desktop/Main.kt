package com.scd.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

private val Ink = Color(0xFF09131D)
private val Panel = Color(0xCC142432)
private val Blue = Color(0xFF72C9F4)
private val Muted = Color(0xFF8DA4B4)

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "SoundClit",) {
        MaterialTheme(colorScheme = darkColorScheme(
            background = Ink, surface = Panel, primary = Blue,
            onBackground = Color(0xFFEAF6FC), onSurface = Color(0xFFEAF6FC)
        )) {
            DesktopShell()
        }
    }
}

@Composable
private fun DesktopShell() {
    var page by remember { mutableStateOf("Home") }
    var query by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(0.72f) }
    val pages = listOf("Home", "Discover", "Search", "Library", "Playlists", "Downloads", "History", "Settings")

    Row(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF08131D), Color(0xFF102A39), Color(0xFF101B2A))))) {
        Column(Modifier.width(224.dp).fillMaxHeight().background(Color(0xAA0B1823)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).background(Blue.copy(alpha=.18f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Blue)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("SoundClit", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text("DESKTOP", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                }
            }
            Spacer(Modifier.height(30.dp))
            Text("WORKSPACE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(10.dp))
            pages.forEach { item ->
                val selected = page == item
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .background(if (selected) Blue.copy(alpha=.14f) else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable { page = item }.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(when(item) {
                        "Home" -> Icons.Default.Home
                        "Discover" -> Icons.Default.Explore
                        "Search" -> Icons.Default.Search
                        "Library" -> Icons.Default.LibraryMusic
                        "Playlists" -> Icons.Default.QueueMusic
                        "Downloads" -> Icons.Default.Download
                        "History" -> Icons.Default.History
                        else -> Icons.Default.Settings
                    }, null, tint = if(selected) Blue else Muted, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(item, color = if(selected) Color.White else Muted, fontWeight = if(selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(color = Blue.copy(alpha=.10f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Text("ACCOUNT", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(5.dp))
                    Text("Not connected", fontWeight = FontWeight.Medium)
                    Text("SoundCloud sign-in", color = Blue, fontSize = 12.sp)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(page, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("Your music, in one place", color = Muted, fontSize = 13.sp)
                }
                OutlinedTextField(query, { query = it }, placeholder = { Text("Search tracks, artists, playlists") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true,
                    modifier = Modifier.width(340.dp), shape = RoundedCornerShape(16.dp))
            }
            Spacer(Modifier.height(24.dp))
            Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha=.07f), RoundedCornerShape(22.dp))) {
                when(page) {
                    "Home" -> Column(Modifier.fillMaxSize().padding(28.dp)) {
                        Text("WELCOME BACK", color = Blue, fontSize = 11.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Your sound. Your space.", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("A native Windows client is taking shape.", color = Muted)
                        Spacer(Modifier.height(28.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            FeatureTile("Your library", "Likes, playlists and saved music", Modifier.weight(1f))
                            FeatureTile("A focused player", "Queue, playback and visual modes", Modifier.weight(1f))
                            FeatureTile("Offline collection", "Local music and downloads", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(28.dp))
                        Text("GETTING STARTED", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("Connect SoundCloud to load your account, tracks and playlists.", fontSize = 16.sp)
                        Text("Account integration is the next implementation milestone.", color = Muted, fontSize = 13.sp)
                    }
                    "Search" -> Column(Modifier.padding(28.dp)) {
                        Text("Search SoundCloud", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        Text(if(query.isBlank()) "Enter a track, artist or playlist above." else "Search interface ready for: $query", color = Muted)
                    }
                    else -> Column(Modifier.padding(28.dp)) {
                        Text(page, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text("This desktop section is scaffolded. Account data and actions will be connected in the next stage.", color = Muted)
                    }
                }
            }
        }
    }
    Surface(color = Color(0xFF0A1722), modifier = Modifier.fillMaxWidth().height(86.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(230.dp)) {
                Text("Nothing playing", fontWeight = FontWeight.SemiBold)
                Text("Choose something from your library", color = Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { }) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White) }
            IconButton(onClick = { playing = !playing }) {
                Icon(if(playing) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled, null, tint = Blue, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = { }) { Icon(Icons.Default.SkipNext, null, tint = Color.White) }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Default.VolumeUp, null, tint = Muted)
            Slider(volume, { volume = it }, modifier = Modifier.width(110.dp))
        }
    }
}

@Composable
private fun FeatureTile(title: String, description: String, modifier: Modifier = Modifier) {
    Surface(color = Color.White.copy(alpha=.045f), shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(description, color = Muted, fontSize = 12.sp)
        }
    }
}
