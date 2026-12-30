package com.aether.player.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.player.core.domain.repository.MusicLibraryRepository
import com.aether.player.core.domain.repository.PlaylistRepository
import com.aether.player.core.model.AudioTagEditRequest
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.MusicGroupSummary
import com.aether.player.core.model.MusicSortOption
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.Playlist
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.SleepTimerState
import com.aether.player.core.playerapi.LyricsResolver
import com.aether.player.core.playerapi.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class MusicLibraryTab(val label: String) {
    ALL("全部歌曲"),
    LOSSLESS("无损 / Hi-Res"),
    ALBUMS("专辑"),
    ARTISTS("艺术家"),
    FOLDERS("文件夹"),
    PLAYLISTS("歌单"),
    FAVORITES("我喜欢"),
}

data class MusicLibraryUiState(
    val selectedTab: MusicLibraryTab = MusicLibraryTab.ALL,
    val sortOption: MusicSortOption = MusicSortOption.TITLE,
    val searchQuery: String = "",
    val tracks: List<AudioTrack> = emptyList(),
    val groups: List<MusicGroupSummary> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val selectedGroupTitle: String? = null,
    val selectedPlaylistId: Long? = null,
    val isScanning: Boolean = false,
    val currentPlayingId: String? = null,
    val isPlaying: Boolean = false,
)

@HiltViewModel
class MusicLibraryViewModel @Inject constructor(
    private val musicRepository: MusicLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val playbackController: PlaybackController,
    private val lyricsResolver: LyricsResolver,
) : ViewModel() {

    private val tabFlow = MutableStateFlow(MusicLibraryTab.ALL)
    private val sortFlow = MutableStateFlow(MusicSortOption.TITLE)
    private val queryFlow = MutableStateFlow("")
    private val selectedGroupKeyFlow = MutableStateFlow<String?>(null)
    private val selectedPlaylistIdFlow = MutableStateFlow<Long?>(null)

    private val _lyricsDocument = MutableStateFlow<LyricsDocument?>(null)
    val lyricsDocument: StateFlow<LyricsDocument?> = _lyricsDocument.asStateFlow()

    private val _lyricsUserOffsetMs = MutableStateFlow(0L)
    val lyricsUserOffsetMs: StateFlow<Long> = _lyricsUserOffsetMs.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = playbackController.playbackState
    val sleepTimerState: StateFlow<SleepTimerState> = playbackController.sleepTimerState

    // Queue entries are snapshots. Observe library changes while the player is
    // on screen so the heart also follows edits made outside this screen.
    val favoriteTrackIds: Flow<Set<String>> = musicRepository.observeFavoriteTracks()
        .map { favorites -> favorites.mapTo(mutableSetOf()) { it.id } }
        .flowOn(Dispatchers.Default)

    private val allTracksFlow = musicRepository.observeAllTracks()
    private val playlistsFlow = playlistRepository.observePlaylists()
    private val selectedPlaylistTracksFlow = selectedPlaylistIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else playlistRepository.observePlaylistTracks(id)
    }

    init {
        viewModelScope.launch {
            playbackController.playbackState
                .map { (it.currentMedia as? PlayableMedia.Audio)?.track }
                .distinctUntilChanged { a, b -> a?.id == b?.id }
                .collectLatest { track ->
                    _lyricsDocument.value = null
                    _lyricsUserOffsetMs.value = 0L
                    _lyricsDocument.value = if (track != null) {
                        lyricsResolver.resolve(track)
                    } else {
                        null
                    }
                }
        }
    }

    private data class QueryParams(
        val tab: MusicLibraryTab,
        val sort: MusicSortOption,
        val query: String,
        val groupKey: String?,
        val playlistId: Long?,
    )

    private val paramsFlow = combine(
        tabFlow,
        sortFlow,
        queryFlow,
        selectedGroupKeyFlow,
        selectedPlaylistIdFlow,
    ) { tab, sort, query, groupKey, playlistId ->
        QueryParams(tab, sort, query.trim(), groupKey, playlistId)
    }

    private val playbackSummaryFlow = playbackController.playbackState
        .map { it.currentMedia?.id to it.isPlaying }
        .distinctUntilChanged()

    val uiState: StateFlow<MusicLibraryUiState> = combine(
        paramsFlow,
        allTracksFlow,
        playlistsFlow,
        selectedPlaylistTracksFlow,
        combine(musicRepository.isScanning, playbackSummaryFlow) { s, p -> s to p },
    ) { params, allTracks, playlists, playlistTracks, (scanning, playbackSummary) ->
        val (currentPlayingId, isPlaying) = playbackSummary
        val query = params.query
        val filteredBase = if (query.isNotBlank()) {
            allTracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true)
            }
        } else {
            allTracks
        }

        val groups = when (params.tab) {
            MusicLibraryTab.ALBUMS -> filteredBase
                .groupBy { it.album.ifBlank { "未知专辑" } }
                .map { (album, list) ->
                    MusicGroupSummary(
                        key = album,
                        title = album,
                        subtitle = list.firstOrNull()?.artist?.ifBlank { "群星" } ?: "群星",
                        trackCount = list.size,
                        representativeAlbumId = list.firstOrNull { (it.albumId ?: 0L) > 0L }?.albumId,
                        totalDurationMs = list.sumOf { it.durationMs },
                    )
                }.sortedBy { it.title.lowercase() }

            MusicLibraryTab.ARTISTS -> filteredBase
                .groupBy { it.artist.ifBlank { "未知艺术家" } }
                .map { (artist, list) ->
                    val albumCount = list.map { it.album }.distinct().size
                    MusicGroupSummary(
                        key = artist,
                        title = artist,
                        subtitle = "$albumCount 张专辑",
                        trackCount = list.size,
                        representativeAlbumId = list.firstOrNull { (it.albumId ?: 0L) > 0L }?.albumId,
                        totalDurationMs = list.sumOf { it.durationMs },
                    )
                }.sortedBy { it.title.lowercase() }

            MusicLibraryTab.FOLDERS -> filteredBase
                .groupBy { it.folderPath.ifBlank { "/" } }
                .map { (folder, list) ->
                    MusicGroupSummary(
                        key = folder,
                        title = File(folder).name.ifBlank { folder },
                        subtitle = folder,
                        trackCount = list.size,
                        representativeAlbumId = list.firstOrNull { (it.albumId ?: 0L) > 0L }?.albumId,
                        totalDurationMs = list.sumOf { it.durationMs },
                    )
                }.sortedBy { it.title.lowercase() }

            else -> emptyList()
        }

        val visibleTracks = when {
            params.playlistId != null -> playlistTracks
            params.groupKey != null -> when (params.tab) {
                MusicLibraryTab.ALBUMS -> filteredBase.filter { it.album.ifBlank { "未知专辑" } == params.groupKey }
                MusicLibraryTab.ARTISTS -> filteredBase.filter { it.artist.ifBlank { "未知艺术家" } == params.groupKey }
                MusicLibraryTab.FOLDERS -> filteredBase.filter { it.folderPath.ifBlank { "/" } == params.groupKey }
                else -> filteredBase
            }.sortByOption(params.sort)

            params.tab == MusicLibraryTab.LOSSLESS -> filteredBase
                .filter { it.isLossless || it.isHiRes }
                .sortByOption(params.sort)

            params.tab == MusicLibraryTab.FAVORITES -> filteredBase
                .filter { it.isFavorite }
                .sortByOption(params.sort)

            params.tab == MusicLibraryTab.ALL -> filteredBase.sortByOption(params.sort)
            else -> emptyList()
        }

        val groupTitle = when {
            params.playlistId != null -> playlists.firstOrNull { it.id == params.playlistId }?.name
            params.groupKey != null -> groups.firstOrNull { it.key == params.groupKey }?.title ?: params.groupKey
            else -> null
        }

        MusicLibraryUiState(
            selectedTab = params.tab,
            sortOption = params.sort,
            searchQuery = params.query,
            tracks = visibleTracks,
            groups = groups,
            playlists = playlists,
            selectedGroupTitle = groupTitle,
            selectedPlaylistId = params.playlistId,
            isScanning = scanning,
            currentPlayingId = currentPlayingId,
            isPlaying = isPlaying,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MusicLibraryUiState(),
    )

    fun selectTab(tab: MusicLibraryTab) {
        tabFlow.value = tab
        selectedGroupKeyFlow.value = null
        selectedPlaylistIdFlow.value = null
    }

    fun setSortOption(option: MusicSortOption) {
        sortFlow.value = option
    }

    fun setSearchQuery(query: String) {
        queryFlow.value = query
    }

    fun openGroup(key: String) {
        selectedGroupKeyFlow.value = key
    }

    fun openPlaylist(playlistId: Long) {
        selectedPlaylistIdFlow.value = playlistId
    }

    fun closeSubView() {
        selectedGroupKeyFlow.value = null
        selectedPlaylistIdFlow.value = null
    }

    fun scanLibrary() {
        viewModelScope.launch { musicRepository.scanLibrary() }
    }

    fun playTrackFromCurrentList(index: Int) {
        val list = uiState.value.tracks
        if (index !in list.indices) return
        viewModelScope.launch {
            playbackController.playQueue(
                items = list.map { PlayableMedia.Audio(it) },
                startIndex = index,
            )
        }
    }

    fun playNext(track: AudioTrack) = playbackController.playNext(PlayableMedia.Audio(track))
    fun addToQueue(track: AudioTrack) = playbackController.addToQueue(PlayableMedia.Audio(track))
    fun skipToQueueIndex(index: Int) = playbackController.skipToQueueIndex(index)
    fun removeFromQueue(index: Int) = playbackController.removeFromQueue(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = playbackController.moveQueueItem(fromIndex, toIndex)
    fun clearQueue() = playbackController.clearQueue()

    fun saveCurrentQueueAsPlaylist(name: String) {
        val audioIds = playbackState.value.queue
            .mapNotNull { (it as? PlayableMedia.Audio)?.track?.id }
        if (audioIds.isEmpty()) return
        viewModelScope.launch {
            val playlistId = playlistRepository.createPlaylist(name)
            playlistRepository.addTracksToPlaylist(playlistId, audioIds)
        }
    }

    fun toggleFavorite(track: AudioTrack) {
        viewModelScope.launch {
            musicRepository.setFavorite(track.id, !track.isFavorite)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch { playlistRepository.createPlaylist(name) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            if (selectedPlaylistIdFlow.value == playlistId) {
                selectedPlaylistIdFlow.value = null
            }
            playlistRepository.deletePlaylist(playlistId)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch { playlistRepository.addTrackToPlaylist(playlistId, trackId) }
    }

    fun removeTrackFromActivePlaylist(trackId: String) {
        val playlistId = selectedPlaylistIdFlow.value ?: return
        viewModelScope.launch { playlistRepository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun reorderActivePlaylistTrack(fromIndex: Int, toIndex: Int) {
        val playlistId = selectedPlaylistIdFlow.value ?: return
        viewModelScope.launch { playlistRepository.reorderPlaylistTrack(playlistId, fromIndex, toIndex) }
    }

    suspend fun exportPlaylistM3u8(playlistId: Long): String =
        playlistRepository.exportPlaylistToM3u8(playlistId)

    fun importM3uPlaylist(name: String, content: String) {
        viewModelScope.launch { playlistRepository.importM3uPlaylist(name, content) }
    }

    fun updateTrackTags(trackId: String, edit: AudioTagEditRequest) {
        viewModelScope.launch {
            musicRepository.updateTrackTags(trackId, edit)
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        _lyricsUserOffsetMs.value = (_lyricsUserOffsetMs.value + deltaMs).coerceIn(-15_000L, 15_000L)
    }

    fun resetLyricsOffset() {
        _lyricsUserOffsetMs.value = 0L
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun skipToNext() = playbackController.skipToNext()
    fun skipToPrevious() = playbackController.skipToPrevious()
    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)

    fun cycleRepeatMode() {
        val next = when (playbackState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        playbackController.setRepeatMode(next)
    }

    fun toggleShuffle() {
        playbackController.setShuffleEnabled(!playbackState.value.shuffleEnabled)
    }

    fun startSleepTimerMinutes(minutes: Int) =
        playbackController.startSleepTimer(minutes * 60_000L)

    fun startSleepTimerEndOfTrack() = playbackController.startSleepTimerEndOfTrack()
    fun cancelSleepTimer() = playbackController.cancelSleepTimer()

    private fun List<AudioTrack>.sortByOption(option: MusicSortOption): List<AudioTrack> = when (option) {
        MusicSortOption.TITLE -> sortedBy { it.title.lowercase() }
        MusicSortOption.DATE_ADDED -> sortedByDescending { it.dateAddedSec }
        MusicSortOption.QUALITY -> sortedWith(
            compareByDescending<AudioTrack> { it.isHiRes }
                .thenByDescending { it.isLossless }
                .thenByDescending { it.sampleRateHz }
                .thenByDescending { it.bitDepth },
        )
        MusicSortOption.DURATION -> sortedByDescending { it.durationMs }
    }
}
