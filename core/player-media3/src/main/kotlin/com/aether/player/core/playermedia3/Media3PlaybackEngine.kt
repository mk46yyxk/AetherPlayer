package com.aether.player.core.playermedia3

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.id3.ChapterFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.repository.DspRepository
import com.aether.player.core.model.AbLoopState
import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.EqualizerPreset
import com.aether.player.core.model.ExternalSubtitleAttachment
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.ReplayGainMode
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.model.VideoChapter
import com.aether.player.core.playerapi.AudioDspEffect
import com.aether.player.core.playerapi.AudioOutputRouter
import com.aether.player.core.playerapi.AudioOutputState
import com.aether.player.core.playerapi.EngineId
import com.aether.player.core.playerapi.EnginePriority
import com.aether.player.core.playerapi.MediaEngine
import com.aether.player.core.playerapi.SubtitleAggregator
import com.aether.player.core.playerapi.VideoSurfaceHandle
import com.aether.player.core.playermedia3.dsp.DynamicsProcessingEqEffect
import com.aether.player.core.playermedia3.service.AetherMediaSessionService
import com.aether.player.core.playermedia3.ui.Media3SurfaceHandle
import com.aether.player.core.playermedia3.ui.applySubtitleStyleToPlayerView
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
@OptIn(UnstableApi::class)
class Media3PlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerHolder: Media3PlayerHolder,
    private val audioOutputRouter: AudioOutputRouter,
    private val preferencesDataSource: UserPreferencesDataSource,
    private val dspRepository: DspRepository,
    private val eqEffect: DynamicsProcessingEqEffect,
    private val dspEffects: Set<@JvmSuppressWildcards AudioDspEffect>,
    private val subtitleAggregator: SubtitleAggregator,
    private val subtitleCacheHelper: SubtitleCacheHelper,
) : MediaEngine {

    override val engineId: EngineId = EngineId.MEDIA3
    override val displayName: String = "Media3 + NextLib"

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val queueItems = mutableListOf<PlayableMedia>()
    private val attachedExternalSubs = mutableListOf<ExternalSubtitleAttachment>()
    private val discoveredChapters = mutableListOf<VideoChapter>()

    private var activeSurfaceHandle: Media3SurfaceHandle? = null
    private var currentPrefs: AppPreferences = AppPreferences()
    private var currentDspConfig: AudioDspConfig = AudioDspConfig()
    private var currentPreset: EqualizerPreset? = null
    private var currentOutputState: AudioOutputState = AudioOutputState()
    private var currentSubtitleStyle: SubtitleStyle = SubtitleStyle()
    private var positionTickerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var boundPlayer: ExoPlayer? = null
    private var hasAutoFallenBackToSoftware: Boolean = false
    private var desiredPlaybackSpeed: Float = 1.0f

    var onTrackBoundaryReached: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                onTrackBoundaryReached?.invoke()
            }
            syncStateFromPlayer()
            updatePositionTicker()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            syncStateFromPlayer()
            updatePositionTicker()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachDspToSession(audioSessionId)
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                onTrackBoundaryReached?.invoke()
                triggerCrossfadeFadeInIfEnabled()
            }
            hasAutoFallenBackToSoftware = false
            discoveredChapters.clear()
            _playbackState.update {
                it.copy(
                    abLoop = AbLoopState(),
                    chapters = emptyList(),
                    activeDecoderFallbackNotice = null,
                )
            }
            applyDspForCurrentTrack()
            negotiateAudioForCurrentTrack()
            syncStateFromPlayer()
        }

        override fun onMetadata(metadata: Metadata) {
            var added = false
            for (i in 0 until metadata.length()) {
                val entry = metadata.get(i)
                if (entry is ChapterFrame) {
                    var title = entry.chapterId
                    for (subIdx in 0 until entry.subFrameCount) {
                        val sub = entry.getSubFrame(subIdx)
                        if (sub is TextInformationFrame && sub.values.isNotEmpty()) {
                            title = sub.values.first()
                            break
                        }
                    }
                    if (discoveredChapters.none { it.startTimeMs == entry.startTimeMs.toLong() }) {
                        discoveredChapters += VideoChapter(
                            index = discoveredChapters.size + 1,
                            title = title.ifBlank { "章节 ${discoveredChapters.size + 1}" },
                            startTimeMs = entry.startTimeMs.toLong().coerceAtLeast(0L),
                            endTimeMs = entry.endTimeMs.toLong().takeIf { it > 0L },
                        )
                        added = true
                    }
                }
            }
            if (added) {
                discoveredChapters.sortBy { it.startTimeMs }
                _playbackState.update { it.copy(chapters = discoveredChapters.toList()) }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            negotiateAudioForCurrentTrack()
            syncStateFromPlayer()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            syncStateFromPlayer()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncStateFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncStateFromPlayer()
        }

        override fun onPlayerError(error: PlaybackException) {
            val isDecoderFailure = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES

            val currentMode = _playbackState.value.decoderMode
            if (isDecoderFailure && !hasAutoFallenBackToSoftware && currentMode != DecoderMode.SOFTWARE) {
                hasAutoFallenBackToSoftware = true
                _playbackState.update {
                    it.copy(
                        decoderMode = DecoderMode.SOFTWARE,
                        activeDecoderFallbackNotice = "硬解异常，已自动回退至 FFmpeg 软解",
                        errorMessage = null,
                    )
                }
                rebindPlayer(
                    decoderMode = DecoderMode.SOFTWARE,
                    enableFloatOutput = resolveFloatOutputFor(currentActiveMediaType()),
                    overrideSpeed = desiredPlaybackSpeed,
                )
                boundPlayer?.play()
                return
            }

            _playbackState.update {
                it.copy(
                    status = Media3StateMapper.mapPlaybackStatus(
                        exoPlaybackState = Player.STATE_IDLE,
                        playWhenReady = false,
                        hasError = true,
                    ),
                    errorMessage = error.localizedMessage ?: error.errorCodeName,
                )
            }
            updatePositionTicker()
        }
    }

    init {
        mainScope.launch {
            preferencesDataSource.preferences.collect { prefs ->
                currentPrefs = prefs
                currentSubtitleStyle = prefs.subtitleStyle
                activeSurfaceHandle?.let { applySubtitleStyleToPlayerView(it.playerView, currentSubtitleStyle) }
                _playbackState.update {
                    it.copy(
                        decoderMode = prefs.decoderMode,
                        aspectRatio = prefs.defaultVideoAspectRatio,
                    )
                }
                val targetFloat = resolveFloatOutputFor(currentActiveMediaType())
                val targetDecoder = prefs.decoderMode.takeIf { it != DecoderMode.MPV } ?: playerHolder.activeDecoderMode
                val needsRebuild = targetFloat != playerHolder.isFloatOutputEnabled ||
                    targetDecoder != playerHolder.activeDecoderMode
                if (needsRebuild && boundPlayer != null) {
                    rebindPlayer(targetDecoder, targetFloat, overrideSpeed = desiredPlaybackSpeed)
                }
                negotiateAudioForCurrentTrack()
                syncStateFromPlayer()
            }
        }

        mainScope.launch {
            combine(
                dspRepository.observeDspConfig(),
                dspRepository.observeEqPresets(),
            ) { config, presets ->
                val activePreset = presets.firstOrNull { it.id == config.activePresetId }
                    ?: presets.firstOrNull()
                config to activePreset
            }.collect { (config, preset) ->
                currentDspConfig = config
                currentPreset = preset
                if (preset != null) {
                    eqEffect.updateBandGains(preset.bandGainsDb, preset.preampDb)
                }
                applyDspForCurrentTrack()
                syncStateFromPlayer()
            }
        }

        mainScope.launch {
            audioOutputRouter.observeOutputState().collect { outState ->
                currentOutputState = outState
                syncStateFromPlayer()
            }
        }
    }

    override fun supports(media: PlayableMedia): EnginePriority {
        val lower = media.uri.lowercase()
        val isLegacyExotic = lower.endsWith(".dsf") ||
            lower.endsWith(".dff") ||
            lower.endsWith(".rmvb") ||
            lower.endsWith(".rm")
        return if (isLegacyExotic) EnginePriority.FALLBACK else EnginePriority.PREFERRED
    }

    override suspend fun loadQueue(
        items: List<PlayableMedia>,
        startIndex: Int,
        startPositionMs: Long,
        autoPlay: Boolean,
    ) = withContext(Dispatchers.Main.immediate) {
        if (items.isEmpty()) return@withContext
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        val firstMedia = items[safeIndex]
        val targetFloat = resolveFloatOutputFor(firstMedia.mediaType)
        val player = if (boundPlayer != null && playerHolder.isFloatOutputEnabled != targetFloat) {
            rebindPlayer(
                decoderMode = effectiveDecoderMode(),
                enableFloatOutput = targetFloat,
                overrideSpeed = desiredPlaybackSpeed,
            )
            ensurePlayer(targetFloat)
        } else {
            ensurePlayer(targetFloat)
        }

        hasAutoFallenBackToSoftware = false
        queueItems.clear()
        queueItems.addAll(items)
        attachedExternalSubs.clear()
        discoveredChapters.clear()
        _playbackState.update {
            it.copy(
                abLoop = AbLoopState(),
                chapters = emptyList(),
                subtitleDelayMs = 0L,
                audioDelayMs = 0L,
                attachedExternalSubtitles = emptyList(),
                activeDecoderFallbackNotice = null,
            )
        }

        // Auto-discover sibling external subtitles via SPI #6 when loading a local video
        val siblingSubConfigs = if (firstMedia is PlayableMedia.Video) {
            val candidates = subtitleAggregator.discoverAll(firstMedia.item)
            candidates.map { c ->
                val attachment = ExternalSubtitleAttachment(
                    uri = c.uri,
                    label = c.label,
                    mimeType = c.mimeType,
                    language = c.language,
                )
                attachedExternalSubs += attachment
                subtitleCacheHelper.buildSubtitleConfiguration(attachment, offsetMs = 0L, selectByDefault = false)
            }
        } else {
            emptyList()
        }

        val mediaItems = items.mapIndexed { idx, media ->
            val base = Media3StateMapper.toMediaItem(media)
            if (idx == safeIndex && siblingSubConfigs.isNotEmpty()) {
                base.buildUpon().setSubtitleConfigurations(siblingSubConfigs).build()
            } else {
                base
            }
        }

        player.setMediaItems(mediaItems, safeIndex, startPositionMs.coerceAtLeast(0L))
        player.setPlaybackParameters(PlaybackParameters(desiredPlaybackSpeed, 1.0f))
        player.prepare()
        player.playWhenReady = autoPlay

        attachDspToSession(player.audioSessionId)
        applyDspForCurrentTrack()
        negotiateAudioForCurrentTrack()
        syncStateFromPlayer()
        updatePositionTicker()
        if (autoPlay) {
            ensureSessionServiceStarted()
        }
    }

    override fun play() {
        mainScope.launch {
            ensurePlayer().play()
            ensureSessionServiceStarted()
        }
    }

    override fun pause() {
        mainScope.launch {
            boundPlayer?.pause()
        }
    }

    override fun togglePlayPause() {
        mainScope.launch {
            val player = ensurePlayer()
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
                ensureSessionServiceStarted()
            }
        }
    }

    override fun stop() {
        mainScope.launch {
            boundPlayer?.stop()
            syncStateFromPlayer()
            updatePositionTicker()
        }
    }

    override fun seekTo(positionMs: Long) {
        mainScope.launch {
            boundPlayer?.seekTo(positionMs.coerceAtLeast(0L))
            syncStateFromPlayer()
        }
    }

    override fun seekBy(deltaMs: Long) {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
            player.seekTo(target)
            syncStateFromPlayer()
        }
    }

    override fun skipToNext() {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
            }
        }
    }

    override fun skipToPrevious() {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            if (player.currentPosition > 3_000L) {
                player.seekTo(0L)
            } else if (player.hasPreviousMediaItem()) {
                player.seekToPreviousMediaItem()
            } else {
                player.seekTo(0L)
            }
        }
    }

    override fun skipToQueueIndex(index: Int) {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            if (index in 0 until player.mediaItemCount) {
                player.seekTo(index, 0L)
                player.play()
                ensureSessionServiceStarted()
            }
        }
    }

    override fun playNext(media: PlayableMedia) {
        mainScope.launch {
            val player = ensurePlayer()
            if (queueItems.isEmpty()) {
                loadQueue(listOf(media), startIndex = 0, autoPlay = true)
                return@launch
            }
            val insertIndex = (player.currentMediaItemIndex + 1).coerceIn(0, queueItems.size)
            queueItems.add(insertIndex, media)
            player.addMediaItem(insertIndex, Media3StateMapper.toMediaItem(media))
            syncStateFromPlayer()
        }
    }

    override fun addToQueue(media: PlayableMedia) {
        mainScope.launch {
            val player = ensurePlayer()
            if (queueItems.isEmpty()) {
                loadQueue(listOf(media), startIndex = 0, autoPlay = true)
                return@launch
            }
            queueItems.add(media)
            player.addMediaItem(Media3StateMapper.toMediaItem(media))
            syncStateFromPlayer()
        }
    }

    override fun removeFromQueue(index: Int) {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            if (index !in queueItems.indices) return@launch
            queueItems.removeAt(index)
            if (index < player.mediaItemCount) {
                player.removeMediaItem(index)
            }
            syncStateFromPlayer()
        }
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            if (fromIndex !in queueItems.indices || toIndex !in queueItems.indices || fromIndex == toIndex) {
                return@launch
            }
            val item = queueItems.removeAt(fromIndex)
            queueItems.add(toIndex, item)
            player.moveMediaItem(fromIndex, toIndex)
            syncStateFromPlayer()
        }
    }

    override fun clearQueue() {
        mainScope.launch {
            queueItems.clear()
            boundPlayer?.clearMediaItems()
            boundPlayer?.stop()
            syncStateFromPlayer()
            updatePositionTicker()
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        mainScope.launch {
            val clamped = speed.coerceIn(0.25f, 4.0f)
            desiredPlaybackSpeed = clamped
            val targetFloat = resolveFloatOutputFor(currentActiveMediaType())
            val player = ensurePlayer(targetFloat)
            if (playerHolder.isFloatOutputEnabled != targetFloat) {
                rebindPlayer(
                    decoderMode = effectiveDecoderMode(),
                    enableFloatOutput = targetFloat,
                    overrideSpeed = clamped,
                )
            } else {
                player.setPlaybackParameters(PlaybackParameters(clamped, 1.0f))
                syncStateFromPlayer()
            }
        }
    }

    override fun setRepeatMode(mode: RepeatMode) {
        mainScope.launch {
            ensurePlayer().repeatMode = Media3StateMapper.toExoRepeatMode(mode)
        }
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        mainScope.launch {
            ensurePlayer().shuffleModeEnabled = enabled
        }
    }

    override fun applyDspConfig(config: AudioDspConfig) {
        mainScope.launch {
            currentDspConfig = config
            if (config.customBandGainsDb.size == 10) {
                eqEffect.updateBandGains(config.customBandGainsDb, config.customPreampDb)
            } else {
                currentPreset?.let { eqEffect.updateBandGains(it.bandGainsDb, it.preampDb) }
            }
            applyDspForCurrentTrack()
            syncStateFromPlayer()
        }
    }

    override fun setVolume(volume: Float) {
        mainScope.launch {
            boundPlayer?.volume = volume.coerceIn(0f, 1f)
        }
    }

    override fun selectTrack(trackId: String) {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            val parts = trackId.split(":")
            if (parts.size != 2) return@launch
            val groupIndex = parts[0].toIntOrNull() ?: return@launch
            val trackIndex = parts[1].toIntOrNull() ?: return@launch
            val groups = player.currentTracks.groups
            if (groupIndex !in groups.indices) return@launch
            val group = groups[groupIndex]

            val builder = player.trackSelectionParameters.buildUpon()
            if (group.type == C.TRACK_TYPE_TEXT) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            }
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex)))
            player.trackSelectionParameters = builder.build()
            syncStateFromPlayer()
        }
    }

    override fun disableSubtitleTrack() {
        mainScope.launch {
            val player = boundPlayer ?: return@launch
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .build()
            syncStateFromPlayer()
        }
    }

    override fun attachExternalSubtitle(subtitle: ExternalSubtitleAttachment) {
        mainScope.launch {
            if (attachedExternalSubs.none { it.uri == subtitle.uri }) {
                attachedExternalSubs += subtitle
            }
            reloadCurrentItemWithExternalSubtitles(selectLatestSubtitle = true)
        }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        mainScope.launch {
            currentSubtitleStyle = style
            activeSurfaceHandle?.let { applySubtitleStyleToPlayerView(it.playerView, style) }
        }
    }

    override fun setDecoderMode(mode: DecoderMode) {
        mainScope.launch {
            hasAutoFallenBackToSoftware = false
            _playbackState.update { it.copy(decoderMode = mode, activeDecoderFallbackNotice = null) }
            rebindPlayer(
                decoderMode = mode,
                enableFloatOutput = resolveFloatOutputFor(currentActiveMediaType()),
                overrideSpeed = desiredPlaybackSpeed,
            )
        }
    }

    override fun setAspectRatio(ratio: VideoAspectRatio) {
        _playbackState.update { it.copy(aspectRatio = ratio) }
    }

    override fun setVolumeBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(100, 200)
        playerHolder.replayGainProcessor.setVolumeBoostPercent(clamped)
        _playbackState.update { it.copy(volumeBoostPercent = clamped) }
    }

    override fun setBackgroundAudioEnabled(enabled: Boolean) {
        _playbackState.update { it.copy(backgroundAudioEnabled = enabled) }
    }

    override fun setAbLoopPointA(positionMs: Long?) {
        _playbackState.update { state ->
            val a = positionMs?.coerceAtLeast(0L)
            val b = state.abLoop.pointBMs?.takeIf { a != null && it > a }
            state.copy(abLoop = AbLoopState(pointAMs = a, pointBMs = b))
        }
    }

    override fun setAbLoopPointB(positionMs: Long?) {
        _playbackState.update { state ->
            val a = state.abLoop.pointAMs ?: 0L
            val b = positionMs?.takeIf { it > a + 500L }
            state.copy(abLoop = AbLoopState(pointAMs = a, pointBMs = b))
        }
    }

    override fun clearAbLoop() {
        _playbackState.update { it.copy(abLoop = AbLoopState()) }
    }

    override fun setAudioDelayMs(delayMs: Long) {
        _playbackState.update { it.copy(audioDelayMs = delayMs.coerceIn(-2_000L, 2_000L)) }
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-15_000L, 15_000L)
        _playbackState.update { it.copy(subtitleDelayMs = clamped) }
        if (attachedExternalSubs.isNotEmpty()) {
            mainScope.launch {
                reloadCurrentItemWithExternalSubtitles(selectLatestSubtitle = false)
            }
        }
    }

    override fun attachVideoSurface(handle: VideoSurfaceHandle) {
        mainScope.launch {
            val media3Handle = handle as? Media3SurfaceHandle ?: return@launch
            activeSurfaceHandle = media3Handle
            media3Handle.playerView.player = ensurePlayer()
            applySubtitleStyleToPlayerView(media3Handle.playerView, currentSubtitleStyle)
        }
    }

    override fun detachVideoSurface() {
        mainScope.launch {
            activeSurfaceHandle?.playerView?.player = null
            activeSurfaceHandle = null
        }
    }

    override fun release() {
        mainScope.launch {
            positionTickerJob?.cancel()
            crossfadeJob?.cancel()
            dspEffects.forEach { it.release() }
            activeSurfaceHandle?.playerView?.player = null
            activeSurfaceHandle = null
            boundPlayer?.removeListener(playerListener)
            boundPlayer = null
            playerHolder.release()
        }
    }

    private suspend fun reloadCurrentItemWithExternalSubtitles(selectLatestSubtitle: Boolean) {
        val player = boundPlayer ?: return
        val idx = player.currentMediaItemIndex
        val currentMedia = queueItems.getOrNull(idx) ?: return
        val savedPosition = player.currentPosition.coerceAtLeast(0L)
        val savedPlayWhenReady = player.playWhenReady
        val offsetMs = _playbackState.value.subtitleDelayMs

        val configs = attachedExternalSubs.mapIndexed { subIdx, sub ->
            subtitleCacheHelper.buildSubtitleConfiguration(
                attachment = sub,
                offsetMs = offsetMs,
                selectByDefault = selectLatestSubtitle && subIdx == attachedExternalSubs.lastIndex,
            )
        }
        val rebuiltItem = Media3StateMapper.toMediaItem(currentMedia)
            .buildUpon()
            .setSubtitleConfigurations(configs)
            .build()

        player.replaceMediaItem(idx, rebuiltItem)
        player.seekTo(idx, savedPosition)
        if (selectLatestSubtitle) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
        player.playWhenReady = savedPlayWhenReady
        _playbackState.update { it.copy(attachedExternalSubtitles = attachedExternalSubs.toList()) }
        syncStateFromPlayer()
    }

    private fun currentActiveMediaType(): MediaType? =
        boundPlayer?.currentMediaItemIndex
            ?.takeIf { it in queueItems.indices }
            ?.let { queueItems[it].mediaType }
            ?: queueItems.firstOrNull()?.mediaType

    private fun effectiveDecoderMode(): DecoderMode =
        _playbackState.value.decoderMode
            .takeIf { it != DecoderMode.MPV }
            ?: currentPrefs.decoderMode.takeIf { it != DecoderMode.MPV }
            ?: DecoderMode.AUTO

    private fun resolveFloatOutputFor(mediaType: MediaType?): Boolean =
        Media3StateMapper.shouldUseFloatOutputForPlayback(
            floatOutputPreference = currentPrefs.enableFloatAudioOutput,
            playbackSpeed = desiredPlaybackSpeed,
            mediaType = mediaType,
        )

    private fun ensurePlayer(preferredFloatOutput: Boolean? = null): ExoPlayer {
        val current = boundPlayer
        if (current != null) return current
        val targetFloat = preferredFloatOutput ?: resolveFloatOutputFor(currentActiveMediaType())
        val targetDecoder = effectiveDecoderMode()
        val fresh = if (playerHolder.isFloatOutputEnabled != targetFloat || playerHolder.activeDecoderMode != targetDecoder) {
            playerHolder.rebuild(targetDecoder, targetFloat, overrideSpeed = desiredPlaybackSpeed)
        } else {
            playerHolder.player
        }
        fresh.addListener(playerListener)
        boundPlayer = fresh
        attachDspToSession(fresh.audioSessionId)
        applyDspForCurrentTrack()
        activeSurfaceHandle?.playerView?.player = fresh
        return fresh
    }

    private fun rebindPlayer(
        decoderMode: DecoderMode,
        enableFloatOutput: Boolean,
        overrideSpeed: Float? = null,
    ) {
        boundPlayer?.removeListener(playerListener)
        val rebuilt = playerHolder.rebuild(decoderMode, enableFloatOutput, overrideSpeed = overrideSpeed)
        rebuilt.addListener(playerListener)
        boundPlayer = rebuilt
        attachDspToSession(rebuilt.audioSessionId)
        applyDspForCurrentTrack()
        activeSurfaceHandle?.playerView?.player = rebuilt
        syncStateFromPlayer()
        updatePositionTicker()
    }

    private fun attachDspToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
        dspEffects.sortedBy { it.priority }.forEach { effect ->
            effect.attachToAudioSession(audioSessionId)
            effect.applyConfig(currentDspConfig)
        }
    }

    private fun applyDspForCurrentTrack() {
        val player = boundPlayer
        val pureDirect = currentPrefs.pureDirectAudio || currentDspConfig.pureDirectEnabled
        val effectiveConfig = currentDspConfig.copy(pureDirectEnabled = pureDirect)

        val currentTrack = player?.currentMediaItemIndex
            ?.takeIf { it in queueItems.indices }
            ?.let { queueItems[it] as? PlayableMedia.Audio }
            ?.track

        val rgDb = if (pureDirect) {
            0f
        } else {
            when (effectiveConfig.replayGainMode) {
                ReplayGainMode.OFF -> 0f
                ReplayGainMode.TRACK -> currentTrack?.replayGainTrackDb ?: currentTrack?.replayGainAlbumDb ?: 0f
                ReplayGainMode.ALBUM -> currentTrack?.replayGainAlbumDb ?: currentTrack?.replayGainTrackDb ?: 0f
            }
        }

        playerHolder.replayGainProcessor.updateParameters(
            pureDirect = pureDirect,
            replayGainDb = rgDb,
            channelBalance = effectiveConfig.channelBalance,
            monoDownmix = effectiveConfig.monoDownmix,
            volumeBoostPercent = _playbackState.value.volumeBoostPercent,
        )

        player?.skipSilenceEnabled = !pureDirect && effectiveConfig.skipSilence

        dspEffects.sortedBy { it.priority }.forEach { effect ->
            if (pureDirect) effect.bypass() else effect.applyConfig(effectiveConfig)
        }
    }

    private fun triggerCrossfadeFadeInIfEnabled() {
        val pureDirect = currentPrefs.pureDirectAudio || currentDspConfig.pureDirectEnabled
        val fadeMs = currentDspConfig.crossfadeMs
        if (pureDirect || fadeMs <= 0) return
        val player = boundPlayer ?: return

        crossfadeJob?.cancel()
        crossfadeJob = mainScope.launch {
            val steps = 16
            val stepDelay = (fadeMs / steps).coerceAtLeast(30).toLong()
            for (i in 1..steps) {
                player.volume = (i.toFloat() / steps.toFloat()).coerceIn(0.05f, 1f)
                delay(stepDelay)
            }
            player.volume = 1f
        }
    }

    private fun buildActiveDspStageLabels(pureDirect: Boolean): List<String> {
        if (pureDirect) return emptyList()
        val stages = mutableListOf<String>()
        val cfg = currentDspConfig
        val currentTrack = boundPlayer?.currentMediaItemIndex
            ?.takeIf { it in queueItems.indices }
            ?.let { queueItems[it] as? PlayableMedia.Audio }
            ?.track

        if (cfg.replayGainMode != ReplayGainMode.OFF) {
            val db = when (cfg.replayGainMode) {
                ReplayGainMode.TRACK -> currentTrack?.replayGainTrackDb ?: currentTrack?.replayGainAlbumDb
                ReplayGainMode.ALBUM -> currentTrack?.replayGainAlbumDb ?: currentTrack?.replayGainTrackDb
                ReplayGainMode.OFF -> null
            }
            val label = if (db != null) {
                String.format(Locale.US, "ReplayGain (%+.1f dB)", db)
            } else {
                "ReplayGain (${cfg.replayGainMode.name})"
            }
            stages += label
        }
        val boost = _playbackState.value.volumeBoostPercent
        if (boost > 100) stages += "Volume Boost ($boost%)"
        if (cfg.eqEnabled) {
            val presetName = currentPreset?.name ?: "10-Band EQ"
            stages += "EQ ($presetName)"
        }
        if (cfg.bassBoostStrength > 0.01f) {
            stages += "Bass Boost (${(cfg.bassBoostStrength * 100).toInt()}%)"
        }
        if (abs(cfg.channelBalance) >= 0.02f) {
            stages += String.format(Locale.US, "Balance (%+.0f%%)", cfg.channelBalance * 100f)
        }
        if (cfg.monoDownmix) stages += "Mono Downmix"
        if (cfg.skipSilence) stages += "Skip Silence"
        if (cfg.crossfadeMs > 0) stages += "Crossfade (${cfg.crossfadeMs / 1000}s)"
        return stages
    }

    private fun ensureSessionServiceStarted() {
        val intent = Intent(context, AetherMediaSessionService::class.java)
        try {
            // Prefer startService() while in foreground so Media3's MediaNotificationManager
            // promotes the service to foreground once the MediaStyle notification is ready,
            // avoiding ForegroundServiceDidNotStartInTimeException races.
            context.startService(intent)
        } catch (_: IllegalStateException) {
            // App is in background (e.g. Glance widget or headset resume): escalate cleanly
            // with the foreground bootstrap extra so onStartCommand satisfies startForeground() immediately.
            runCatching {
                val fgIntent = Intent(context, AetherMediaSessionService::class.java).apply {
                    putExtra(AetherMediaSessionService.EXTRA_STARTED_AS_FOREGROUND, true)
                }
                ContextCompat.startForegroundService(context, fgIntent)
            }
        } catch (_: Throwable) {
            // Gracefully ignore OS-enforced background start restrictions without crashing playback.
        }
    }

    private fun negotiateAudioForCurrentTrack() {
        val player = boundPlayer ?: return
        val index = player.currentMediaItemIndex
        val currentMedia = queueItems.getOrNull(index)
        val audioFormat = player.audioFormat
        val track = (currentMedia as? PlayableMedia.Audio)?.track
        val sampleRate = audioFormat?.sampleRate?.takeIf { it > 0 } ?: (track?.sampleRateHz ?: 0)
        val bitDepth = audioFormat?.let { Media3StateMapper.pcmEncodingToBitDepth(it.pcmEncoding) }
            ?.takeIf { it > 0 } ?: (track?.bitDepth ?: 0)
        val channels = audioFormat?.channelCount?.takeIf { it > 0 } ?: (track?.channels ?: 2)
        val pureDirect = (currentPrefs.pureDirectAudio || currentDspConfig.pureDirectEnabled) &&
            abs(desiredPlaybackSpeed - 1.0f) < 0.01f

        mainScope.launch {
            audioOutputRouter.negotiateOutput(
                sampleRateHz = sampleRate,
                bitDepth = bitDepth,
                channels = channels,
                pureDirect = pureDirect,
                preferBitPerfectUsb = currentPrefs.preferBitPerfectUsb,
            )
        }
    }

    private fun syncStateFromPlayer() {
        val player = boundPlayer ?: return
        val index = player.currentMediaItemIndex.takeIf { it in queueItems.indices } ?: -1
        val currentMedia = queueItems.getOrNull(index)
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: currentMedia?.durationMs
            ?: 0L
        val pureDirect = currentPrefs.pureDirectAudio || currentDspConfig.pureDirectEnabled

        val signalPath = Media3StateMapper.buildSignalPath(
            currentMedia = currentMedia,
            audioFormat = player.audioFormat,
            decoderMode = _playbackState.value.decoderMode,
            pureDirect = pureDirect,
            enableFloatOutput = playerHolder.isFloatOutputEnabled,
            outputState = currentOutputState,
            activeDspStages = buildActiveDspStageLabels(pureDirect),
        )

        _playbackState.update { prev ->
            prev.copy(
                currentMedia = currentMedia,
                status = Media3StateMapper.mapPlaybackStatus(
                    exoPlaybackState = player.playbackState,
                    playWhenReady = player.playWhenReady,
                    hasError = player.playerError != null,
                ),
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                playbackSpeed = player.playbackParameters.speed,
                repeatMode = Media3StateMapper.fromExoRepeatMode(player.repeatMode),
                shuffleEnabled = player.shuffleModeEnabled,
                queue = queueItems.toList(),
                currentQueueIndex = index,
                tracks = Media3StateMapper.mapTracks(player.currentTracks),
                signalPath = signalPath,
                attachedExternalSubtitles = attachedExternalSubs.toList(),
                errorMessage = player.playerError?.localizedMessage,
            )
        }
    }

    private fun updatePositionTicker() {
        val player = boundPlayer
        if (player != null && player.isPlaying) {
            if (positionTickerJob?.isActive == true) return
            positionTickerJob = mainScope.launch {
                while (isActive && boundPlayer?.isPlaying == true) {
                    val activePlayer = boundPlayer ?: break
                    val pos = activePlayer.currentPosition.coerceAtLeast(0L)
                    val ab = _playbackState.value.abLoop
                    val pointA = ab.pointAMs
                    val pointB = ab.pointBMs
                    if (ab.isActive && pointA != null && pointB != null && pos >= pointB) {
                        activePlayer.seekTo(pointA)
                    }
                    _playbackState.update {
                        it.copy(
                            positionMs = activePlayer.currentPosition.coerceAtLeast(0L),
                            bufferedPositionMs = activePlayer.bufferedPosition.coerceAtLeast(0L),
                        )
                    }
                    delay(200L)
                }
            }
        } else {
            positionTickerJob?.cancel()
            positionTickerJob = null
        }
    }
}
