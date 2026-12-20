package com.aether.player.core.playermedia3

import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ExternalSubtitleAttachment
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.SleepTimerState
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.playerapi.EngineId
import com.aether.player.core.playerapi.MediaEngine
import com.aether.player.core.playerapi.MediaEngineRouter
import com.aether.player.core.playerapi.PlaybackController
import com.aether.player.core.playerapi.VideoSurfaceHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified PlaybackController facade coordinating registered [MediaEngine] plugins
 * via [MediaEngineRouter] and managing cross-engine sleep timer fade-out.
 */
@Singleton
class DefaultPlaybackController @Inject constructor(
    private val router: MediaEngineRouter,
) : PlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _activeEngineId = MutableStateFlow<EngineId?>(null)
    override val activeEngineId: StateFlow<EngineId?> = _activeEngineId.asStateFlow()

    private val sleepTimerManager = SleepTimerManager(
        scope = scope,
        onSetVolume = { volume -> activeEngine?.setVolume(volume) },
        onSleepTriggered = { activeEngine?.pause() },
    )
    override val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerManager.state

    private var activeEngine: MediaEngine? = null
    private var stateCollectJob: Job? = null
    private var pendingSurfaceHandle: VideoSurfaceHandle? = null

    override suspend fun playMedia(
        media: PlayableMedia,
        startPositionMs: Long,
        preferredDecoder: DecoderMode,
    ) {
        playQueue(
            items = listOf(media),
            startIndex = 0,
            startPositionMs = startPositionMs,
            preferredDecoder = preferredDecoder,
        )
    }

    override suspend fun playQueue(
        items: List<PlayableMedia>,
        startIndex: Int,
        startPositionMs: Long,
        preferredDecoder: DecoderMode,
    ) {
        if (items.isEmpty()) return
        val firstMedia = items[startIndex.coerceIn(0, items.lastIndex)]
        val chosen = router.selectEngine(firstMedia, preferredDecoder) ?: return
        switchActiveEngineIfNeeded(chosen)
        chosen.loadQueue(
            items = items,
            startIndex = startIndex,
            startPositionMs = startPositionMs,
            autoPlay = true,
        )
    }

    override fun play() { activeEngine?.play() }
    override fun pause() { activeEngine?.pause() }
    override fun togglePlayPause() { activeEngine?.togglePlayPause() }
    override fun stop() { activeEngine?.stop() }
    override fun seekTo(positionMs: Long) { activeEngine?.seekTo(positionMs) }
    override fun seekBy(deltaMs: Long) { activeEngine?.seekBy(deltaMs) }
    override fun skipToNext() { activeEngine?.skipToNext() }
    override fun skipToPrevious() { activeEngine?.skipToPrevious() }
    override fun skipToQueueIndex(index: Int) { activeEngine?.skipToQueueIndex(index) }

    override fun playNext(media: PlayableMedia) {
        val engine = activeEngine ?: router.selectEngine(media)?.also { switchActiveEngineIfNeeded(it) }
        engine?.playNext(media)
    }

    override fun addToQueue(media: PlayableMedia) {
        val engine = activeEngine ?: router.selectEngine(media)?.also { switchActiveEngineIfNeeded(it) }
        engine?.addToQueue(media)
    }

    override fun removeFromQueue(index: Int) { activeEngine?.removeFromQueue(index) }
    override fun moveQueueItem(fromIndex: Int, toIndex: Int) { activeEngine?.moveQueueItem(fromIndex, toIndex) }
    override fun clearQueue() { activeEngine?.clearQueue() }

    override fun startSleepTimer(durationMs: Long) { sleepTimerManager.startCountdown(durationMs) }
    override fun startSleepTimerEndOfTrack() { sleepTimerManager.startEndOfTrack() }
    override fun cancelSleepTimer() { sleepTimerManager.cancel() }

    override fun setPlaybackSpeed(speed: Float) { activeEngine?.setPlaybackSpeed(speed) }
    override fun setRepeatMode(mode: RepeatMode) { activeEngine?.setRepeatMode(mode) }
    override fun setShuffleEnabled(enabled: Boolean) { activeEngine?.setShuffleEnabled(enabled) }
    override fun applyDspConfig(config: AudioDspConfig) { activeEngine?.applyDspConfig(config) }
    override fun selectTrack(trackId: String) { activeEngine?.selectTrack(trackId) }
    override fun disableSubtitleTrack() { activeEngine?.disableSubtitleTrack() }
    override fun attachExternalSubtitle(subtitle: ExternalSubtitleAttachment) { activeEngine?.attachExternalSubtitle(subtitle) }
    override fun setSubtitleStyle(style: SubtitleStyle) { activeEngine?.setSubtitleStyle(style) }
    override fun setDecoderMode(mode: DecoderMode) { activeEngine?.setDecoderMode(mode) }
    override fun setAspectRatio(ratio: VideoAspectRatio) { activeEngine?.setAspectRatio(ratio) }
    override fun setVolumeBoostPercent(percent: Int) { activeEngine?.setVolumeBoostPercent(percent) }
    override fun setBackgroundAudioEnabled(enabled: Boolean) { activeEngine?.setBackgroundAudioEnabled(enabled) }
    override fun setAbLoopPointA(positionMs: Long?) { activeEngine?.setAbLoopPointA(positionMs) }
    override fun setAbLoopPointB(positionMs: Long?) { activeEngine?.setAbLoopPointB(positionMs) }
    override fun clearAbLoop() { activeEngine?.clearAbLoop() }
    override fun setAudioDelayMs(delayMs: Long) { activeEngine?.setAudioDelayMs(delayMs) }
    override fun setSubtitleDelayMs(delayMs: Long) { activeEngine?.setSubtitleDelayMs(delayMs) }

    override fun attachVideoSurface(handle: VideoSurfaceHandle) {
        pendingSurfaceHandle = handle
        activeEngine?.attachVideoSurface(handle)
    }

    override fun detachVideoSurface() {
        pendingSurfaceHandle = null
        activeEngine?.detachVideoSurface()
    }

    private fun switchActiveEngineIfNeeded(target: MediaEngine) {
        if (activeEngine === target) return
        (activeEngine as? Media3PlaybackEngine)?.onTrackBoundaryReached = null
        activeEngine?.pause()
        activeEngine?.detachVideoSurface()
        stateCollectJob?.cancel()

        activeEngine = target
        _activeEngineId.value = target.engineId
        (target as? Media3PlaybackEngine)?.onTrackBoundaryReached = {
            sleepTimerManager.onTrackBoundaryReached()
        }
        pendingSurfaceHandle?.let { target.attachVideoSurface(it) }

        stateCollectJob = scope.launch {
            target.playbackState.collect { state ->
                _playbackState.value = state
            }
        }
    }
}
