package com.aether.player.core.database.mapper

import com.aether.player.core.database.dao.PlaylistWithCountRow
import com.aether.player.core.database.entity.AudioTrackEntity
import com.aether.player.core.database.entity.EqPresetEntity
import com.aether.player.core.database.entity.MediaSourceEntity
import com.aether.player.core.database.entity.PlaybackHistoryEntity
import com.aether.player.core.database.entity.VideoItemEntity
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.EqualizerPreset
import com.aether.player.core.model.HdrType
import com.aether.player.core.model.MediaSourceConfig
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlaybackHistoryEntry
import com.aether.player.core.model.Playlist
import com.aether.player.core.model.VideoItem
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

fun AudioTrackEntity.toModel(): AudioTrack = AudioTrack(
    id = id,
    uri = uri,
    filePath = filePath,
    folderPath = folderPath,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    genre = genre,
    trackNumber = trackNumber,
    year = year,
    durationMs = durationMs,
    mimeType = mimeType,
    codec = codec,
    sampleRateHz = sampleRateHz,
    bitDepth = bitDepth,
    bitrateKbps = bitrateKbps,
    channels = channels,
    isLossless = isLossless,
    isHiRes = isHiRes,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    cueStartMs = cueStartMs,
    cueEndMs = cueEndMs,
    dateAddedSec = dateAddedSec,
    lastModifiedSec = lastModifiedSec,
    isFavorite = isFavorite,
)

fun AudioTrack.toEntity(): AudioTrackEntity = AudioTrackEntity(
    id = id,
    uri = uri,
    filePath = filePath,
    folderPath = folderPath,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    genre = genre,
    trackNumber = trackNumber,
    year = year,
    durationMs = durationMs,
    mimeType = mimeType,
    codec = codec,
    sampleRateHz = sampleRateHz,
    bitDepth = bitDepth,
    bitrateKbps = bitrateKbps,
    channels = channels,
    isLossless = isLossless,
    isHiRes = isHiRes,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    cueStartMs = cueStartMs,
    cueEndMs = cueEndMs,
    dateAddedSec = dateAddedSec,
    lastModifiedSec = lastModifiedSec,
    isFavorite = isFavorite,
)

fun VideoItemEntity.toModel(): VideoItem = VideoItem(
    id = id,
    uri = uri,
    filePath = filePath,
    folderPath = folderPath,
    title = title,
    durationMs = durationMs,
    width = width,
    height = height,
    frameRate = frameRate,
    videoCodec = videoCodec,
    audioCodec = audioCodec,
    hdrType = runCatching { HdrType.valueOf(hdrType) }.getOrDefault(HdrType.SDR),
    fileSizeBytes = fileSizeBytes,
    lastPositionMs = lastPositionMs,
    isWatched = isWatched,
    lastPlayedAtMs = lastPlayedAtMs,
    isHidden = isHidden,
    dateAddedSec = dateAddedSec,
    lastModifiedSec = lastModifiedSec,
)

fun VideoItem.toEntity(): VideoItemEntity = VideoItemEntity(
    id = id,
    uri = uri,
    filePath = filePath,
    folderPath = folderPath,
    title = title,
    durationMs = durationMs,
    width = width,
    height = height,
    frameRate = frameRate,
    videoCodec = videoCodec,
    audioCodec = audioCodec,
    hdrType = hdrType.name,
    fileSizeBytes = fileSizeBytes,
    lastPositionMs = lastPositionMs,
    isWatched = isWatched,
    lastPlayedAtMs = lastPlayedAtMs,
    isHidden = isHidden,
    dateAddedSec = dateAddedSec,
    lastModifiedSec = lastModifiedSec,
)

fun PlaylistWithCountRow.toModel(): Playlist = Playlist(
    id = id,
    name = name,
    trackCount = trackCount,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

fun PlaybackHistoryEntity.toModel(): PlaybackHistoryEntry = PlaybackHistoryEntry(
    id = id,
    mediaId = mediaId,
    mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.AUDIO),
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs,
)

fun EqPresetEntity.toModel(): EqualizerPreset = EqualizerPreset(
    id = id,
    name = name,
    bandGainsDb = runCatching { Json.decodeFromString<List<Float>>(bandGainsJson) }.getOrDefault(emptyList()),
    preampDb = preampDb,
    isBuiltIn = isBuiltIn,
)

fun EqualizerPreset.toEntity(): EqPresetEntity = EqPresetEntity(
    id = id,
    name = name,
    bandGainsJson = Json.encodeToString(bandGainsDb),
    preampDb = preampDb,
    isBuiltIn = isBuiltIn,
)

fun MediaSourceEntity.toModel(): MediaSourceConfig = MediaSourceConfig(
    id = id,
    name = name,
    type = runCatching { MediaSourceType.valueOf(sourceType) }.getOrDefault(MediaSourceType.LOCAL_STORAGE),
    rootUri = rootUri,
    isEnabled = isEnabled,
    isExcluded = isExcluded,
)

fun MediaSourceConfig.toEntity(): MediaSourceEntity = MediaSourceEntity(
    id = id,
    name = name,
    sourceType = type.name,
    rootUri = rootUri,
    isEnabled = isEnabled,
    isExcluded = isExcluded,
)
