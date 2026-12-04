package com.scd.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.net.URI

private val Ink = Color(0xFF09131D)
private val Panel = Color(0xCC142432)
private val Blue = Color(0xFF72C9F4)
private val Muted = Color(0xFF8DA4B4)

fun main() = application {
    DesktopPlayer.initialize()
    Window(onCloseRequest = ::exitApplication, title = "SoundClit Desktop") {
        MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Blue,
            onBackground = Color(0xFFEAF6FC), onSurface = Color(0xFFEAF6FC))) { DesktopShell() }
    }
}

@Composable
private fun DesktopShell() {
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf("Home") }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready") }
    var account by remember { mutableStateOf(SoundCloudGateway.accountLabel()) }
    var loginRequest by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<OwnedPlaylist>>(emptyList()) }
    var openedPlaylist by remember { mutableStateOf<OwnedPlaylist?>(null) }
    var playlistTracks by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var newPlaylistPrivate by remember { mutableStateOf(true) }
    var likedTracks by remember { mutableStateOf<List<MusicItem>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var selectedTrack by remember { mutableStateOf<MusicItem?>(null) }
    val pages = listOf("Home", "Discover", "Search", "Library", "Playlists", "Queue", "Downloads", "History", "Settings")

    fun runTask(label: String, task: suspend () -> Unit) {
        scope.launch {
            busy = true; status = label
            try { task(); status = "Ready" }
            catch (e: Exception) { status = e.message ?: "Request failed" }
            finally { busy = false }
        }
    }

    fun playTrack(track: MusicItem, source: List<MusicItem>) {
        val index = source.indexOfFirst { it.urn == track.urn }.coerceAtLeast(0)
        DesktopPlayer.setQueue(source, index)
        selectedTrack = track
        runTask("Resolving audio stream…") {
            val url = SoundCloudGateway.resolvePlayableUrl(track)
            DesktopPlayer.playUrl(url, track)
        }
    }
    DesktopPlayer.onRequestTrack = { track ->
        runTask("Loading next track…") {
            val url = SoundCloudGateway.resolvePlayableUrl(track)
            selectedTrack = track
            DesktopPlayer.playUrl(url, track)
        }
    }

    if(showCreatePlaylist) {
        AlertDialog(
            onDismissRequest={showCreatePlaylist=false},
            title={Text("Create playlist")},
            text={
                Column {
                    OutlinedTextField(value=newPlaylistTitle,onValueChange={newPlaylistTitle=it},label={Text("Playlist name")},singleLine=true)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=newPlaylistPrivate,onCheckedChange={newPlaylistPrivate=it})
                        Text("Private playlist")
                    }
                }
            },
            confirmButton={
                TextButton(enabled=newPlaylistTitle.isNotBlank()&&!busy,onClick={
                    val title=newPlaylistTitle.trim()
                    val sharing=if(newPlaylistPrivate) "private" else "public"
                    showCreatePlaylist=false
                    runTask("Creating playlist…") {
                        val created=SoundCloudGateway.createPlaylist(title,sharing)
                        playlists=if(created!=null) playlists+created else SoundCloudGateway.myPlaylists()
                        openedPlaylist=created
                        playlistTracks=emptyList()
                        newPlaylistTitle=""
                    }
                }) { Text("Create") }
            },
            dismissButton={TextButton(onClick={showCreatePlaylist=false}){Text("Cancel")}}
        )
    }
    Column(Modifier.fillMaxSize()) {
    Row(Modifier.weight(1f).fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF08131D), Color(0xFF102A39), Color(0xFF101B2A))))) {
        Column(Modifier.width(224.dp).fillMaxHeight().background(Color(0xAA0B1823)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).background(Blue.copy(alpha=.18f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Blue)
                }
                Spacer(Modifier.width(10.dp))
                Column { Text("SoundClit", fontWeight = FontWeight.Bold, fontSize = 19.sp); Text("DESKTOP", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp) }
            }
            Spacer(Modifier.height(30.dp)); Text("WORKSPACE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(10.dp))
            pages.forEach { item ->
                val selected = page == item
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(if(selected) Blue.copy(alpha=.14f) else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable {
                        page = item
                        when(item) {
                            "Discover" -> runTask("Loading Wave…") { items = SoundCloudGateway.wave() }
                            "Playlists" -> if(SoundCloudGateway.hasSession()) runTask("Loading your playlists…") { playlists = SoundCloudGateway.myPlaylists() }
                            "Library" -> if(SoundCloudGateway.hasSession()) runTask("Loading liked tracks…") { likedTracks = SoundCloudGateway.likedTracks() }
                        }
                    }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(when(item) {
                        "Home" -> Icons.Default.Home; "Discover" -> Icons.Default.Explore; "Search" -> Icons.Default.Search
                        "Library" -> Icons.Default.LibraryMusic; "Playlists" -> Icons.Default.QueueMusic; "Queue" -> Icons.Default.PlaylistPlay
                        "Downloads" -> Icons.Default.Download; "History" -> Icons.Default.History; else -> Icons.Default.Settings
                    }, null, tint = if(selected) Blue else Muted, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(12.dp)); Text(item, color = if(selected) Color.White else Muted, fontWeight = if(selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(color = Blue.copy(alpha=.10f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable {
                if (!SoundCloudGateway.hasSession()) runTask("Starting SoundCloud sign-in…") {
                    val (url, id) = SoundCloudGateway.beginLogin()
                    loginRequest = id
                    Desktop.getDesktop().browse(URI(url))
                    status = "Finish sign-in in your browser…"
                    repeat(120) {
                        delay(2500)
                        val username = SoundCloudGateway.pollLogin(id)
                        if (username != null) {
                            account = username
                            loginRequest = null
                            status = "Connected as $username"
                            return@runTask
                        }
                    }
                    error("Sign-in timed out. Try again.")
                } else {
                    SoundCloudGateway.clearSession(); account = "Not connected"; playlists = emptyList()
                }
            }) {
                Column(Modifier.padding(13.dp)) {
                    Text("SOUNDCLOUD ACCOUNT", color = Muted, fontSize = 10.sp, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(5.dp)); Text(account, fontWeight = FontWeight.Medium)
                    Text(if(SoundCloudGateway.hasSession()) "Click to disconnect" else "Click to connect", color = Blue, fontSize = 12.sp)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(page, fontSize = 28.sp, fontWeight = FontWeight.Bold); Text("Your music, in one place", color = Muted, fontSize = 13.sp) }
                OutlinedTextField(query, { query = it }, placeholder = { Text("Search tracks, artists, playlists") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = {
                        IconButton(enabled = query.isNotBlank() && !busy, onClick = { page = "Search"; runTask("Searching SoundCloud…") { items = SoundCloudGateway.searchTracks(query) } }) { Icon(Icons.Default.ArrowForward, null) }
                    }, singleLine = true, modifier = Modifier.width(390.dp), shape = RoundedCornerShape(16.dp))
            }
            Spacer(Modifier.height(22.dp))
            Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1f).fillMaxWidth().border(1.dp, Color.White.copy(alpha=.07f), RoundedCornerShape(22.dp))) {
                Column(Modifier.fillMaxSize().padding(26.dp)) {
                    when(page) {
                        "Home" -> {
                            Text("YOUR SOUND. YOUR SPACE.", color = Blue, fontSize = 11.sp, letterSpacing = 2.sp)
                            Spacer(Modifier.height(8.dp)); Text("SoundClit Desktop", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            Text("Native Windows client connected to the same SoundClit service layer.", color = Muted)
                            Spacer(Modifier.height(24.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FeatureTile("SoundCloud account", "Browser-based sign-in and saved session", Modifier.weight(1f))
                                FeatureTile("Search", "Live track search through SoundClit API", Modifier.weight(1f))
                                FeatureTile("Your playlists", "Owned playlists with cursor pagination", Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(22.dp))
                            Text("QUICK START", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                            Text("Connect your SoundCloud account using the panel at the lower left.", modifier = Modifier.padding(top=8.dp))
                            Text("Discover loads the Wave recommendations feed; Search queries live tracks.", color = Muted, fontSize = 13.sp)
                        }
                        "Search", "Discover" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if(page=="Discover") "Wave recommendations" else "Search results", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                TextButton(enabled=!busy, onClick={ runTask("Refreshing…") { items = if(page=="Discover") SoundCloudGateway.wave() else SoundCloudGateway.searchTracks(query) } }) { Text("Refresh") }
                            }
                            if(items.isEmpty()) Text(if(busy) "Loading…" else "No tracks yet. Search for music or refresh this section.", color=Muted, modifier=Modifier.padding(top=14.dp))
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(items, key={it.urn}) { track ->
                                    TrackRow(track, selectedTrack==track, onClick={ playTrack(track, items) })
                                }
                            }
                        }
                        "History" -> {
                            Text("Recently played",fontSize=21.sp,fontWeight=FontWeight.SemiBold)
                            if(DesktopPlayer.history.value.isEmpty()) Text("Your listening history will appear here.",color=Muted,modifier=Modifier.padding(top=12.dp))
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(DesktopPlayer.history.value,key={it.urn}) { track ->
                                    TrackRow(track,selectedTrack==track,onClick={playTrack(track,DesktopPlayer.history.value)})
                                }
                            }
                        }
                        "Queue" -> {
                            Text("Playback queue",fontSize=21.sp,fontWeight=FontWeight.SemiBold)
                            if(DesktopPlayer.queue.value.isEmpty()) Text("Play a track from Search, Discover, Library or a playlist to build the queue.",color=Muted,modifier=Modifier.padding(top=12.dp))
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(DesktopPlayer.queue.value,key={it.urn}) { track ->
                                    TrackRow(track,DesktopPlayer.queue.value.getOrNull(DesktopPlayer.index.value)==track,onClick={
                                        playTrack(track,DesktopPlayer.queue.value)
                                    })
                                }
                            }
                        }
                        "Library", "Playlists" -> {
                            val showingLiked = page == "Library"
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(if(showingLiked) "Liked tracks" else "Your SoundCloud playlists", fontSize=21.sp, fontWeight=FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                if(!showingLiked) TextButton(enabled=SoundCloudGateway.hasSession()&&!busy,onClick={newPlaylistTitle="";showCreatePlaylist=true}){Text("New playlist")}
                                TextButton(enabled=SoundCloudGateway.hasSession()&&!busy, onClick={
                                    runTask(if(showingLiked) "Syncing liked tracks…" else "Syncing playlists…") {
                                        if(showingLiked) likedTracks=SoundCloudGateway.likedTracks()
                                        else playlists=SoundCloudGateway.myPlaylists()
                                    }
                                }){Text("Sync")}
                            }
                            if(!SoundCloudGateway.hasSession()) Text("Connect your SoundCloud account to view your library.", color=Muted)
                            else if(showingLiked) {
                                if(likedTracks.isEmpty()) Text("No liked tracks loaded yet.", color=Muted)
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(likedTracks,key={it.urn}) { track ->
                                        TrackRow(track, selectedTrack==track, onClick={ playTrack(track, likedTracks) })
                                    }
                                }
                            } else if(openedPlaylist != null) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    IconButton(onClick={ openedPlaylist=null; playlistTracks=emptyList() }) { Icon(Icons.Default.ArrowBack,null) }
                                    Text(openedPlaylist!!.title,fontSize=18.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                                    TextButton(enabled=!busy,onClick={
                                        val current=openedPlaylist!!
                                        val sharing=if(current.sharing=="private") "public" else "private"
                                        runTask("Updating playlist privacy…") {
                                            SoundCloudGateway.setPlaylistSharing(current.urn,sharing)
                                            val updated=current.copy(sharing=sharing)
                                            openedPlaylist=updated
                                            playlists=playlists.map { if(it.urn==updated.urn) updated else it }
                                        }
                                    }) { Text(if(openedPlaylist!!.sharing=="private") "Make public" else "Make private") }
                                }
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(playlistTracks,key={it.urn}) { track ->
                                        TrackRow(track,selectedTrack==track,onClick={playTrack(track,playlistTracks)})
                                    }
                                }
                            } else {
                                LazyColumn(Modifier.fillMaxSize()) { items(playlists,key={it.urn}) { p ->
                                    Column(Modifier.fillMaxWidth().clickable {
                                        runTask("Loading playlist tracks…") {
                                            playlistTracks=SoundCloudGateway.playlistTracks(p.urn)
                                            openedPlaylist=p
                                        }
                                    }.padding(vertical=12.dp)) {
                                        Text(p.title,fontWeight=FontWeight.SemiBold)
                                        Text("${p.trackCount} tracks  ·  ${p.sharing}",color=Muted,fontSize=12.sp)
                                    }
                                    HorizontalDivider(color=Color.White.copy(alpha=.06f))
                                } }
                            }
                        }
                        else -> {
                            Text(page, fontSize=22.sp, fontWeight=FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Text("This module is not yet ported. It is intentionally marked unavailable instead of showing fake controls.", color=Muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(if(busy) "● $status" else status, color=if(status.startsWith("SoundClit API")||status.contains("failed")||status.contains("timed out")) Color(0xFFFF9A8A) else Muted, fontSize=11.sp)
        }
    }
    Surface(color=Color(0xFF0A1722), modifier=Modifier.fillMaxWidth().height(84.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal=22.dp), verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.width(300.dp)) {
                Text(selectedTrack?.title ?: "Nothing playing", fontWeight=FontWeight.SemiBold, maxLines=1)
                Text(selectedTrack?.artist ?: "Select a track", color=Muted, fontSize=11.sp)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick={ DesktopPlayer.shuffle.value = !DesktopPlayer.shuffle.value }) { Icon(Icons.Default.Shuffle,null,tint=if(DesktopPlayer.shuffle.value) Blue else Muted) }
            IconButton(onClick={ DesktopPlayer.previousTrack() }) { Icon(Icons.Default.SkipPrevious,null,tint=Muted) }
            IconButton(enabled=selectedTrack!=null, onClick={ DesktopPlayer.toggle() }) {
                Icon(if(DesktopPlayer.playing.value) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled,null,tint=Blue,modifier=Modifier.size(38.dp))
            }
            IconButton(onClick={ DesktopPlayer.nextTrack() }) { Icon(Icons.Default.SkipNext,null,tint=Muted) }
            IconButton(onClick={ DesktopPlayer.repeat.value = !DesktopPlayer.repeat.value }) { Icon(Icons.Default.Repeat,null,tint=if(DesktopPlayer.repeat.value) Blue else Muted) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.width(230.dp)) {
                val duration = DesktopPlayer.durationMs.value
                val position = DesktopPlayer.positionMs.value
                Slider(
                    value = if(duration>0) position.toFloat().coerceIn(0f,duration.toFloat()) else 0f,
                    onValueChange = { DesktopPlayer.seekTo(it.toLong()) },
                    valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()),
                    enabled = duration>0
                )
                Text(if(DesktopPlayer.error.value!=null) DesktopPlayer.error.value!! else if(duration>0) "${position/1000}s / ${duration/1000}s" else "SoundCloud playback", color=if(DesktopPlayer.error.value!=null) Color(0xFFFF9A8A) else Muted, fontSize=10.sp)
            }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Default.VolumeUp,null,tint=Muted,modifier=Modifier.size(17.dp))
            Slider(value=DesktopPlayer.volume.value,onValueChange={DesktopPlayer.setVolume(it)},modifier=Modifier.width(105.dp))
        }
    }
    }
}

@Composable
private fun TrackRow(track: MusicItem, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if(selected) Blue.copy(alpha=.09f) else Color.Transparent, RoundedCornerShape(12.dp))
        .clickable(onClick=onClick).padding(12.dp), verticalAlignment=Alignment.CenterVertically) {
        Icon(Icons.Default.MusicNote,null,tint=Blue,modifier=Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title,fontWeight=FontWeight.SemiBold,maxLines=1)
            Text(track.artist,color=Muted,fontSize=12.sp)
        }
        Text(if(track.access=="blocked") "Unavailable" else "Select",color=Muted,fontSize=11.sp)
    }
}

@Composable
private fun FeatureTile(title:String, description:String, modifier:Modifier=Modifier) {
    Surface(color=Color.White.copy(alpha=.045f),shape=RoundedCornerShape(16.dp),modifier=modifier) {
        Column(Modifier.padding(16.dp)) { Text(title,fontWeight=FontWeight.SemiBold); Spacer(Modifier.height(6.dp)); Text(description,color=Muted,fontSize=12.sp) }
    }
}
