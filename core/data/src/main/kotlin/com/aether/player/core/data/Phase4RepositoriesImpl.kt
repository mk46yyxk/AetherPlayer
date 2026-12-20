package com.aether.player.core.data

import com.aether.player.core.database.dao.AudioTrackDao
import com.aether.player.core.database.dao.LibraryMetaDao
import com.aether.player.core.database.dao.PlaylistDao
import com.aether.player.core.database.mapper.toEntity
import com.aether.player.core.database.mapper.toModel
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.repository.BackupRepository
import com.aether.player.core.domain.repository.DspRepository
import com.aether.player.core.domain.repository.MediaSourceRepository
import com.aether.player.core.domain.repository.PlaylistRepository
import com.aether.player.core.domain.util.AetherBackupCodec
import com.aether.player.core.domain.util.AetherBackupSnapshot
import com.aether.player.core.domain.util.BackupPlaylistEntry
import com.aether.player.core.domain.util.BackupRestoreSummary
import com.aether.player.core.model.MediaSourceConfig
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultMediaSourceRepository @Inject constructor(
    private val libraryMetaDao: LibraryMetaDao,
) : MediaSourceRepository {

    override fun observeSources(): Flow<List<MediaSourceConfig>> =
        libraryMetaDao.observeMediaSources().map { list -> list.map { it.toModel() } }

    override suspend fun upsertSource(config: MediaSourceConfig): Long =
        libraryMetaDao.upsertMediaSource(config.toEntity())

    override suspend fun deleteSource(id: Long) {
        libraryMetaDao.deleteMediaSource(id)
    }
}

@Singleton
class DefaultBackupRepository @Inject constructor(
    private val preferencesDataSource: UserPreferencesDataSource,
    private val dspRepository: DspRepository,
    private val playlistRepository: PlaylistRepository,
    private val playlistDao: PlaylistDao,
    private val audioTrackDao: AudioTrackDao,
) : BackupRepository {

    override suspend fun exportBackupJson(): String {
        val prefs = preferencesDataSource.preferences.first()
        val dsp = dspRepository.observeDspConfig().first()
        val customPresets = dspRepository.observeEqPresets().first().filter { !it.isBuiltIn }
        val playlists = playlistRepository.observePlaylists().first().map { pl ->
            val paths = playlistDao.getPlaylistTracksOnce(pl.id)
                .map { it.filePath.ifBlank { it.uri } }
            BackupPlaylistEntry(name = pl.name, trackPaths = paths)
        }
        return AetherBackupCodec.encode(
            AetherBackupSnapshot(
                schemaVersion = 1,
                exportedAtMs = System.currentTimeMillis(),
                preferences = prefs,
                dspConfig = dsp,
                customEqPresets = customPresets,
                playlists = playlists,
            ),
        )
    }

    override suspend fun importBackupJson(rawJson: String): BackupRestoreSummary {
        val snapshot = AetherBackupCodec.decode(rawJson)

        // Restore AppPreferences
        val p = snapshot.preferences
        preferencesDataSource.setThemeMode(p.themeMode)
        preferencesDataSource.setUiDesignStyle(p.uiDesignStyle)
        preferencesDataSource.setUseDynamicColor(p.useDynamicColor)
        preferencesDataSource.setPureDirectAudio(p.pureDirectAudio)
        preferencesDataSource.setPreferBitPerfectUsb(p.preferBitPerfectUsb)
        preferencesDataSource.setEnableFloatAudioOutput(p.enableFloatAudioOutput)
        preferencesDataSource.setDecoderMode(p.decoderMode)
        preferencesDataSource.setDefaultVideoAspectRatio(p.defaultVideoAspectRatio)
        preferencesDataSource.setDoubleTapSeekSeconds(p.doubleTapSeekSeconds)
        preferencesDataSource.setRememberVideoPosition(p.rememberVideoPosition)
        preferencesDataSource.setMinAudioDurationSec(p.minAudioDurationSec)
        preferencesDataSource.updateSubtitleStyle(p.subtitleStyle)

        // Restore DSP Config & Custom EQ Presets
        dspRepository.updateDspConfig(snapshot.dspConfig)
        var restoredPresets = 0
        snapshot.customEqPresets.forEach { preset ->
            dspRepository.saveCustomPreset(preset.name, preset.bandGainsDb, preset.preampDb)
            restoredPresets++
        }

        // Restore Playlists matching local library paths/filenames
        val allTracks = audioTrackDao.observeAllTracks().first()
        val byPath = allTracks.associateBy { it.filePath.lowercase() }
        val byName = allTracks.associateBy { File(it.filePath).name.lowercase() }
        var restoredPlaylists = 0
        snapshot.playlists.forEach { entry ->
            val playlistId = playlistRepository.createPlaylist(entry.name)
            val matchedIds = entry.trackPaths.mapNotNull { raw ->
                val norm = raw.replace('\\', '/').lowercase()
                byPath[norm]?.id ?: byName[norm.substringAfterLast('/')]?.id
            }
            if (matchedIds.isNotEmpty()) {
                playlistRepository.addTracksToPlaylist(playlistId, matchedIds)
            }
            restoredPlaylists++
        }

        return BackupRestoreSummary(
            restoredPreferences = true,
            restoredEqPresets = restoredPresets,
            restoredPlaylists = restoredPlaylists,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class Phase4DataModule {

    @Binds
    @Singleton
    abstract fun bindMediaSourceRepository(impl: DefaultMediaSourceRepository): MediaSourceRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: DefaultBackupRepository): BackupRepository
}
