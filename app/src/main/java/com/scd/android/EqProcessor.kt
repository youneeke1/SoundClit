package com.scd.android

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

@UnstableApi
class EqProcessor(private val targetGain: () -> Float = { 1f }) : BaseAudioProcessor() {
    private val dsp = EqDsp()
    private var gain = 1f
    private var failed = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val pcm = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        return if (pcm && inputAudioFormat.channelCount in 1..8) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val format = inputAudioFormat
        gain = 1f
        failed = false
        if (format != AudioProcessor.AudioFormat.NOT_SET) {
            try { dsp.configure(format.sampleRate, format.channelCount) }
            catch (_: RuntimeException) { failed = true }
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val format = inputAudioFormat
        val channels = format.channelCount
        val out = replaceOutputBuffer(remaining)
        val start = inputBuffer.position()
        if (failed || channels !in 1..8) {
            out.put(inputBuffer).flip()
            return
        }
        try {
            val target = targetGain()
            val floating = format.encoding == C.ENCODING_PCM_FLOAT
            val frames = remaining / ((if (floating) 4 else 2) * channels)
            val step = (50f / format.sampleRate).coerceAtMost(1f)
            repeat(frames) {
                dsp.beginFrame()
                gain += (target - gain).coerceIn(-step, step)
                if (gain == 1f && dsp.bypass) {
                    if (floating) repeat(channels) {
                        val x = inputBuffer.getFloat()
                        out.putFloat(if (x.isFinite()) x else 0f)
                    } else repeat(channels) { out.putShort(inputBuffer.getShort()) }
                    return@repeat
                }
                for (channel in 0 until channels) {
                    val x = if (floating) inputBuffer.getFloat().toDouble() else inputBuffer.getShort() / 32768.0
                    val value = if (dsp.bypass) x else dsp.process(channel, x)
                    val y = if (value.isFinite()) (value * gain).coerceIn(-1.0, 1.0) else 0.0
                    if (floating) out.putFloat(y.toFloat())
                    else out.putShort((y * 32768.0).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
            while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        } catch (_: RuntimeException) {
            failed = true
            dsp.reset()
            inputBuffer.position(start)
            out.clear()
            out.put(inputBuffer)
        }
        out.flip()
    }
}

@UnstableApi
class EqRenderersFactory(context: Context, private val gain: () -> Float = { 1f }) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
        .setAudioProcessors(arrayOf<AudioProcessor>(EqProcessor(gain), SpectrumCaptureProcessor()))
        .build()
}


/** Captures short PCM amplitude windows from the player's output without microphone access. */
object AudioSpectrum {
    private val latest = AtomicReference(FloatArray(64))

    fun publish(values: FloatArray) {
        latest.set(values)
    }

    fun snapshot(): FloatArray = latest.get().copyOf()
}

@UnstableApi
private class SpectrumCaptureProcessor : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        return if (supported && inputAudioFormat.channelCount in 1..8) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return
        val format = inputAudioFormat
        val channels = format.channelCount
        val floating = format.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (floating) 4 else 2
        val frames = remaining / (bytesPerSample * channels)
        if (frames > 0) {
            val view = inputBuffer.duplicate().order(inputBuffer.order())
            val levels = FloatArray(64)
            for (frame in 0 until frames) {
                var peak = 0f
                repeat(channels) {
                    val value = if (floating) view.getFloat() else view.getShort() / 32768f
                    peak = maxOf(peak, abs(value).coerceIn(0f, 1f))
                }
                val band = (frame * levels.size / frames).coerceIn(0, levels.lastIndex)
                levels[band] = maxOf(levels[band], peak)
            }
            AudioSpectrum.publish(levels)
        }
        val output = replaceOutputBuffer(remaining)
        output.put(inputBuffer).flip()
    }
}
