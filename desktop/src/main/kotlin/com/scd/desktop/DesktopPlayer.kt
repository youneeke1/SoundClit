package com.scd.desktop

import javafx.application.Platform
import javafx.animation.KeyFrame
import javafx.animation.Timeline
import javafx.util.Duration
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaPlayer.Status
import androidx.compose.runtime.mutableStateOf
import java.util.Base64
import java.util.prefs.Preferences

object DesktopPlayer {
    private val prefs = Preferences.userRoot().node("app/soundclit/player")
    val history = mutableStateOf(readHistory())
    val queue = mutableStateOf<List<MusicItem>>(emptyList())
    val index = mutableStateOf(-1)
    val playing = mutableStateOf(false)
    val shuffle = mutableStateOf(false)
    val repeat = mutableStateOf(false)
    val volume = mutableStateOf(0.85f)
    val positionMs = mutableStateOf(0L)
    val durationMs = mutableStateOf(0L)
    val error = mutableStateOf<String?>(null)

    private fun readHistory(): List<MusicItem> = prefs.get("history", "").lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            runCatching {
                val fields = line.split('|')
                fun decode(i: Int) = String(Base64.getUrlDecoder().decode(fields[i]), Charsets.UTF_8)
                MusicItem(decode(0), decode(1), decode(2), fields[3].toLong(), decode(4).ifBlank { null }, decode(5).ifBlank { null })
            }.getOrNull()
        }.toList()

    private fun record(track: MusicItem) {
        val updated = (listOf(track) + history.value.filterNot { it.urn == track.urn }).take(30)
        history.value = updated
        prefs.put("history", updated.joinToString("\n") { item ->
            fun encode(value: String?) = Base64.getUrlEncoder().withoutPadding().encodeToString((value ?: "").toByteArray(Charsets.UTF_8))
            listOf(encode(item.urn), encode(item.title), encode(item.artist), item.durationMs.toString(), encode(item.artwork), encode(item.permalink)).joinToString("|")
        })
    }

    private var player: MediaPlayer? = null
    private var ticker: Timeline? = null
    var onRequestTrack: ((MusicItem) -> Unit)? = null

    fun initialize() {
        try { Platform.startup { Platform.setImplicitExit(false) } }
        catch (_: IllegalStateException) { Platform.setImplicitExit(false) }
    }

    fun setQueue(items: List<MusicItem>, startIndex: Int) {
        queue.value = items
        index.value = startIndex.coerceIn(items.indices)
    }

    fun playUrl(url: String, track: MusicItem) {
        record(track)
        Platform.runLater {
            runCatching {
                player?.stop()
                player?.dispose()
                ticker?.stop()
                error.value = null
                positionMs.value = 0L
                durationMs.value = track.durationMs
                val media = Media(url)
                val next = MediaPlayer(media)
                player = next
                next.volume = volume.value.toDouble()
                next.setOnReady {
                    durationMs.value = next.totalDuration.toMillis().toLong().coerceAtLeast(track.durationMs)
                    next.play()
                    playing.value = true
                    ticker = Timeline(KeyFrame(Duration.millis(250.0), javafx.event.EventHandler {
                        positionMs.value = next.currentTime.toMillis().toLong().coerceAtLeast(0L)
                        if (next.totalDuration.isUnknown.not()) durationMs.value = next.totalDuration.toMillis().toLong()
                        playing.value = next.status == Status.PLAYING
                    })).apply { cycleCount = Timeline.INDEFINITE; play() }
                }
                next.setOnEndOfMedia { nextTrack() }
                next.setOnError {
                    playing.value = false
                    error.value = next.error?.message ?: "Audio playback failed"
                }
                media.setOnError {
                    playing.value = false
                    error.value = media.error?.message ?: "Unsupported audio stream"
                }
            }.onFailure {
                playing.value = false
                error.value = it.message ?: "Unable to start audio"
            }
        }
    }

    fun toggle() {
        Platform.runLater {
            val p = player ?: return@runLater
            if (p.status == Status.PLAYING) { p.pause(); playing.value = false }
            else { p.play(); playing.value = true }
        }
    }

    fun setVolume(value: Float) {
        val normalized = value.coerceIn(0f, 1f)
        volume.value = normalized
        Platform.runLater { player?.volume = normalized.toDouble() }
    }

    fun seekTo(ms: Long) {
        Platform.runLater {
            val p = player ?: return@runLater
            p.seek(Duration.millis(ms.coerceAtLeast(0L).toDouble()))
            positionMs.value = ms.coerceAtLeast(0L)
        }
    }

    fun nextTrack() {
        val items = queue.value
        if (items.isEmpty()) { playing.value = false; return }
        val next = when {
            repeat.value -> index.value.coerceAtLeast(0)
            shuffle.value && items.size > 1 -> (items.indices.filter { it != index.value }).random()
            else -> index.value + 1
        }
        if (next in items.indices) {
            index.value = next
            onRequestTrack?.invoke(items[next])
        } else playing.value = false
    }

    fun previousTrack() {
        if (positionMs.value > 3000L) { seekTo(0L); return }
        val prev = index.value - 1
        if (prev in queue.value.indices) {
            index.value = prev
            onRequestTrack?.invoke(queue.value[prev])
        } else seekTo(0L)
    }

    fun clear() {
        Platform.runLater {
            ticker?.stop()
            player?.stop()
            player?.dispose()
            player = null
            playing.value = false
            positionMs.value = 0L
            durationMs.value = 0L
        }
        queue.value = emptyList()
        index.value = -1
    }
}
