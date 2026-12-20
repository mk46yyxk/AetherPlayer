package com.aether.player.core.domain.repository

import com.aether.player.core.domain.util.BackupRestoreSummary
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.AudioTagEditRequest
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.EqualizerPreset
import com.aether.player.core.model.MediaSourceConfig
import com.aether.player.core.model.Playlist
import com.aether.player.core.model.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface MusicLibraryRepository {
    val isScanning: StateFlow<Boolean>

    fun observeAllTracks(): Flow<List<AudioTrack>>
    fun observeLosslessTracks(): Flow<List<AudioTrack>>
    fun observeFavoriteTracks(): Flow<List<AudioTrack>>
    fun searchTracks(query: String): Flow<List<AudioTrack>>

    suspend fun getTrackById(id: String): AudioTrack?
    suspend fun setFavorite(trackId: String, isFavorite: Boolean)
    suspend fun updateTrackTags(trackId: String, edit: AudioTagEditRequest): Boolean
    suspend fun scanLibrary()
    fun scheduleBackgroundScan()
}

interface VideoLibraryRepository {
    val isScanning: StateFlow<Boolean>

    fun observeVisibleVideos(): Flow<List<VideoItem>>
    fun observeAllVideos(includeHidden: Boolean): Flow<List<VideoItem>>
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<VideoItem>>

    suspend fun getVideoById(id: String): VideoItem?
    suspend fun savePlaybackProgress(videoId: String, positionMs: Long, durationMs: Long)
    suspend fun resetPlaybackProgress(videoId: String)
    suspend fun setHidden(videoId: String, isHidden: Boolean)
    suspend fun setFolderHidden(folderPath: String, isHidden: Boolean)
    suspend fun renameVideo(videoId: String, newTitle: String)
    suspend fun deleteVideo(videoId: String): Boolean
    suspend fun scanLibrary()
    fun scheduleBackgroundScan()
}

interface PlaylistRepository {
    fun observePlaylists(): Flow<List<Playlist>>
    fun observePlaylistTracks(playlistId: Long): Flow<List<AudioTrack>>

    suspend fun createPlaylist(name: String): Long
    suspend fun renamePlaylist(playlistId: Long, newName: String)
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String)
    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<String>)
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)
    suspend fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int)

    suspend fun exportPlaylistToM3u8(playlistId: Long): String
    suspend fun importM3uPlaylist(name: String, m3uContent: String): Long
}

interface DspRepository {
    fun observeDspConfig(): Flow<AudioDspConfig>
    fun observeEqPresets(): Flow<List<EqualizerPreset>>

    suspend fun ensureBuiltInPresets()
    suspend fun updateDspConfig(config: AudioDspConfig)
    suspend fun saveCustomPreset(name: String, bandGainsDb: List<Float>, preampDb: Float = 0f): Long
    suspend fun deleteCustomPreset(presetId: Long)
}

interface MediaSourceRepository {
    fun observeSources(): Flow<List<MediaSourceConfig>>
    suspend fun upsertSource(config: MediaSourceConfig): Long
    suspend fun deleteSource(id: Long)
}

interface BackupRepository {
    suspend fun exportBackupJson(): String
    suspend fun importBackupJson(rawJson: String): BackupRestoreSummary
}
