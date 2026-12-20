package com.aether.player.core.playerapi

import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ExternalSubtitleAttachment
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.SleepTimerState
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

enum class EngineId {
    MEDIA3,
    MPV,
    CUSTOM,
}

enum class EnginePriority(val weight: Int) {
    UNSUPPORTED(0),
    FALLBACK(10),
    STANDARD(50),
    PREFERRED(100),
}

/**
 * Platform-neutral marker for a video rendering surface (e.g., SurfaceView / TextureView wrapper).
 * Concrete Android engine implementations cast to their own platform handle.
 */
interface VideoSurfaceHandle

/**
 * SPI #1: Pluggable playback engine contract.
 * UI and feature modules must NEVER depend on ExoPlayer or libmpv directly.
 */
interface MediaEngine {
    val engineId: EngineId
    val displayName: String
    val playbackState: StateFlow<PlaybackState>

    fun supports(media: PlayableMedia): EnginePriority

    suspend fun loadQueue(
        items: List<PlayableMedia>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    )

    fun play()
    fun pause()
    fun togglePlayPause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun skipToNext()
    fun skipToPrevious()
    fun skipToQueueIndex(index: Int)

    fun playNext(media: PlayableMedia)
    fun addToQueue(media: PlayableMedia)
    fun removeFromQueue(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)
    fun clearQueue()

    fun setPlaybackSpeed(speed: Float)
    fun setRepeatMode(mode: RepeatMode)
    fun setShuffleEnabled(enabled: Boolean)
    fun applyDspConfig(config: AudioDspConfig)
    fun setVolume(volume: Float)

    fun selectTrack(trackId: String)
    fun disableSubtitleTrack()
    fun attachExternalSubtitle(subtitle: ExternalSubtitleAttachment)
    fun setSubtitleStyle(style: SubtitleStyle)
    fun setDecoderMode(mode: DecoderMode)
    fun setAspectRatio(ratio: VideoAspectRatio)
    fun setVolumeBoostPercent(percent: Int)
    fun setBackgroundAudioEnabled(enabled: Boolean)
    fun setAbLoopPointA(positionMs: Long?)
    fun setAbLoopPointB(positionMs: Long?)
    fun clearAbLoop()
    fun setAudioDelayMs(delayMs: Long)
    fun setSubtitleDelayMs(delayMs: Long)

    fun attachVideoSurface(handle: VideoSurfaceHandle)
    fun detachVideoSurface()
    fun release()
}

/**
 * High-level playback facade consumed by ViewModels & UI layers.
 */
interface PlaybackController {
    val playbackState: StateFlow<PlaybackState>
    val activeEngineId: StateFlow<EngineId?>
    val sleepTimerState: StateFlow<SleepTimerState>

    suspend fun playMedia(
        media: PlayableMedia,
        startPositionMs: Long = 0L,
        preferredDecoder: DecoderMode = DecoderMode.AUTO,
    )

    suspend fun playQueue(
        items: List<PlayableMedia>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        preferredDecoder: DecoderMode = DecoderMode.AUTO,
    )

    fun play()
    fun pause()
    fun togglePlayPause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun skipToNext()
    fun skipToPrevious()
    fun skipToQueueIndex(index: Int)
    fun playNext(media: PlayableMedia)
    fun addToQueue(media: PlayableMedia)
    fun removeFromQueue(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)
    fun clearQueue()
    fun startSleepTimer(durationMs: Long)
    fun startSleepTimerEndOfTrack()
    fun cancelSleepTimer()
    fun setPlaybackSpeed(speed: Float)
    fun setRepeatMode(mode: RepeatMode)
    fun setShuffleEnabled(enabled: Boolean)
    fun applyDspConfig(config: AudioDspConfig)
    fun selectTrack(trackId: String)
    fun disableSubtitleTrack()
    fun attachExternalSubtitle(subtitle: ExternalSubtitleAttachment)
    fun setSubtitleStyle(style: SubtitleStyle)
    fun setDecoderMode(mode: DecoderMode)
    fun setAspectRatio(ratio: VideoAspectRatio)
    fun setVolumeBoostPercent(percent: Int)
    fun setBackgroundAudioEnabled(enabled: Boolean)
    fun setAbLoopPointA(positionMs: Long?)
    fun setAbLoopPointB(positionMs: Long?)
    fun clearAbLoop()
    fun setAudioDelayMs(delayMs: Long)
    fun setSubtitleDelayMs(delayMs: Long)
    fun attachVideoSurface(handle: VideoSurfaceHandle)
    fun detachVideoSurface()
}

/**
 * Selects the best registered [MediaEngine] for a target media item & user decoder preference.
 */
class MediaEngineRouter @Inject constructor(
    private val engines: Set<@JvmSuppressWildcards MediaEngine>,
) {
    fun selectEngine(
        media: PlayableMedia,
        preferredDecoder: DecoderMode = DecoderMode.AUTO,
    ): MediaEngine? {
        if (engines.isEmpty()) return null

        if (preferredDecoder == DecoderMode.MPV) {
            val mpv = engines.firstOrNull {
                it.engineId == EngineId.MPV && it.supports(media) != EnginePriority.UNSUPPORTED
            }
            if (mpv != null) return mpv
        }

        return engines
            .map { it to it.supports(media) }
            .filter { (_, priority) -> priority != EnginePriority.UNSUPPORTED }
            .maxByOrNull { (_, priority) -> priority.weight }
            ?.first
    }
}
