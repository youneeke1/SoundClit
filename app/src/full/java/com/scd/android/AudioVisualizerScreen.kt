package com.scd.android

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun AudioVisualizerScreen() {
    val p = LocalGlass.current
    val nav = LocalNav.current
    BackHandler { nav.pop() }

    val samples = rememberWaveSamples(NowPlaying.urn, NowPlaying.waveformUrl, 72)
    var liveLevels by remember { mutableStateOf(List(64) { 0f }) }
    LaunchedEffect(Unit) {
        while (true) {
            if (NowPlaying.isPlaying) liveLevels = AudioSpectrum.snapshot().toList()
            delay(33)
        }
    }
    val transition = rememberInfiniteTransition(label = "audio-visualizer")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "visualizer-phase",
    )
    val duration = NowPlaying.duration
    val position = NowPlaying.position.coerceAtLeast(0L)
    val progress = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconOrb(R.drawable.ic_chevron_down, "Back", size = 46.dp, onClick = { nav.pop() })
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("AUDIO VISUALIZER", style = GlassType.eyebrow, color = p.text3)
                    Text("Now playing", style = GlassType.title, color = p.text)
                }
                Box(
                    Modifier.size(10.dp).background(
                        if (NowPlaying.isPlaying) p.accent else p.text3,
                        RoundedCornerShape(50),
                    ),
                )
            }

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    NowPlaying.title.ifBlank { "No track selected" },
                    style = GlassType.title,
                    color = p.text,
                    maxLines = 2,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    NowPlaying.artist.ifBlank { " " },
                    style = GlassType.body,
                    color = p.text2,
                    maxLines = 1,
                )
                Spacer(Modifier.height(34.dp))
                Canvas(Modifier.fillMaxWidth().height(260.dp)) {
                    val liveAvailable = liveLevels.any { it > 0.001f }
                    val visualData = if (liveAvailable) liveLevels else samples
                    if (visualData.isNotEmpty()) {
                        val slot = size.width / visualData.size
                        val barWidth = (slot * 0.56f).coerceAtLeast(2f)
                        val centerY = size.height * 0.5f
                        visualData.forEachIndexed { index, sample ->
                            val movement = if (NowPlaying.isPlaying && !liveAvailable) {
                                0.25f + 0.75f * abs(sin(phase + index * 0.34f))
                            } else 0f
                            val level = if (liveAvailable) sample.coerceIn(0.015f, 1f) else
                                (sample.coerceIn(0.04f, 1f) * 0.68f + movement * 0.32f)
                            val barHeight = (level * size.height * 0.43f).coerceAtLeast(3f)
                            val x = index * slot + (slot - barWidth) / 2f
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(p.accent2, p.accent, p.glowStrong),
                                    startY = centerY - barHeight,
                                    endY = centerY + barHeight,
                                ),
                                topLeft = Offset(x, centerY - barHeight),
                                size = Size(barWidth, barHeight * 2f),
                                cornerRadius = CornerRadius(barWidth / 2f),
                            )
                        }
                    } else {
                        drawLine(
                            color = p.text3.copy(alpha = 0.35f),
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                if (samples.isEmpty()) {
                    Text(
                        "waveform data is not available for this track",
                        style = GlassType.small,
                        color = p.text3,
                    )
                } else {
                    Text(
                        if (liveAvailable) "LIVE AUDIO" else if (NowPlaying.isPlaying) "TRACK WAVEFORM" else "PAUSED",
                        style = GlassType.eyebrow,
                        color = p.accent,
                    )
                }
            }

            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(p.text3.copy(alpha = 0.2f), RoundedCornerShape(4.dp))) {
                    Box(Modifier.fillMaxWidth(progress).height(3.dp).background(p.accent, RoundedCornerShape(4.dp)))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(position), style = GlassType.mono.copy(fontSize = 12.sp), color = p.text2)
                    Text(
                        if (duration > 0L) formatDuration(duration) else "--:--",
                        style = GlassType.mono.copy(fontSize = 12.sp),
                        color = p.text3,
                    )
                }
            }
        }
    }
}
