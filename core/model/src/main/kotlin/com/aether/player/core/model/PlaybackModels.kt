package com.aether.player.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
}

@Serializable
enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

@Serializable
enum class DecoderMode {
    AUTO,
    HARDWARE,
    SOFTWARE,
    MPV,
}

@Serializable
enum class VideoAspectRatio {
    FIT,
    FILL,
    STRETCH,
    RATIO_16_9,
    RATIO_4_3,
    RATIO_21_9,
}

@Serializable
enum class TrackType {
    AUDIO,
    SUBTITLE,
    VIDEO,
}

@Serializable
data class MediaTrackInfo(
    val id: String,
    val index: Int,
    val type: TrackType,
    val language: String = "",
    val label: String = "",
    val codec: String = "",
    val channels: Int = 0,
    val sampleRateHz: Int = 0,
    val isSelected: Boolean = false,
)

@Serializable
enum class AudioOutputMode {
    STANDARD,
    FLOAT_PCM,
    OFFLOAD,
    BIT_PERFECT_USB,
}

@Serializable
data class AudioSignalPath(
    val sourceCodec: String = "",
    val sourceSampleRateHz: Int = 0,
    val sourceBitDepth: Int = 0,
    val sourceBitrateKbps: Int = 0,
    val sourceChannels: Int = 0,
    val engineName: String = "",
    val decoderName: String = "",
    val pureDirectActive: Boolean = false,
    val activeDspStages: List<String> = emptyList(),
    val outputDeviceName: String = "",
    val outputMode: AudioOutputMode = AudioOutputMode.STANDARD,
    val outputSampleRateHz: Int = 0,
)

@Serializable
data class VideoChapter(
    val index: Int,
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long? = null,
)

@Serializable
data class AbLoopState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null,
) {
    val isActive: Boolean
        get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs
}

@Serializable
enum class VideoSortOption(val label: String) {
    DATE_ADDED("按添加时间"),
    TITLE("按名称"),
    DURATION("按时长"),
    SIZE("按文件大小"),
    RESOLUTION("按分辨率"),
}

@Serializable
enum class VideoViewMode(val label: String) {
    FOLDERS("文件夹"),
    LIST("列表"),
    GRID("网格"),
}

@Serializable
enum class VideoOrientationMode(val label: String) {
    AUTO("自动旋转"),
    LANDSCAPE("横屏锁定"),
    PORTRAIT("竖屏锁定"),
    REVERSE_LANDSCAPE("反向横屏"),
}

@Serializable
data class ExternalSubtitleAttachment(
    val uri: String,
    val label: String,
    val mimeType: String,
    val language: String = "",
)

@Serializable
data class PlaybackState(
    val currentMedia: PlayableMedia? = null,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val queue: List<PlayableMedia> = emptyList(),
    val currentQueueIndex: Int = -1,
    val tracks: List<MediaTrackInfo> = emptyList(),
    val chapters: List<VideoChapter> = emptyList(),
    val abLoop: AbLoopState = AbLoopState(),
    val signalPath: AudioSignalPath? = null,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val activeDecoderFallbackNotice: String? = null,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
    val volumeBoostPercent: Int = 100,
    val backgroundAudioEnabled: Boolean = false,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val attachedExternalSubtitles: List<ExternalSubtitleAttachment> = emptyList(),
    val errorMessage: String? = null,
) {
    val isPlaying: Boolean get() = status == PlaybackStatus.PLAYING
    val hasMedia: Boolean get() = currentMedia != null
}
