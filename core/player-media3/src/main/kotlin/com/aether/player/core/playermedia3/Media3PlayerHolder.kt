package com.aether.player.core.playermedia3

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.playermedia3.dsp.ReplayGainAndBalanceAudioProcessor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the shared Media3 ExoPlayer instance and lossless DSP AudioProcessor used simultaneously
 * by [Media3PlaybackEngine] and [com.aether.player.core.playermedia3.service.AetherMediaSessionService].
 */
@Singleton
@OptIn(UnstableApi::class)
class Media3PlayerHolder @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO
    private var currentFloatOutput: Boolean = true
    private var _player: ExoPlayer? = null

    val replayGainProcessor: ReplayGainAndBalanceAudioProcessor = ReplayGainAndBalanceAudioProcessor()

    var onPlayerReplaced: ((ExoPlayer) -> Unit)? = null

    val isFloatOutputEnabled: Boolean
        get() = currentFloatOutput

    val activeDecoderMode: DecoderMode
        get() = currentDecoderMode

    val player: ExoPlayer
        get() = _player ?: createPlayer(currentDecoderMode, currentFloatOutput).also { _player = it }

    fun rebuild(
        decoderMode: DecoderMode,
        enableFloatOutput: Boolean,
        overrideSpeed: Float? = null,
    ): ExoPlayer {
        val existing = _player
        if (existing != null &&
            currentDecoderMode == decoderMode &&
            currentFloatOutput == enableFloatOutput
        ) {
            if (overrideSpeed != null) {
                existing.setPlaybackParameters(
                    PlaybackParameters(overrideSpeed.coerceIn(0.25f, 4.0f), 1.0f),
                )
            }
            return existing
        }

        val savedItems = existing?.let { p ->
            List(p.mediaItemCount) { idx -> p.getMediaItemAt(idx) }
        }.orEmpty()
        val savedIndex = existing?.currentMediaItemIndex?.coerceAtLeast(0) ?: 0
        val savedPosition = existing?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val savedPlayWhenReady = existing?.playWhenReady ?: false
        val savedSpeed = (overrideSpeed ?: existing?.playbackParameters?.speed ?: 1f).coerceIn(0.25f, 4.0f)
        val savedRepeat = existing?.repeatMode ?: ExoPlayer.REPEAT_MODE_OFF
        val savedShuffle = existing?.shuffleModeEnabled ?: false
        val savedSkipSilence = existing?.skipSilenceEnabled ?: false

        currentDecoderMode = decoderMode
        currentFloatOutput = enableFloatOutput
        val fresh = createPlayer(decoderMode, enableFloatOutput)
        _player = fresh

        fresh.repeatMode = savedRepeat
        fresh.shuffleModeEnabled = savedShuffle
        fresh.skipSilenceEnabled = savedSkipSilence
        fresh.setPlaybackParameters(PlaybackParameters(savedSpeed, 1.0f))

        if (savedItems.isNotEmpty()) {
            fresh.setMediaItems(savedItems, savedIndex.coerceAtMost(savedItems.lastIndex), savedPosition)
            fresh.playWhenReady = savedPlayWhenReady
            fresh.prepare()
        }

        // Rebind MediaSession to the fresh player BEFORE releasing the old instance.
        onPlayerReplaced?.invoke(fresh)
        existing?.release()
        return fresh
    }

    fun release() {
        _player?.release()
        _player = null
    }

    private fun createPlayer(
        decoderMode: DecoderMode,
        enableFloatOutput: Boolean,
    ): ExoPlayer {
        val renderersFactory = AetherRenderersFactory(
            context = context,
            decoderMode = decoderMode,
            enableFloatPcmOutput = enableFloatOutput,
            audioProcessors = arrayOf(replayGainProcessor),
        )
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
    }
}
