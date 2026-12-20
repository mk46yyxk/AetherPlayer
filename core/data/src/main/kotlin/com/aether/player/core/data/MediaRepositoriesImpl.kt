package com.aether.player.core.data

import android.content.Context
import com.aether.player.core.database.dao.AudioTrackDao
import com.aether.player.core.database.dao.LibraryMetaDao
import com.aether.player.core.database.dao.PlaylistDao
import com.aether.player.core.database.dao.VideoItemDao
import com.aether.player.core.database.entity.EqPresetEntity
import com.aether.player.core.database.entity.PlaybackHistoryEntity
import com.aether.player.core.database.entity.PlaylistEntity
import com.aether.player.core.database.entity.PlaylistTrackCrossRefEntity
import com.aether.player.core.database.mapper.toEntity
import com.aether.player.core.database.mapper.toModel
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.repository.DspRepository
import com.aether.player.core.domain.repository.MusicLibraryRepository
import com.aether.player.core.domain.repository.PlaylistRepository
import com.aether.player.core.domain.repository.VideoLibraryRepository
import com.aether.player.core.domain.util.M3uPlaylistCodec
import com.aether.player.core.mediascanner.MediaLibraryScanner
import com.aether.player.core.mediascanner.MediaLibrarySyncWorker
import com.aether.player.core.mediascanner.TagLibMetadataEditor
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.model.AudioTagEditRequest
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.EqualizerPreset
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.Playlist
import com.aether.player.core.model.VideoItem
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultMusicLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioTrackDao: AudioTrackDao,
    private val scanner: MediaLibraryScanner,
    private val tagEditor: TagLibMetadataEditor,
) : MusicLibraryRepository {

    override val isScanning: StateFlow<Boolean> = scanner.isScanning

    override fun observeAllTracks(): Flow<List<AudioTrack>> =
        audioTrackDao.observeAllTracks().map { list -> list.map { it.toModel() } }

    override fun observeLosslessTracks(): Flow<List<AudioTrack>> =
        audioTrackDao.observeLosslessTracks().map { list -> list.map { it.toModel() } }

    override fun observeFavoriteTracks(): Flow<List<AudioTrack>> =
        audioTrackDao.observeFavoriteTracks().map { list -> list.map { it.toModel() } }

    override fun searchTracks(query: String): Flow<List<AudioTrack>> =
        audioTrackDao.searchTracks(query).map { list -> list.map { it.toModel() } }

    override suspend fun getTrackById(id: String): AudioTrack? =
        audioTrackDao.getById(id)?.toModel()

    override suspend fun setFavorite(trackId: String, isFavorite: Boolean) {
        audioTrackDao.setFavorite(trackId, isFavorite)
    }

    override suspend fun updateTrackTags(trackId: String, edit: AudioTagEditRequest): Boolean {
        val existing = audioTrackDao.getById(trackId) ?: return false
        val wroteFile = if (existing.cueStartMs == null) {
            tagEditor.writeTags(existing.uri, edit)
        } else {
            false
        }
        // Always persist edits to local library index so user edits take immediate effect
        audioTrackDao.updateMetadata(
            trackId = trackId,
            title = edit.title.trim().ifBlank { existing.title },
            artist = edit.artist.trim(),
            album = edit.album.trim(),
            genre = edit.genre.trim(),
            year = edit.year,
            trackNumber = edit.trackNumber,
        )
        return wroteFile
    }

    override suspend fun scanLibrary() {
        scanner.scanAll()
    }

    override fun scheduleBackgroundScan() {
        MediaLibrarySyncWorker.enqueue(context)
    }
}

@Singleton
class DefaultVideoLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoItemDao: VideoItemDao,
    private val libraryMetaDao: LibraryMetaDao,
    private val scanner: MediaLibraryScanner,
) : VideoLibraryRepository {

    override val isScanning: StateFlow<Boolean> = scanner.isScanning

    override fun observeVisibleVideos(): Flow<List<VideoItem>> =
        videoItemDao.observeVisibleVideos().map { list -> list.map { it.toModel() } }

    override fun observeAllVideos(includeHidden: Boolean): Flow<List<VideoItem>> =
        if (includeHidden) {
            videoItemDao.observeAllVideosIncludingHidden().map { list -> list.map { it.toModel() } }
        } else {
            observeVisibleVideos()
        }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<VideoItem>> =
        videoItemDao.observeRecentlyPlayed(limit).map { list -> list.map { it.toModel() } }

    override suspend fun getVideoById(id: String): VideoItem? =
        videoItemDao.getById(id)?.toModel()

    override suspend fun savePlaybackProgress(
        videoId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val now = System.currentTimeMillis()
        val isWatched = durationMs > 0L && positionMs >= (durationMs * 0.92f).toLong()
        val persistedPosition = if (isWatched) 0L else positionMs.coerceAtLeast(0L)
        videoItemDao.updateProgress(
            videoId = videoId,
            positionMs = persistedPosition,
            isWatched = isWatched,
            playedAtMs = now,
        )
        libraryMetaDao.upsertHistory(
            PlaybackHistoryEntity(
                mediaId = videoId,
                mediaType = MediaType.VIDEO.name,
                playCount = 1,
                lastPlayedAtMs = now,
            ),
        )
    }

    override suspend fun resetPlaybackProgress(videoId: String) {
        videoItemDao.updateProgress(
            videoId = videoId,
            positionMs = 0L,
            isWatched = false,
            playedAtMs = 0L,
        )
    }

    override suspend fun setHidden(videoId: String, isHidden: Boolean) {
        videoItemDao.setHidden(videoId, isHidden)
    }

    override suspend fun setFolderHidden(folderPath: String, isHidden: Boolean) {
        videoItemDao.setFolderHidden(folderPath, isHidden)
    }

    override suspend fun renameVideo(videoId: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            videoItemDao.updateTitle(videoId, cleaned)
        }
    }

    override suspend fun deleteVideo(videoId: String): Boolean {
        val entity = videoItemDao.getById(videoId) ?: return false
        val deletedPhysical = runCatching {
            val uri = android.net.Uri.parse(entity.uri)
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
        videoItemDao.deleteById(videoId)
        return deletedPhysical
    }

    override suspend fun scanLibrary() {
        scanner.scanAll()
    }

    override fun scheduleBackgroundScan() {
        MediaLibrarySyncWorker.enqueue(context)
    }
}

@Singleton
class DefaultPlaylistRepository @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val audioTrackDao: AudioTrackDao,
) : PlaylistRepository {

    override fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observePlaylists().map { rows -> rows.map { it.toModel() } }

    override fun observePlaylistTracks(playlistId: Long): Flow<List<AudioTrack>> =
        playlistDao.observePlaylistTracks(playlistId).map { list -> list.map { it.toModel() } }

    override suspend fun createPlaylist(name: String): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim().ifBlank { "新建歌单" },
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
    }

    override suspend fun renamePlaylist(playlistId: Long, newName: String) {
        playlistDao.renamePlaylist(playlistId, newName.trim().ifBlank { "未命名歌单" }, System.currentTimeMillis())
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        val nextOrder = playlistDao.getMaxSortOrder(playlistId) + 1
        val now = System.currentTimeMillis()
        playlistDao.insertTrackRef(
            PlaylistTrackCrossRefEntity(
                playlistId = playlistId,
                trackId = trackId,
                sortOrder = nextOrder,
                addedAtMs = now,
            ),
        )
        playlistDao.touchPlaylist(playlistId, now)
    }

    override suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<String>) {
        var order = playlistDao.getMaxSortOrder(playlistId) + 1
        val now = System.currentTimeMillis()
        trackIds.distinct().forEach { trackId ->
            playlistDao.insertTrackRef(
                PlaylistTrackCrossRefEntity(
                    playlistId = playlistId,
                    trackId = trackId,
                    sortOrder = order++,
                    addedAtMs = now,
                ),
            )
        }
        playlistDao.touchPlaylist(playlistId, now)
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    override suspend fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val current = playlistDao.getPlaylistTracksOnce(playlistId).toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        current.forEachIndexed { idx, entity ->
            playlistDao.updateTrackSortOrder(playlistId, entity.id, idx)
        }
        playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    override suspend fun exportPlaylistToM3u8(playlistId: Long): String {
        val tracks = playlistDao.getPlaylistTracksOnce(playlistId).map { it.toModel() }
        return M3uPlaylistCodec.encode(tracks)
    }

    override suspend fun importM3uPlaylist(name: String, m3uContent: String): Long {
        val playlistId = createPlaylist(name)
        val rawPaths = M3uPlaylistCodec.decodePaths(m3uContent)
        val allTracks = audioTrackDao.observeAllTracks().first()
        val byPath = allTracks.associateBy { it.filePath.lowercase() }
        val byName = allTracks.associateBy { File(it.filePath).name.lowercase() }

        val matchedIds = rawPaths.mapNotNull { entry ->
            val normalized = entry.replace('\\', '/').lowercase()
            byPath[normalized]?.id
                ?: byName[normalized.substringAfterLast('/')]?.id
        }
        if (matchedIds.isNotEmpty()) {
            addTracksToPlaylist(playlistId, matchedIds)
        }
        return playlistId
    }
}

@Singleton
class DefaultDspRepository @Inject constructor(
    private val libraryMetaDao: LibraryMetaDao,
    private val preferencesDataSource: UserPreferencesDataSource,
) : DspRepository {

    override fun observeDspConfig(): Flow<AudioDspConfig> = preferencesDataSource.dspConfig

    override fun observeEqPresets(): Flow<List<EqualizerPreset>> =
        libraryMetaDao.observeEqPresets().map { list -> list.map { it.toModel() } }

    override suspend fun ensureBuiltInPresets() {
        if (libraryMetaDao.countEqPresets() > 0) return
        BUILT_IN_PRESETS.forEach { preset ->
            libraryMetaDao.upsertEqPreset(preset.toEntity())
        }
    }

    override suspend fun updateDspConfig(config: AudioDspConfig) {
        preferencesDataSource.updateDspConfig(config)
    }

    override suspend fun saveCustomPreset(
        name: String,
        bandGainsDb: List<Float>,
        preampDb: Float,
    ): Long {
        val normalized = List(10) { idx -> bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f) }
        return libraryMetaDao.upsertEqPreset(
            EqualizerPreset(
                name = name.trim().ifBlank { "自定义预设" },
                bandGainsDb = normalized,
                preampDb = preampDb.coerceIn(-12f, 12f),
                isBuiltIn = false,
            ).toEntity(),
        )
    }

    override suspend fun deleteCustomPreset(presetId: Long) {
        libraryMetaDao.deleteCustomEqPreset(presetId)
    }

    companion object {
        // 10-band ISO frequencies: 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz
        val BUILT_IN_PRESETS: List<EqualizerPreset> = listOf(
            EqualizerPreset(name = "平直监听 (Flat)", bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), isBuiltIn = true),
            EqualizerPreset(name = "流行 (Pop)", bandGainsDb = listOf(1.5f, 2.5f, 1.0f, 0f, -0.5f, 0.5f, 2.0f, 2.5f, 2.0f, 1.5f), isBuiltIn = true),
            EqualizerPreset(name = "人声透亮 (Vocal)", bandGainsDb = listOf(-1.5f, -1.0f, 0f, 1.5f, 3.0f, 3.5f, 2.5f, 1.5f, 0.5f, 0f), isBuiltIn = true),
            EqualizerPreset(name = "摇滚 (Rock)", bandGainsDb = listOf(4.0f, 3.0f, 1.5f, 0f, -1.0f, 0.5f, 2.5f, 3.5f, 4.0f, 3.5f), isBuiltIn = true),
            EqualizerPreset(name = "古典 (Classical)", bandGainsDb = listOf(2.5f, 2.0f, 1.0f, 0f, 0f, 0f, 0.5f, 2.0f, 3.0f, 3.5f), isBuiltIn = true),
            EqualizerPreset(name = "重低音 (Bass Boost)", bandGainsDb = listOf(6.0f, 5.0f, 3.5f, 1.5f, 0f, 0f, 0f, 0.5f, 0.5f, 0f), isBuiltIn = true),
            EqualizerPreset(name = "Hi-Fi 微笑曲线", bandGainsDb = listOf(3.0f, 2.0f, 0.5f, -0.5f, -1.0f, -0.5f, 0.5f, 2.0f, 3.0f, 2.5f), isBuiltIn = true),
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindMusicLibraryRepository(
        impl: DefaultMusicLibraryRepository,
    ): MusicLibraryRepository

    @Binds
    @Singleton
    abstract fun bindVideoLibraryRepository(
        impl: DefaultVideoLibraryRepository,
    ): VideoLibraryRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistRepository(
        impl: DefaultPlaylistRepository,
    ): PlaylistRepository

    @Binds
    @Singleton
    abstract fun bindDspRepository(
        impl: DefaultDspRepository,
    ): DspRepository
}
