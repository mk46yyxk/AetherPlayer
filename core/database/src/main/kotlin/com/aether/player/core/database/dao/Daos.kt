package com.aether.player.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.aether.player.core.database.entity.AudioTrackEntity
import com.aether.player.core.database.entity.EqPresetEntity
import com.aether.player.core.database.entity.MediaSourceEntity
import com.aether.player.core.database.entity.PlaybackHistoryEntity
import com.aether.player.core.database.entity.PlaylistEntity
import com.aether.player.core.database.entity.PlaylistTrackCrossRefEntity
import com.aether.player.core.database.entity.VideoItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioTrackDao {

    @Query("SELECT * FROM audio_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE isHiRes = 1 OR isLossless = 1 ORDER BY sampleRateHz DESC, bitDepth DESC")
    fun observeLosslessTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE isFavorite = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeFavoriteTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE folderPath = :folderPath ORDER BY trackNumber ASC, title COLLATE NOCASE ASC")
    fun observeByFolder(folderPath: String): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%' OR album LIKE '%' || :query || '%' ORDER BY title COLLATE NOCASE ASC")
    fun searchTracks(query: String): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AudioTrackEntity?

    @Upsert
    suspend fun upsertAll(tracks: List<AudioTrackEntity>)

    @Query("UPDATE audio_tracks SET isFavorite = :isFavorite WHERE id = :trackId")
    suspend fun setFavorite(trackId: String, isFavorite: Boolean)

    @Query(
        """
        UPDATE audio_tracks
        SET title = :title, artist = :artist, album = :album, genre = :genre, year = :year, trackNumber = :trackNumber
        WHERE id = :trackId
        """,
    )
    suspend fun updateMetadata(
        trackId: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: Int,
        trackNumber: Int,
    )

    @Query("SELECT * FROM audio_tracks WHERE filePath = :filePath LIMIT 1")
    suspend fun getByFilePath(filePath: String): AudioTrackEntity?

    @Query("DELETE FROM audio_tracks WHERE id NOT IN (:activeIds)")
    suspend fun deleteNotIn(activeIds: List<String>)

    @Query("DELETE FROM audio_tracks")
    suspend fun clearAll()
}

@Dao
interface VideoItemDao {

    @Query("SELECT * FROM video_items WHERE isHidden = 0 ORDER BY dateAddedSec DESC")
    fun observeVisibleVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items ORDER BY dateAddedSec DESC")
    fun observeAllVideosIncludingHidden(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE isHidden = 0 AND folderPath = :folderPath ORDER BY title COLLATE NOCASE ASC")
    fun observeByFolder(folderPath: String): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE isHidden = 0 AND lastPlayedAtMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM video_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VideoItemEntity?

    @Upsert
    suspend fun upsertAll(items: List<VideoItemEntity>)

    @Query("UPDATE video_items SET lastPositionMs = :positionMs, isWatched = :isWatched, lastPlayedAtMs = :playedAtMs WHERE id = :videoId")
    suspend fun updateProgress(videoId: String, positionMs: Long, isWatched: Boolean, playedAtMs: Long)

    @Query("UPDATE video_items SET isHidden = :isHidden WHERE id = :videoId")
    suspend fun setHidden(videoId: String, isHidden: Boolean)

    @Query("UPDATE video_items SET isHidden = :isHidden WHERE folderPath = :folderPath")
    suspend fun setFolderHidden(folderPath: String, isHidden: Boolean)

    @Query("UPDATE video_items SET title = :title WHERE id = :videoId")
    suspend fun updateTitle(videoId: String, title: String)

    @Query("DELETE FROM video_items WHERE id = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("DELETE FROM video_items WHERE id NOT IN (:activeIds)")
    suspend fun deleteNotIn(activeIds: List<String>)
}

data class PlaylistWithCountRow(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val trackCount: Int,
)

@Dao
interface PlaylistDao {

    @Query(
        """
        SELECT p.id, p.name, p.createdAtMs, p.updatedAtMs, COUNT(r.trackId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_track_cross_ref r ON p.id = r.playlistId
        GROUP BY p.id
        ORDER BY p.updatedAtMs DESC
        """,
    )
    fun observePlaylists(): Flow<List<PlaylistWithCountRow>>

    @Query(
        """
        SELECT t.* FROM audio_tracks t
        INNER JOIN playlist_track_cross_ref r ON t.id = r.trackId
        WHERE r.playlistId = :playlistId
        ORDER BY r.sortOrder ASC
        """,
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<AudioTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackRef(ref: PlaylistTrackCrossRefEntity)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun getMaxSortOrder(playlistId: Long): Int

    @Query("UPDATE playlist_track_cross_ref SET sortOrder = :sortOrder WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun updateTrackSortOrder(playlistId: Long, trackId: String, sortOrder: Int)

    @Query("UPDATE playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAtMs: Long)

    @Query("UPDATE playlists SET updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAtMs: Long)

    @Query(
        """
        SELECT t.* FROM audio_tracks t
        INNER JOIN playlist_track_cross_ref r ON t.id = r.trackId
        WHERE r.playlistId = :playlistId
        ORDER BY r.sortOrder ASC
        """,
    )
    suspend fun getPlaylistTracksOnce(playlistId: Long): List<AudioTrackEntity>

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)
}

@Dao
interface LibraryMetaDao {

    @Query("SELECT * FROM playback_history ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    fun observeHistory(limit: Int = 50): Flow<List<PlaybackHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entry: PlaybackHistoryEntity)

    @Query("SELECT * FROM eq_presets ORDER BY isBuiltIn DESC, name COLLATE NOCASE ASC")
    fun observeEqPresets(): Flow<List<EqPresetEntity>>

    @Query("SELECT * FROM eq_presets WHERE id = :id LIMIT 1")
    suspend fun getEqPresetById(id: Long): EqPresetEntity?

    @Query("SELECT COUNT(*) FROM eq_presets")
    suspend fun countEqPresets(): Int

    @Upsert
    suspend fun upsertEqPreset(preset: EqPresetEntity): Long

    @Query("DELETE FROM eq_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomEqPreset(id: Long)

    @Query("SELECT * FROM media_sources ORDER BY id ASC")
    fun observeMediaSources(): Flow<List<MediaSourceEntity>>

    @Upsert
    suspend fun upsertMediaSource(source: MediaSourceEntity): Long

    @Query("DELETE FROM media_sources WHERE id = :id")
    suspend fun deleteMediaSource(id: Long)
}
