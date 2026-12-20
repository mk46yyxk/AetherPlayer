package com.aether.player.feature.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.player.core.common.text.SubtitleTimeShifter
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.repository.VideoLibraryRepository
import com.aether.player.core.model.AppPreferences
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ExternalSubtitleAttachment
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.model.VideoChapter
import com.aether.player.core.model.VideoItem
import com.aether.player.core.model.VideoOrientationMode
import com.aether.player.core.model.VideoSortOption
import com.aether.player.core.model.VideoViewMode
import com.aether.player.core.playerapi.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class VideoFolderSummary(
    val folderPath: String,
    val folderName: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val representativeUri: String,
    val isHiddenFolder: Boolean,
)

data class VideoLibraryUiState(
    val videos: List<VideoItem> = emptyList(),
    val recentlyPlayed: List<VideoItem> = emptyList(),
    val folders: List<VideoFolderSummary> = emptyList(),
    val viewMode: VideoViewMode = VideoViewMode.FOLDERS,
    val sortOption: VideoSortOption = VideoSortOption.DATE_ADDED,
    val searchQuery: String = "",
    val showHidden: Boolean = false,
    val selectedFolderPath: String? = null,
    val selectedFolderName: String? = null,
    val isScanning: Boolean = false,
)

@HiltViewModel
class VideoLibraryViewModel @Inject constructor(
    private val videoRepository: VideoLibraryRepository,
    private val playbackController: PlaybackController,
    private val preferencesDataSource: UserPreferencesDataSource,
) : ViewModel() {

    private val viewModeFlow = MutableStateFlow(VideoViewMode.FOLDERS)
    private val sortOptionFlow = MutableStateFlow(VideoSortOption.DATE_ADDED)
    private val searchQueryFlow = MutableStateFlow("")
    private val showHiddenFlow = MutableStateFlow(false)
    private val selectedFolderFlow = MutableStateFlow<String?>(null)

    private val _orientationMode = MutableStateFlow(VideoOrientationMode.AUTO)
    val orientationMode: StateFlow<VideoOrientationMode> = _orientationMode.asStateFlow()

    val preferences: StateFlow<AppPreferences> = preferencesDataSource.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppPreferences(),
        )

    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState

    private val allVideosFlow = showHiddenFlow.flatMapLatest { includeHidden ->
        videoRepository.observeAllVideos(includeHidden)
    }

    private data class FilterTuple(
        val viewMode: VideoViewMode,
        val sort: VideoSortOption,
        val query: String,
        val showHidden: Boolean,
        val folderPath: String?,
    )

    private val filterFlow = combine(
        viewModeFlow,
        sortOptionFlow,
        searchQueryFlow,
        showHiddenFlow,
        selectedFolderFlow,
    ) { mode, sort, query, showHidden, folder ->
        FilterTuple(mode, sort, query.trim(), showHidden, folder)
    }

    val uiState: StateFlow<VideoLibraryUiState> = combine(
        filterFlow,
        allVideosFlow,
        videoRepository.observeRecentlyPlayed(limit = 10),
        videoRepository.isScanning,
    ) { filters, allVideos, recent, scanning ->
        val searched = if (filters.query.isNotBlank()) {
            allVideos.filter {
                it.title.contains(filters.query, ignoreCase = true) ||
                    it.folderPath.contains(filters.query, ignoreCase = true)
            }
        } else {
            allVideos
        }

        val folders = searched
            .groupBy { it.folderPath.ifBlank { "/" } }
            .map { (path, items) ->
                VideoFolderSummary(
                    folderPath = path,
                    folderName = File(path).name.ifBlank { path },
                    videoCount = items.size,
                    totalSizeBytes = items.sumOf { it.fileSizeBytes },
                    representativeUri = items.first().uri,
                    isHiddenFolder = items.all { it.isHidden },
                )
            }
            .sortedBy { it.folderName.lowercase() }

        val scopedVideos = if (filters.folderPath != null) {
            searched.filter { it.folderPath.ifBlank { "/" } == filters.folderPath }
        } else {
            searched
        }.sortVideos(filters.sort)

        VideoLibraryUiState(
            videos = scopedVideos,
            recentlyPlayed = recent,
            folders = folders,
            viewMode = filters.viewMode,
            sortOption = filters.sort,
            searchQuery = filters.query,
            showHidden = filters.showHidden,
            selectedFolderPath = filters.folderPath,
            selectedFolderName = filters.folderPath?.let { File(it).name.ifBlank { it } },
            isScanning = scanning,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VideoLibraryUiState(),
    )

    fun setViewMode(mode: VideoViewMode) {
        viewModeFlow.value = mode
        if (mode != VideoViewMode.FOLDERS) {
            selectedFolderFlow.value = null
        }
    }

    fun setSortOption(option: VideoSortOption) {
        sortOptionFlow.value = option
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleShowHidden() {
        showHiddenFlow.value = !showHiddenFlow.value
    }

    fun openFolder(folderPath: String) {
        selectedFolderFlow.value = folderPath
    }

    fun closeFolder() {
        selectedFolderFlow.value = null
    }

    fun scanLibrary() {
        viewModelScope.launch { videoRepository.scanLibrary() }
    }

    fun playVideo(video: VideoItem, fromStart: Boolean = false) {
        viewModelScope.launch {
            val prefs = preferencesDataSource.preferences.first()
            val startPos = if (!fromStart && prefs.rememberVideoPosition) video.lastPositionMs else 0L
            playbackController.playMedia(
                media = PlayableMedia.Video(video),
                startPositionMs = startPos,
                preferredDecoder = prefs.decoderMode,
            )
        }
    }

    fun renameVideo(videoId: String, newTitle: String) {
        viewModelScope.launch { videoRepository.renameVideo(videoId, newTitle) }
    }

    fun toggleVideoHidden(video: VideoItem) {
        viewModelScope.launch { videoRepository.setHidden(video.id, !video.isHidden) }
    }

    fun toggleFolderHidden(folder: VideoFolderSummary) {
        viewModelScope.launch { videoRepository.setFolderHidden(folder.folderPath, !folder.isHiddenFolder) }
    }

    fun deleteVideo(videoId: String) {
        viewModelScope.launch { videoRepository.deleteVideo(videoId) }
    }

    fun resetProgress(videoId: String) {
        viewModelScope.launch { videoRepository.resetPlaybackProgress(videoId) }
    }

    fun togglePlayPause() {
        persistCurrentVideoProgress()
        playbackController.togglePlayPause()
    }

    fun pause() {
        persistCurrentVideoProgress()
        playbackController.pause()
    }

    fun seekTo(positionMs: Long) {
        playbackController.seekTo(positionMs)
        persistCurrentVideoProgress(overridePositionMs = positionMs)
    }

    fun seekBy(deltaMs: Long) {
        playbackController.seekBy(deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)

    fun setDecoderMode(mode: DecoderMode) = playbackController.setDecoderMode(mode)

    fun cycleDecoderMode() {
        val next = when (playbackState.value.decoderMode) {
            DecoderMode.AUTO -> DecoderMode.HARDWARE
            DecoderMode.HARDWARE -> DecoderMode.SOFTWARE
            DecoderMode.SOFTWARE, DecoderMode.MPV -> DecoderMode.AUTO
        }
        playbackController.setDecoderMode(next)
    }

    fun setAspectRatio(ratio: VideoAspectRatio) = playbackController.setAspectRatio(ratio)

    fun cycleAspectRatio() {
        val entries = VideoAspectRatio.entries
        val nextIdx = (entries.indexOf(playbackState.value.aspectRatio) + 1) % entries.size
        playbackController.setAspectRatio(entries[nextIdx])
    }

    fun cycleOrientationMode() {
        val entries = VideoOrientationMode.entries
        val nextIdx = (entries.indexOf(_orientationMode.value) + 1) % entries.size
        _orientationMode.value = entries[nextIdx]
    }

    fun setOrientationMode(mode: VideoOrientationMode) {
        _orientationMode.value = mode
    }

    fun setVolumeBoostPercent(percent: Int) = playbackController.setVolumeBoostPercent(percent)

    fun setBackgroundAudioEnabled(enabled: Boolean) = playbackController.setBackgroundAudioEnabled(enabled)

    fun markAbPointA() = playbackController.setAbLoopPointA(playbackState.value.positionMs)

    fun markAbPointB() = playbackController.setAbLoopPointB(playbackState.value.positionMs)

    fun clearAbLoop() = playbackController.clearAbLoop()

    fun seekToChapter(chapter: VideoChapter) = seekTo(chapter.startTimeMs)

    fun selectTrack(trackId: String) = playbackController.selectTrack(trackId)

    fun disableSubtitles() = playbackController.disableSubtitleTrack()

    fun attachExternalSubtitle(uri: String, fileName: String) {
        val mime = SubtitleTimeShifter.guessMimeType(fileName.ifBlank { uri })
        playbackController.attachExternalSubtitle(
            ExternalSubtitleAttachment(
                uri = uri,
                label = fileName.ifBlank { "外挂字幕" },
                mimeType = mime,
            ),
        )
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        playbackController.setSubtitleDelayMs(playbackState.value.subtitleDelayMs + deltaMs)
    }

    fun resetSubtitleDelay() = playbackController.setSubtitleDelayMs(0L)

    fun adjustAudioDelay(deltaMs: Long) {
        playbackController.setAudioDelayMs(playbackState.value.audioDelayMs + deltaMs)
    }

    fun resetAudioDelay() = playbackController.setAudioDelayMs(0L)

    fun updateSubtitleStyle(style: SubtitleStyle) {
        playbackController.setSubtitleStyle(style)
        viewModelScope.launch { preferencesDataSource.updateSubtitleStyle(style) }
    }

    fun persistCurrentVideoProgress(overridePositionMs: Long? = null) {
        val state = playbackState.value
        val video = (state.currentMedia as? PlayableMedia.Video)?.item ?: return
        val position = overridePositionMs ?: state.positionMs
        val duration = state.durationMs.takeIf { it > 0L } ?: video.durationMs
        viewModelScope.launch {
            videoRepository.savePlaybackProgress(
                videoId = video.id,
                positionMs = position,
                durationMs = duration,
            )
        }
    }

    private fun List<VideoItem>.sortVideos(option: VideoSortOption): List<VideoItem> = when (option) {
        VideoSortOption.DATE_ADDED -> sortedByDescending { it.dateAddedSec }
        VideoSortOption.TITLE -> sortedBy { it.title.lowercase() }
        VideoSortOption.DURATION -> sortedByDescending { it.durationMs }
        VideoSortOption.SIZE -> sortedByDescending { it.fileSizeBytes }
        VideoSortOption.RESOLUTION -> sortedByDescending { it.width.toLong() * it.height.toLong() }
    }
}
