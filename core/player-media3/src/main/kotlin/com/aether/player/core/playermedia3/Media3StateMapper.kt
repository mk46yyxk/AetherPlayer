package com.aether.player.core.playermedia3

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.aether.player.core.model.AudioOutputMode
import com.aether.player.core.model.AudioSignalPath
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.MediaTrackInfo
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackStatus
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.TrackType
import com.aether.player.core.playerapi.AudioOutputState
import kotlin.math.abs

object Media3StateMapper {

    fun mapPlaybackStatus(
        exoPlaybackState: Int,
        playWhenReady: Boolean,
        hasError: Boolean,
    ): PlaybackStatus = when {
        hasError -> PlaybackStatus.ERROR
        exoPlaybackState == Player.STATE_IDLE -> PlaybackStatus.IDLE
        exoPlaybackState == Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
        exoPlaybackState == Player.STATE_ENDED -> PlaybackStatus.ENDED
        exoPlaybackState == Player.STATE_READY && playWhenReady -> PlaybackStatus.PLAYING
        exoPlaybackState == Player.STATE_READY -> PlaybackStatus.PAUSED
        else -> PlaybackStatus.IDLE
    }

    fun toExoRepeatMode(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    fun fromExoRepeatMode(exoMode: Int): RepeatMode = when (exoMode) {
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }

    /**
     * Media3's DefaultAudioSink disables SonicAudioProcessor time-stretching whenever float PCM
     * output is active on high-resolution or float streams (including NextLib FFmpeg decoded audio).
     * Keep 32-bit Float PCM enabled for 1.0x audiophile audio playback, and route non-1.0x speed
     * (and video playback for instant glitch-free long-press 2x speed) through SonicAudioProcessor.
     */
    fun shouldUseFloatOutputForPlayback(
        floatOutputPreference: Boolean,
        playbackSpeed: Float,
        mediaType: MediaType?,
    ): Boolean {
        if (!floatOutputPreference) return false
        if (mediaType == MediaType.VIDEO) return false
        return abs(playbackSpeed - 1.0f) < 0.01f
    }

    fun toMediaItem(media: PlayableMedia): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(media.title)

        when (media) {
            is PlayableMedia.Audio -> {
                val track = media.track
                metadataBuilder
                    .setArtist(track.artist.ifBlank { null })
                    .setAlbumTitle(track.album.ifBlank { null })
                    .setGenre(track.genre.ifBlank { null })
                val albumId = track.albumId
                if (albumId != null && albumId > 0L) {
                    metadataBuilder.setArtworkUri(
                        Uri.parse("content://media/external/audio/albumart/$albumId"),
                    )
                }
            }
            is PlayableMedia.Video -> {
                metadataBuilder.setArtist(media.item.resolutionBadge.ifBlank { null })
            }
            is PlayableMedia.External -> Unit
        }

        val builder = MediaItem.Builder()
            .setMediaId(media.id)
            .setUri(media.uri)
            .setMediaMetadata(metadataBuilder.build())

        val audioTrack = (media as? PlayableMedia.Audio)?.track
        val cueStartMs = audioTrack?.cueStartMs
        if (cueStartMs != null) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(cueStartMs.coerceAtLeast(0L))
            audioTrack.cueEndMs?.let { endMs ->
                if (endMs > cueStartMs) {
                    clipBuilder.setEndPositionMs(endMs)
                }
            }
            builder.setClippingConfiguration(clipBuilder.build())
        }

        return builder.build()
    }

    @OptIn(UnstableApi::class)
    fun mapTracks(tracks: Tracks): List<MediaTrackInfo> {
        val result = mutableListOf<MediaTrackInfo>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            val trackType = when (group.type) {
                C.TRACK_TYPE_AUDIO -> TrackType.AUDIO
                C.TRACK_TYPE_TEXT -> TrackType.SUBTITLE
                C.TRACK_TYPE_VIDEO -> TrackType.VIDEO
                else -> null
            } ?: return@forEachIndexed

            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                val format = group.getTrackFormat(trackIndex)
                result += MediaTrackInfo(
                    id = "$groupIndex:$trackIndex",
                    index = trackIndex,
                    type = trackType,
                    language = format.language.orEmpty(),
                    label = format.label.orEmpty().ifBlank {
                        buildFallbackTrackLabel(trackType, format, trackIndex)
                    },
                    codec = format.sampleMimeType.orEmpty().substringAfter('/'),
                    channels = format.channelCount.coerceAtLeast(0),
                    sampleRateHz = format.sampleRate.coerceAtLeast(0),
                    isSelected = group.isTrackSelected(trackIndex),
                )
            }
        }
        return result
    }

    @OptIn(UnstableApi::class)
    fun buildSignalPath(
        currentMedia: PlayableMedia?,
        audioFormat: Format?,
        decoderMode: DecoderMode,
        pureDirect: Boolean,
        enableFloatOutput: Boolean,
        outputState: AudioOutputState,
        activeDspStages: List<String> = emptyList(),
    ): AudioSignalPath? {
        if (currentMedia == null) return null
        val track = (currentMedia as? PlayableMedia.Audio)?.track

        val codec = audioFormat?.sampleMimeType?.substringAfter('/')?.uppercase()
            ?: track?.codec?.uppercase().orEmpty()
        val sampleRate = when {
            audioFormat != null && audioFormat.sampleRate > 0 -> audioFormat.sampleRate
            track != null && track.sampleRateHz > 0 -> track.sampleRateHz
            else -> 0
        }
        val bitDepth = when {
            audioFormat != null -> pcmEncodingToBitDepth(audioFormat.pcmEncoding)
                .takeIf { it > 0 } ?: (track?.bitDepth ?: 0)
            track != null -> track.bitDepth
            else -> 0
        }
        val bitrateKbps = when {
            audioFormat != null && audioFormat.bitrate > 0 -> audioFormat.bitrate / 1000
            track != null -> track.bitrateKbps
            else -> 0
        }
        val channels = when {
            audioFormat != null && audioFormat.channelCount > 0 -> audioFormat.channelCount
            track != null -> track.channels
            else -> 2
        }

        val decoderLabel = when (decoderMode) {
            DecoderMode.SOFTWARE -> "NextLib FFmpeg (SW)"
            DecoderMode.HARDWARE -> "Android MediaCodec (HW)"
            DecoderMode.AUTO -> "Media3 + NextLib (Auto)"
            DecoderMode.MPV -> "MPV Engine"
        }

        val resolvedOutputMode = when {
            outputState.activeMode == AudioOutputMode.BIT_PERFECT_USB -> AudioOutputMode.BIT_PERFECT_USB
            enableFloatOutput -> AudioOutputMode.FLOAT_PCM
            else -> outputState.activeMode
        }

        val stages = when {
            pureDirect -> emptyList()
            activeDspStages.isNotEmpty() -> activeDspStages
            else -> listOf("Float Mix Pipeline")
        }

        return AudioSignalPath(
            sourceCodec = codec,
            sourceSampleRateHz = sampleRate,
            sourceBitDepth = bitDepth,
            sourceBitrateKbps = bitrateKbps,
            sourceChannels = channels,
            engineName = "Media3 ExoPlayer 1.8",
            decoderName = decoderLabel,
            pureDirectActive = pureDirect,
            activeDspStages = stages,
            outputDeviceName = outputState.activeDevice?.name ?: "System Output",
            outputMode = resolvedOutputMode,
            outputSampleRateHz = outputState.negotiatedSampleRateHz.takeIf { it > 0 } ?: sampleRate,
        )
    }

    @OptIn(UnstableApi::class)
    fun pcmEncodingToBitDepth(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    private fun buildFallbackTrackLabel(
        type: TrackType,
        format: Format,
        index: Int,
    ): String {
        val lang = format.language?.uppercase().orEmpty()
        val codec = format.sampleMimeType?.substringAfter('/')?.uppercase().orEmpty()
        val prefix = when (type) {
            TrackType.AUDIO -> "音轨 ${index + 1}"
            TrackType.SUBTITLE -> "字幕 ${index + 1}"
            TrackType.VIDEO -> "视频轨 ${index + 1}"
        }
        return listOf(prefix, lang, codec).filter { it.isNotBlank() }.joinToString(" · ")
    }
}
