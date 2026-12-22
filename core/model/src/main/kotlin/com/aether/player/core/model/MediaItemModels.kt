package com.aether.player.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    AUDIO,
    VIDEO,
}

@Serializable
enum class HdrType {
    SDR,
    HDR10,
    HDR10_PLUS,
    HLG,
    DOLBY_VISION,
}

@Serializable
data class AudioTrack(
    val id: String,
    val uri: String,
    val filePath: String,
    val folderPath: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val albumId: Long? = null,
    val genre: String = "",
    val trackNumber: Int = 0,
    val year: Int = 0,
    val durationMs: Long = 0L,
    val mimeType: String = "",
    val codec: String = "",
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val bitrateKbps: Int = 0,
    val channels: Int = 2,
    val isLossless: Boolean = false,
    val isHiRes: Boolean = false,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val cueStartMs: Long? = null,
    val cueEndMs: Long? = null,
    val dateAddedSec: Long = 0L,
    val lastModifiedSec: Long = 0L,
    val isFavorite: Boolean = false,
) {
    val qualityBadge: String
        get() = buildString {
            val upperCodec = codec.uppercase().ifBlank { mimeType.substringAfter('/').uppercase() }
            if (upperCodec.isNotBlank()) append(upperCodec)
            if (bitDepth > 0 && sampleRateHz > 0) {
                if (isNotEmpty()) append(" ")
                val khz = sampleRateHz / 1000.0
                val khzStr = if (khz % 1.0 == 0.0) "${khz.toInt()}kHz" else "${"%.1f".format(khz)}kHz"
                append("${bitDepth}bit/$khzStr")
            } else if (bitrateKbps > 0) {
                if (isNotEmpty()) append(" ")
                append("${bitrateKbps}kbps")
            }
        }

    /**
     * Concise audiophile tier badge for dense song rows and MiniPlayer bars so track titles
     * and artist/album metadata retain generous horizontal breathing room.
     */
    val compactQualityBadge: String
        get() = when {
            isHiRes -> "HR"
            isLossless -> "SQ"
            bitrateKbps >= 256 -> "HQ"
            else -> codec.uppercase().ifBlank { mimeType.substringAfter('/').uppercase() }.take(4)
        }
}

@Serializable
data class VideoItem(
    val id: String,
    val uri: String,
    val filePath: String,
    val folderPath: String,
    val title: String,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val videoCodec: String = "",
    val audioCodec: String = "",
    val hdrType: HdrType = HdrType.SDR,
    val fileSizeBytes: Long = 0L,
    val lastPositionMs: Long = 0L,
    val isWatched: Boolean = false,
    val lastPlayedAtMs: Long = 0L,
    val isHidden: Boolean = false,
    val dateAddedSec: Long = 0L,
    val lastModifiedSec: Long = 0L,
) {
    val resolutionBadge: String
        get() = when {
            width >= 7680 || height >= 4320 -> "8K"
            width >= 3840 || height >= 2160 -> "4K"
            width >= 2560 || height >= 1440 -> "2K"
            width >= 1920 || height >= 1080 -> "1080p"
            width >= 1280 || height >= 720 -> "720p"
            height > 0 -> "${height}p"
            else -> ""
        }

    val watchedFraction: Float
        get() = if (durationMs <= 0L) 0f else (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

@Serializable
sealed interface PlayableMedia {
    val id: String
    val uri: String
    val title: String
    val mediaType: MediaType
    val durationMs: Long

    @Serializable
    data class Audio(val track: AudioTrack) : PlayableMedia {
        override val id: String get() = track.id
        override val uri: String get() = track.uri
        override val title: String get() = track.title
        override val mediaType: MediaType get() = MediaType.AUDIO
        override val durationMs: Long get() = track.durationMs
    }

    @Serializable
    data class Video(val item: VideoItem) : PlayableMedia {
        override val id: String get() = item.id
        override val uri: String get() = item.uri
        override val title: String get() = item.title
        override val mediaType: MediaType get() = MediaType.VIDEO
        override val durationMs: Long get() = item.durationMs
    }

    @Serializable
    data class External(
        override val id: String,
        override val uri: String,
        override val title: String,
        override val mediaType: MediaType,
        val mimeType: String? = null,
        override val durationMs: Long = 0L,
    ) : PlayableMedia
}

@Serializable
data class Playlist(
    val id: Long = 0L,
    val name: String,
    val trackCount: Int = 0,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class PlaybackHistoryEntry(
    val id: Long = 0L,
    val mediaId: String,
    val mediaType: MediaType,
    val playCount: Int = 1,
    val lastPlayedAtMs: Long = 0L,
)
