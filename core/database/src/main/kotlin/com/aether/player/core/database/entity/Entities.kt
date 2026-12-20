package com.aether.player.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audio_tracks",
    indices = [
        Index(value = ["folderPath"]),
        Index(value = ["album"]),
        Index(value = ["artist"]),
        Index(value = ["isHiRes"]),
        Index(value = ["isFavorite"]),
    ],
)
data class AudioTrackEntity(
    @PrimaryKey val id: String,
    val uri: String,
    val filePath: String,
    val folderPath: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long?,
    val genre: String,
    val trackNumber: Int,
    val year: Int,
    val durationMs: Long,
    val mimeType: String,
    val codec: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val channels: Int,
    val isLossless: Boolean,
    val isHiRes: Boolean,
    val replayGainTrackDb: Float?,
    val replayGainAlbumDb: Float?,
    val cueStartMs: Long?,
    val cueEndMs: Long?,
    val dateAddedSec: Long,
    val lastModifiedSec: Long,
    val isFavorite: Boolean,
)

@Entity(
    tableName = "video_items",
    indices = [
        Index(value = ["folderPath"]),
        Index(value = ["lastPlayedAtMs"]),
        Index(value = ["isHidden"]),
    ],
)
data class VideoItemEntity(
    @PrimaryKey val id: String,
    val uri: String,
    val filePath: String,
    val folderPath: String,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val videoCodec: String,
    val audioCodec: String,
    val hdrType: String,
    val fileSizeBytes: Long,
    val lastPositionMs: Long,
    val isWatched: Boolean,
    val lastPlayedAtMs: Long,
    val isHidden: Boolean,
    val dateAddedSec: Long,
    val lastModifiedSec: Long,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "playlist_track_cross_ref",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId", "sortOrder"]),
        Index(value = ["trackId"]),
    ],
)
data class PlaylistTrackCrossRefEntity(
    val playlistId: Long,
    val trackId: String,
    val sortOrder: Int,
    val addedAtMs: Long,
)

@Entity(
    tableName = "playback_history",
    indices = [
        Index(value = ["mediaId", "mediaType"], unique = true),
        Index(value = ["lastPlayedAtMs"]),
    ],
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val mediaType: String,
    val playCount: Int,
    val lastPlayedAtMs: Long,
)

@Entity(tableName = "eq_presets")
data class EqPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val bandGainsJson: String,
    val preampDb: Float,
    val isBuiltIn: Boolean,
)

@Entity(
    tableName = "media_sources",
    indices = [Index(value = ["rootUri"], unique = true)],
)
data class MediaSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sourceType: String,
    val rootUri: String,
    val isEnabled: Boolean,
    val isExcluded: Boolean,
)
