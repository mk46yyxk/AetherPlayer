package com.aether.player.core.playermpv

import android.content.Context
import android.net.Uri
import android.view.SurfaceHolder
import com.aether.player.core.model.AbLoopState
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.AudioOutputMode
import com.aether.player.core.model.AudioSignalPath
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ExternalSubtitleAttachment
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.PlaybackStatus
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.playerapi.EngineId
import com.aether.player.core.playerapi.EnginePriority
import com.aether.player.core.playerapi.MediaEngine
import com.aether.player.core.playerapi.VideoSurfaceHandle
import com.aether.player.core.playermpv.ui.MpvSurfaceHandle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SPI #1 Drop-in Pluggable Engine backed by libmpv (FFmpeg + libass).
 * Automatically handles DSD (.dsf/.dff), APE, WavPack, RMVB, WMV, and Hi10P anime,
 * or acts as the full player engine when the user selects DecoderMode.MPV.
 */
@Singleton
class MpvPlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaEngine, MPVLib.EventObserver {

    override val engineId: EngineId = EngineId.MPV
    override val displayName: String = "libmpv Pro Engine (DSD/APE/RMVB)"

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(PlaybackState(decoderMode = DecoderMode.MPV))
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val queueItems = mutableListOf<PlayableMedia>()
    private var currentIndex: Int = -1
    private var isInitialized: Boolean = false
    private var isSurfaceAttached: Boolean = false
    private var activeSurfaceHandle: MpvSurfaceHandle? = null
    private var currentAudioCodec: String = ""
    private var currentSampleRateHz: Int = 0
    private var currentChannels: Int = 2

    private val surfaceCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            if (!isInitialized) return
            runCatching {
                MPVLib.attachSurface(holder.surface)
                MPVLib.setOptionString("force-window", "yes")
                MPVLib.setPropertyString("vo", "gpu")
                isSurfaceAttached = true
            }
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (!isInitialized) return
            runCatching {
                MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
            }
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            if (!isInitialized) return
            runCatching {
                MPVLib.setPropertyString("vo", "null")
                MPVLib.setOptionString("force-window", "no")
                MPVLib.detachSurface()
                isSurfaceAttached = false
            }
        }
    }

    override fun supports(media: PlayableMedia): EnginePriority =
        MpvFormatPolicy.evaluatePriority(media)

    override suspend fun loadQueue(
        items: List<PlayableMedia>,
        startIndex: Int,
        startPositionMs: Long,
        autoPlay: Boolean,
    ) = withContext(Dispatchers.Main.immediate) {
        if (items.isEmpty()) return@withContext
        if (!ensureMpvInitialized()) {
            _playbackState.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    errorMessage = "libmpv 原生内核初始化失败",
                )
            }
            return@withContext
        }

        queueItems.clear()
        queueItems.addAll(items)
        currentIndex = startIndex.coerceIn(0, items.lastIndex)
        loadCurrentIndex(startPositionMs = startPositionMs, autoPlay = autoPlay)
    }

    private fun loadCurrentIndex(startPositionMs: Long, autoPlay: Boolean) {
        val media = queueItems.getOrNull(currentIndex) ?: return
        val resolvedPath = resolveMpvPath(media.uri)

        _playbackState.update {
            it.copy(
                currentMedia = media,
                status = PlaybackStatus.BUFFERING,
                positionMs = startPositionMs,
                durationMs = media.durationMs,
                queue = queueItems.toList(),
                currentQueueIndex = currentIndex,
                abLoop = AbLoopState(),
                errorMessage = null,
                signalPath = buildMpvSignalPath(media),
            )
        }

        runCatching {
            if (startPositionMs > 0L) {
                MPVLib.setPropertyString("start", String.format(Locale.US, "%.3f", startPositionMs / 1000.0))
            } else {
                MPVLib.setPropertyString("start", "none")
            }
            MPVLib.command(arrayOf("loadfile", resolvedPath, "replace"))
            MPVLib.setPropertyBoolean("pause", !autoPlay)
        }.onFailure { err ->
            _playbackState.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    errorMessage = err.localizedMessage ?: "libmpv 加载失败",
                )
            }
        }
    }

    private fun resolveMpvPath(uriString: String): String {
        if (uriString.startsWith("content://")) {
            val fd = runCatching {
                context.contentResolver.openFileDescriptor(Uri.parse(uriString), "r")?.detachFd()
            }.getOrNull()
            if (fd != null && fd >= 0) {
                return "fdclose://$fd"
            }
        }
        return uriString.removePrefix("file://")
    }

    override fun play() {
        mainScope.launch {
            if (!isInitialized) return@launch
            runCatching { MPVLib.setPropertyBoolean("pause", false) }
        }
    }

    override fun pause() {
        mainScope.launch {
            if (!isInitialized) return@launch
            runCatching { MPVLib.setPropertyBoolean("pause", true) }
        }
    }

    override fun togglePlayPause() {
        if (_playbackState.value.isPlaying) pause() else play()
    }

    override fun stop() {
        mainScope.launch {
            if (!isInitialized) return@launch
            runCatching { MPVLib.command(arrayOf("stop")) }
            _playbackState.update { it.copy(status = PlaybackStatus.IDLE) }
        }
    }

    override fun seekTo(positionMs: Long) {
        mainScope.launch {
            if (!isInitialized) return@launch
            val sec = (positionMs.coerceAtLeast(0L) / 1000.0)
            runCatching {
                MPVLib.command(arrayOf("seek", String.format(Locale.US, "%.3f", sec), "absolute"))
            }
            _playbackState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }
    }

    override fun seekBy(deltaMs: Long) {
        mainScope.launch {
            if (!isInitialized) return@launch
            val deltaSec = deltaMs / 1000.0
            runCatching {
                MPVLib.command(arrayOf("seek", String.format(Locale.US, "%.3f", deltaSec), "relative"))
            }
        }
    }

    override fun skipToNext() {
        mainScope.launch {
            if (queueItems.isEmpty()) return@launch
            val next = currentIndex + 1
            if (next in queueItems.indices) {
                currentIndex = next
                loadCurrentIndex(0L, autoPlay = true)
            } else if (_playbackState.value.repeatMode == RepeatMode.ALL) {
                currentIndex = 0
                loadCurrentIndex(0L, autoPlay = true)
            }
        }
    }

    override fun skipToPrevious() {
        mainScope.launch {
            if (_playbackState.value.positionMs > 3_000L) {
                seekTo(0L)
            } else if (currentIndex - 1 in queueItems.indices) {
                currentIndex--
                loadCurrentIndex(0L, autoPlay = true)
            } else {
                seekTo(0L)
            }
        }
    }

    override fun skipToQueueIndex(index: Int) {
        mainScope.launch {
            if (index in queueItems.indices) {
                currentIndex = index
                loadCurrentIndex(0L, autoPlay = true)
            }
        }
    }

    override fun playNext(media: PlayableMedia) {
        mainScope.launch {
            if (queueItems.isEmpty()) {
                loadQueue(listOf(media))
                return@launch
            }
            val insertAt = (currentIndex + 1).coerceIn(0, queueItems.size)
            queueItems.add(insertAt, media)
            _playbackState.update { it.copy(queue = queueItems.toList()) }
        }
    }

    override fun addToQueue(media: PlayableMedia) {
        mainScope.launch {
            if (queueItems.isEmpty()) {
                loadQueue(listOf(media))
                return@launch
            }
            queueItems.add(media)
            _playbackState.update { it.copy(queue = queueItems.toList()) }
        }
    }

    override fun removeFromQueue(index: Int) {
        mainScope.launch {
            if (index !in queueItems.indices) return@launch
            queueItems.removeAt(index)
            if (index < currentIndex) currentIndex--
            _playbackState.update { it.copy(queue = queueItems.toList(), currentQueueIndex = currentIndex) }
        }
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        mainScope.launch {
            if (fromIndex !in queueItems.indices || toIndex !in queueItems.indices || fromIndex == toIndex) return@launch
            val item = queueItems.removeAt(fromIndex)
            queueItems.add(toIndex, item)
            _playbackState.update { it.copy(queue = queueItems.toList()) }
        }
    }

    override fun clearQueue() {
        mainScope.launch {
            queueItems.clear()
            currentIndex = -1
            stop()
            _playbackState.update { it.copy(queue = emptyList(), currentQueueIndex = -1, currentMedia = null) }
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        mainScope.launch {
            val clamped = speed.coerceIn(0.25f, 4.0f)
            if (isInitialized) runCatching { MPVLib.setPropertyDouble("speed", clamped.toDouble()) }
            _playbackState.update { it.copy(playbackSpeed = clamped) }
        }
    }

    override fun setRepeatMode(mode: RepeatMode) {
        mainScope.launch {
            if (isInitialized) {
                runCatching {
                    MPVLib.setPropertyString("loop-file", if (mode == RepeatMode.ONE) "inf" else "no")
                }
            }
            _playbackState.update { it.copy(repeatMode = mode) }
        }
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        _playbackState.update { it.copy(shuffleEnabled = enabled) }
    }

    override fun applyDspConfig(config: AudioDspConfig) {
        // libmpv manages its own native audio filter pipeline when active
        _playbackState.update { state ->
            state.copy(signalPath = state.currentMedia?.let { buildMpvSignalPath(it) })
        }
    }

    override fun setVolume(volume: Float) {
        mainScope.launch {
            if (isInitialized) {
                runCatching { MPVLib.setPropertyDouble("volume", (volume.coerceIn(0f, 1f) * 100.0)) }
            }
        }
    }

    override fun selectTrack(trackId: String) {
        mainScope.launch {
            if (!isInitialized) return@launch
            val parts = trackId.split(":")
            if (parts.size != 2) return@launch
            when (parts[0]) {
                "audio" -> runCatching { MPVLib.setPropertyString("aid", parts[1]) }
                "sub" -> runCatching { MPVLib.setPropertyString("sid", parts[1]) }
            }
        }
    }

    override fun disableSubtitleTrack() {
        mainScope.launch {
            if (isInitialized) runCatching { MPVLib.setPropertyString("sid", "no") }
        }
    }

    override fun attachExternalSubtitle(subtitle: ExternalSubtitleAttachment) {
        mainScope.launch {
            if (!isInitialized) return@launch
            val resolved = resolveMpvPath(subtitle.uri)
            runCatching { MPVLib.command(arrayOf("sub-add", resolved, "select")) }
            _playbackState.update {
                it.copy(attachedExternalSubtitles = it.attachedExternalSubtitles + subtitle)
            }
        }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        mainScope.launch {
            if (!isInitialized) return@launch
            runCatching {
                MPVLib.setPropertyDouble("sub-scale", (style.fontSizeSp / 18f).toDouble())
                MPVLib.setPropertyBoolean("sub-bold", style.bold)
            }
        }
    }

    override fun setDecoderMode(mode: DecoderMode) {
        mainScope.launch {
            if (isInitialized) {
                val hwdec = if (mode == DecoderMode.SOFTWARE) "no" else "auto-safe"
                runCatching { MPVLib.setPropertyString("hwdec", hwdec) }
            }
            _playbackState.update { it.copy(decoderMode = mode) }
        }
    }

    override fun setAspectRatio(ratio: VideoAspectRatio) {
        mainScope.launch {
            if (isInitialized) {
                val overrideVal = when (ratio) {
                    VideoAspectRatio.RATIO_16_9 -> "16:9"
                    VideoAspectRatio.RATIO_4_3 -> "4:3"
                    VideoAspectRatio.RATIO_21_9 -> "21:9"
                    else -> "-1"
                }
                runCatching {
                    MPVLib.setPropertyString("video-aspect-override", overrideVal)
                    MPVLib.setPropertyDouble("panscan", if (ratio == VideoAspectRatio.FILL) 1.0 else 0.0)
                }
            }
            _playbackState.update { it.copy(aspectRatio = ratio) }
        }
    }

    override fun setVolumeBoostPercent(percent: Int) {
        mainScope.launch {
            val clamped = percent.coerceIn(100, 200)
            if (isInitialized) {
                runCatching { MPVLib.setPropertyDouble("volume", clamped.toDouble()) }
            }
            _playbackState.update { it.copy(volumeBoostPercent = clamped) }
        }
    }

    override fun setBackgroundAudioEnabled(enabled: Boolean) {
        _playbackState.update { it.copy(backgroundAudioEnabled = enabled) }
    }

    override fun setAbLoopPointA(positionMs: Long?) {
        mainScope.launch {
            if (isInitialized && positionMs != null) {
                runCatching { MPVLib.setPropertyDouble("ab-loop-a", positionMs / 1000.0) }
            }
            _playbackState.update { it.copy(abLoop = it.abLoop.copy(pointAMs = positionMs)) }
        }
    }

    override fun setAbLoopPointB(positionMs: Long?) {
        mainScope.launch {
            if (isInitialized && positionMs != null) {
                runCatching { MPVLib.setPropertyDouble("ab-loop-b", positionMs / 1000.0) }
            }
            _playbackState.update { it.copy(abLoop = it.abLoop.copy(pointBMs = positionMs)) }
        }
    }

    override fun clearAbLoop() {
        mainScope.launch {
            if (isInitialized) {
                runCatching {
                    MPVLib.setPropertyString("ab-loop-a", "no")
                    MPVLib.setPropertyString("ab-loop-b", "no")
                }
            }
            _playbackState.update { it.copy(abLoop = AbLoopState()) }
        }
    }

    override fun setAudioDelayMs(delayMs: Long) {
        mainScope.launch {
            val clamped = delayMs.coerceIn(-2_000L, 2_000L)
            if (isInitialized) runCatching { MPVLib.setPropertyDouble("audio-delay", clamped / 1000.0) }
            _playbackState.update { it.copy(audioDelayMs = clamped) }
        }
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        mainScope.launch {
            val clamped = delayMs.coerceIn(-15_000L, 15_000L)
            if (isInitialized) runCatching { MPVLib.setPropertyDouble("sub-delay", clamped / 1000.0) }
            _playbackState.update { it.copy(subtitleDelayMs = clamped) }
        }
    }

    override fun attachVideoSurface(handle: VideoSurfaceHandle) {
        mainScope.launch {
            val mpvHandle = handle as? MpvSurfaceHandle ?: return@launch
            activeSurfaceHandle?.surfaceView?.holder?.removeCallback(surfaceCallback)
            activeSurfaceHandle = mpvHandle
            mpvHandle.surfaceView.holder.addCallback(surfaceCallback)
            val holder = mpvHandle.surfaceView.holder
            if (holder.surface != null && holder.surface.isValid && isInitialized) {
                runCatching {
                    MPVLib.attachSurface(holder.surface)
                    MPVLib.setPropertyString("vo", "gpu")
                    isSurfaceAttached = true
                }
            }
        }
    }

    override fun detachVideoSurface() {
        mainScope.launch {
            activeSurfaceHandle?.surfaceView?.holder?.removeCallback(surfaceCallback)
            activeSurfaceHandle = null
            if (isInitialized && isSurfaceAttached) {
                runCatching {
                    MPVLib.setPropertyString("vo", "null")
                    MPVLib.detachSurface()
                }
                isSurfaceAttached = false
            }
        }
    }

    override fun release() {
        mainScope.launch {
            detachVideoSurface()
            if (isInitialized) {
                runCatching {
                    MPVLib.removeObserver(this@MpvPlaybackEngine)
                    MPVLib.destroy()
                }
                isInitialized = false
            }
        }
    }

    // ---- MPVLib.EventObserver callbacks ----

    override fun eventProperty(property: String) = Unit

    override fun eventProperty(property: String, value: Long) {
        when (property) {
            "audio-params/samplerate" -> {
                currentSampleRateHz = value.toInt()
                refreshSignalPath()
            }
            "audio-params/channel-count" -> {
                currentChannels = value.toInt().coerceAtLeast(1)
                refreshSignalPath()
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        when (property) {
            "time-pos" -> _playbackState.update { it.copy(positionMs = (value * 1000.0).toLong().coerceAtLeast(0L)) }
            "duration" -> _playbackState.update { it.copy(durationMs = (value * 1000.0).toLong().coerceAtLeast(0L)) }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        when (property) {
            "pause" -> _playbackState.update {
                it.copy(status = if (value) PlaybackStatus.PAUSED else PlaybackStatus.PLAYING)
            }
            "eof-reached" -> {
                if (value) {
                    if (_playbackState.value.repeatMode == RepeatMode.ONE) {
                        seekTo(0L)
                        play()
                    } else if (currentIndex + 1 in queueItems.indices || _playbackState.value.repeatMode == RepeatMode.ALL) {
                        skipToNext()
                    } else {
                        _playbackState.update { it.copy(status = PlaybackStatus.ENDED) }
                    }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: String) {
        if (property == "audio-codec-name") {
            currentAudioCodec = value.uppercase()
            refreshSignalPath()
        }
    }

    override fun event(eventId: Int) = Unit

    private fun ensureMpvInitialized(): Boolean {
        if (isInitialized) return true
        return runCatching {
            MPVLib.create(context)
            MPVLib.setOptionString("vo", "null")
            MPVLib.setOptionString("gpu-context", "android")
            MPVLib.setOptionString("ao", "audiotrack")
            MPVLib.setOptionString("hwdec", "auto-safe")
            MPVLib.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
            MPVLib.setOptionString("keep-open", "yes")
            MPVLib.setOptionString("sub-auto", "fuzzy")
            MPVLib.setOptionString("volume-max", "200")
            MPVLib.setOptionString("demuxer-max-bytes", "67108864")
            MPVLib.init()

            MPVLib.addObserver(this)
            MPVLib.observeProperty("time-pos", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("duration", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("pause", MPVLib.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("eof-reached", MPVLib.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("audio-codec-name", MPVLib.MPV_FORMAT_STRING)
            MPVLib.observeProperty("audio-params/samplerate", MPVLib.MPV_FORMAT_INT64)
            MPVLib.observeProperty("audio-params/channel-count", MPVLib.MPV_FORMAT_INT64)

            isInitialized = true
            true
        }.getOrDefault(false)
    }

    private fun refreshSignalPath() {
        val current = _playbackState.value.currentMedia ?: return
        _playbackState.update { it.copy(signalPath = buildMpvSignalPath(current)) }
    }

    private fun buildMpvSignalPath(media: PlayableMedia): AudioSignalPath {
        val track = (media as? PlayableMedia.Audio)?.track
        return AudioSignalPath(
            sourceCodec = currentAudioCodec.ifBlank { track?.codec.orEmpty().uppercase() },
            sourceSampleRateHz = currentSampleRateHz.takeIf { it > 0 } ?: (track?.sampleRateHz ?: 0),
            sourceBitDepth = track?.bitDepth ?: 0,
            sourceBitrateKbps = track?.bitrateKbps ?: 0,
            sourceChannels = currentChannels,
            engineName = "libmpv Pro Engine",
            decoderName = "FFmpeg + libass (MPV)",
            pureDirectActive = false,
            activeDspStages = listOf("MPV Native Audio Pipeline"),
            outputDeviceName = "Android AudioTrack",
            outputMode = AudioOutputMode.FLOAT_PCM,
            outputSampleRateHz = currentSampleRateHz.takeIf { it > 0 } ?: (track?.sampleRateHz ?: 0),
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MpvPlayerModule {

    @Binds
    @IntoSet
    abstract fun bindMpvEngine(engine: MpvPlaybackEngine): MediaEngine
}
