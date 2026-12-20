package com.aether.player.core.playermedia3

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.aether.player.core.model.DecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

/**
 * Custom Media3 + NextLib renderers factory combining:
 * 1. Hardware MediaCodec priority with FFmpeg / dav1d / libass software fallback (NextLib).
 * 2. 32-bit Float PCM output to prevent 24-bit/32-bit lossless truncation to 16-bit.
 * 3. Pluggable lossless-aware [AudioProcessor] chain (ReplayGain / Balance / Mono) that
 *    automatically passes through zero-copy when Pure Direct is active.
 */
@OptIn(UnstableApi::class)
internal class AetherRenderersFactory(
    context: Context,
    private val decoderMode: DecoderMode,
    private val enableFloatPcmOutput: Boolean,
    private val audioProcessors: Array<AudioProcessor> = emptyArray(),
) : NextRenderersFactory(context) {

    init {
        val extensionMode = when (decoderMode) {
            DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderMode.HARDWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
            DecoderMode.SOFTWARE, DecoderMode.MPV -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }
        setExtensionRendererMode(extensionMode)
        setEnableDecoderFallback(true)
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink {
        val useFloat = enableFloatPcmOutput || enableFloatOutput
        val builder = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(useFloat)
            // Keep AudioTrack PlaybackParams off when float output is disabled so Media3's
            // SonicAudioProcessor handles 0.25x-4.0x reliably across all sample rates & devices.
            // When float output is active (1.0x lossless audio), enable it as a safe fallback.
            .setEnableAudioTrackPlaybackParams(useFloat || enableAudioOutputPlaybackParams)
        if (audioProcessors.isNotEmpty()) {
            builder.setAudioProcessors(audioProcessors)
        }
        return builder.build()
    }
}
