package com.aether.player.core.mediascanner

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.database.dao.AudioTrackDao
import com.aether.player.core.database.dao.LibraryMetaDao
import com.aether.player.core.database.dao.VideoItemDao
import com.aether.player.core.database.entity.AudioTrackEntity
import com.aether.player.core.database.entity.VideoItemEntity
import com.aether.player.core.datastore.UserPreferencesDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaLibraryScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioTrackDao: AudioTrackDao,
    private val videoItemDao: VideoItemDao,
    private val libraryMetaDao: LibraryMetaDao,
    private val preferencesDataSource: UserPreferencesDataSource,
    private val prober: NativeMediaProber,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val scanMutex = Mutex()
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    suspend fun scanAll() = withContext(ioDispatcher) {
        scanMutex.withLock {
            _isScanning.value = true
            try {
                val prefs = preferencesDataSource.preferences.first()
                val excludedFolders = libraryMetaDao.observeMediaSources().first()
                    .filter { it.isExcluded }
                    .map { it.rootUri.lowercase() }

                scanAudioInternal(
                    minDurationMs = prefs.minAudioDurationSec * 1000L,
                    excludedFolders = excludedFolders,
                )
                scanVideosInternal(excludedFolders = excludedFolders)
            } finally {
                _isScanning.value = false
            }
        }
    }

    private suspend fun scanAudioInternal(
        minDurationMs: Long,
        excludedFolders: List<String>,
    ) {
        val existingById = audioTrackDao.observeAllTracks().first().associateBy { it.id }
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
                add(MediaStore.Audio.Media.BITRATE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minDurationMs.toString())

        val discovered = mutableListOf<AudioTrackEntity>()
        val activeIds = mutableListOf<String>()

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1
                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val id = "audio:$mediaId"
                    val filePath = cursor.getString(dataCol).orEmpty()
                    val folderPath = File(filePath).parent.orEmpty()
                    if (excludedFolders.any { folderPath.lowercase().startsWith(it) }) continue

                    val lastModified = cursor.getLong(modifiedCol)
                    activeIds += id

                    val existing = existingById[id]
                    if (existing != null && existing.lastModifiedSec == lastModified && existing.sampleRateHz > 0) {
                        continue
                    }

                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)
                    val mimeType = cursor.getString(mimeCol).orEmpty()
                    val probed = prober.probeAudio(uri)

                    val codec = MediaMetadataClassifier.normalizeAudioCodec(
                        probedCodec = probed.codec,
                        mimeType = mimeType,
                        filePath = filePath,
                    )
                    val lossless = MediaMetadataClassifier.isLosslessAudio(codec, filePath)
                    val bitDepth = probed.bitDepth.takeIf { it > 0 } ?: if (lossless) 16 else 0
                    val hiRes = MediaMetadataClassifier.isHiResAudio(
                        isLossless = lossless,
                        sampleRateHz = probed.sampleRateHz,
                        bitDepth = bitDepth,
                    )
                    val fallbackBitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) / 1000 else 0

                    discovered += AudioTrackEntity(
                        id = id,
                        uri = uri.toString(),
                        filePath = filePath,
                        folderPath = folderPath,
                        title = probed.title?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(titleCol).orEmpty().ifBlank { File(filePath).nameWithoutExtension },
                        artist = probed.artist?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(artistCol).orEmpty().takeUnless { it == "<unknown>" }.orEmpty(),
                        album = probed.album?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(albumCol).orEmpty().takeUnless { it == "<unknown>" }.orEmpty(),
                        albumId = cursor.getLong(albumIdCol).takeIf { it > 0L },
                        genre = probed.genre
                            ?: if (genreCol >= 0) cursor.getString(genreCol).orEmpty() else "",
                        trackNumber = probed.trackNumber ?: (cursor.getInt(trackCol) % 1000),
                        year = probed.year ?: cursor.getInt(yearCol),
                        durationMs = cursor.getLong(durationCol),
                        mimeType = mimeType,
                        codec = codec,
                        sampleRateHz = probed.sampleRateHz,
                        bitDepth = bitDepth,
                        bitrateKbps = probed.bitrateKbps.takeIf { it > 0 } ?: fallbackBitrate,
                        channels = probed.channels.coerceAtLeast(1),
                        isLossless = lossless,
                        isHiRes = hiRes,
                        replayGainTrackDb = probed.replayGainTrackDb,
                        replayGainAlbumDb = probed.replayGainAlbumDb,
                        cueStartMs = null,
                        cueEndMs = null,
                        dateAddedSec = cursor.getLong(addedCol),
                        lastModifiedSec = lastModified,
                        isFavorite = existing?.isFavorite ?: false,
                    )
                }
            }
        }

        // Expand sibling .cue sheets alongside lossless whole-disc images into virtual tracks
        val allAudioForCue = (existingById.values.filter { it.cueStartMs == null } + discovered)
            .associateBy { it.filePath.lowercase() }
        val scannedDirs = allAudioForCue.values.map { it.folderPath }.filter { it.isNotBlank() }.distinct()
        for (dirPath in scannedDirs) {
            val dir = File(dirPath)
            val cueFiles = dir.listFiles { f -> f.isFile && f.extension.equals("cue", ignoreCase = true) }
                ?: continue
            for (cueFile in cueFiles) {
                runCatching {
                    val entries = CueSheetParser.parseBytes(cueFile.readBytes())
                    for (entry in entries) {
                        val imageFile = File(dir, entry.audioFileName)
                        val baseTrack = allAudioForCue[imageFile.absolutePath.lowercase()] ?: continue
                        val cueId = "cue:${cueFile.absolutePath.hashCode()}:${entry.trackNumber}"
                        activeIds += cueId
                        val endMs = entry.endMs ?: baseTrack.durationMs.takeIf { it > entry.startMs }
                        val segDuration = if (endMs != null && endMs > entry.startMs) {
                            endMs - entry.startMs
                        } else {
                            0L
                        }
                        discovered += baseTrack.copy(
                            id = cueId,
                            title = entry.title,
                            artist = entry.performer.ifBlank { baseTrack.artist },
                            album = entry.albumTitle.ifBlank { baseTrack.album },
                            genre = entry.genre.ifBlank { baseTrack.genre },
                            year = entry.year.takeIf { it > 0 } ?: baseTrack.year,
                            trackNumber = entry.trackNumber,
                            durationMs = segDuration,
                            cueStartMs = entry.startMs,
                            cueEndMs = endMs,
                            isFavorite = existingById[cueId]?.isFavorite ?: false,
                        )
                    }
                }
            }
        }

        if (discovered.isNotEmpty()) {
            audioTrackDao.upsertAll(discovered)
        }
        if (activeIds.isNotEmpty()) {
            audioTrackDao.deleteNotIn(activeIds)
        }
    }

    private suspend fun scanVideosInternal(excludedFolders: List<String>) {
        val existingById = videoItemDao.observeAllVideosIncludingHidden().first().associateBy { it.id }
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
        )

        val discovered = mutableListOf<VideoItemEntity>()
        val activeIds = mutableListOf<String>()

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val id = "video:$mediaId"
                    val filePath = cursor.getString(dataCol).orEmpty()
                    val folderPath = File(filePath).parent.orEmpty()
                    if (excludedFolders.any { folderPath.lowercase().startsWith(it) }) continue

                    val lastModified = cursor.getLong(modifiedCol)
                    activeIds += id

                    val existing = existingById[id]
                    if (existing != null && existing.lastModifiedSec == lastModified && existing.videoCodec.isNotBlank()) {
                        continue
                    }

                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, mediaId)
                    val probed = prober.probeVideo(uri)
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                        .ifBlank { cursor.getString(nameCol).orEmpty().substringBeforeLast('.') }

                    discovered += VideoItemEntity(
                        id = id,
                        uri = uri.toString(),
                        filePath = filePath,
                        folderPath = folderPath,
                        title = rawTitle,
                        durationMs = cursor.getLong(durationCol),
                        width = probed.width.takeIf { it > 0 } ?: cursor.getInt(widthCol),
                        height = probed.height.takeIf { it > 0 } ?: cursor.getInt(heightCol),
                        frameRate = probed.frameRate,
                        videoCodec = probed.videoCodec,
                        audioCodec = probed.audioCodec,
                        hdrType = probed.hdrType.name,
                        fileSizeBytes = cursor.getLong(sizeCol),
                        lastPositionMs = existing?.lastPositionMs ?: 0L,
                        isWatched = existing?.isWatched ?: false,
                        lastPlayedAtMs = existing?.lastPlayedAtMs ?: 0L,
                        isHidden = existing?.isHidden ?: false,
                        dateAddedSec = cursor.getLong(addedCol),
                        lastModifiedSec = lastModified,
                    )
                }
            }
        }

        if (discovered.isNotEmpty()) {
            videoItemDao.upsertAll(discovered)
        }
        if (activeIds.isNotEmpty()) {
            videoItemDao.deleteNotIn(activeIds)
        }
    }
}
