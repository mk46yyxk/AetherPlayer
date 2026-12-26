package com.aether.player.feature.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.common.text.TextCharsetDecoder
import com.aether.player.core.designsystem.component.AetherAdaptiveCard
import com.aether.player.core.designsystem.component.AetherAdaptiveSearchField
import com.aether.player.core.designsystem.component.AetherAlertDialog
import com.aether.player.core.designsystem.component.AetherDropdownMenu
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.AetherModalBottomSheet
import com.aether.player.core.designsystem.component.AetherSortMenuItem
import com.aether.player.core.designsystem.component.AppleLiquidGlassBox
import com.aether.player.core.designsystem.component.AudioQualityMicroBadge
import com.aether.player.core.designsystem.component.EmptyLibraryState
import com.aether.player.core.designsystem.component.LocalBackdropState
import com.aether.player.core.designsystem.component.QualityBadge
import com.aether.player.core.designsystem.component.aetherBackdropSource
import com.aether.player.core.designsystem.component.aetherFilterChipBorder
import com.aether.player.core.designsystem.component.aetherFilterChipColors
import com.aether.player.core.designsystem.component.aetherPressScale
import com.aether.player.core.designsystem.component.liquidGlassSurface
import com.aether.player.core.designsystem.component.rememberAetherBackdropState
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.AetherHdrCyan
import com.aether.player.core.designsystem.theme.AetherHiResGold
import com.aether.player.core.designsystem.theme.LocalFloatingChromeInsets
import com.aether.player.core.designsystem.theme.LocalHazeState
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import androidx.compose.runtime.CompositionLocalProvider
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.aether.player.core.model.AudioTagEditRequest
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.MusicGroupSummary
import com.aether.player.core.model.MusicSortOption
import com.aether.player.core.model.Playlist
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicLibraryScreen(
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MusicLibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var showSortMenu by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackForPlaylistPicker by remember { mutableStateOf<AudioTrack?>(null) }
    var trackForTagEdit by remember { mutableStateOf<AudioTrack?>(null) }
    var pendingExportPlaylistId by remember { mutableStateOf<Long?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted) viewModel.scanLibrary()
    }

    val importM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
            val text = TextCharsetDecoder.decode(bytes)
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                ?.ifBlank { "导入歌单" } ?: "导入歌单"
            viewModel.importM3uPlaylist(name, text)
        }
    }

    val exportM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        val playlistId = pendingExportPlaylistId ?: return@rememberLauncherForActivityResult
        pendingExportPlaylistId = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val m3u8 = viewModel.exportPlaylistM3u8(playlistId)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(m3u8.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && uiState.tracks.isEmpty() && uiState.groups.isEmpty()) {
            viewModel.scanLibrary()
        }
    }

    val isGlass = isLiquidGlassStyle
    val chromeInsets = LocalFloatingChromeInsets.current
    val listTopPadding = if (isGlass) chromeInsets.calculateTopPadding() else 0.dp
    val listBottomPadding = chromeInsets.calculateBottomPadding() + 18.dp
    val trackListState = rememberLazyListState()
    val locateFabHaze = rememberHazeState()
    val locateFabBackdrop = rememberAetherBackdropState()

    val currentTrackListIndex = remember(uiState.tracks, uiState.currentPlayingId) {
        val playingId = uiState.currentPlayingId
        if (playingId == null) -1 else uiState.tracks.indexOfFirst { it.id == playingId }
    }

    val headerControls: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Search + Sort + Refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isGlass) 8.dp else 4.dp),
            ) {
                AetherAdaptiveSearchField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = "搜索歌曲、艺术家、专辑",
                    modifier = Modifier.weight(1f),
                )

                Box {
                    AetherGlassIconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "排序")
                    }
                    AetherDropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        MusicSortOption.entries.forEach { option ->
                            AetherSortMenuItem(
                                label = option.label,
                                isSelected = uiState.sortOption == option,
                                onClick = {
                                    viewModel.setSortOption(option)
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                }

                AetherGlassIconButton(
                    onClick = viewModel::scanLibrary,
                    enabled = !uiState.isScanning,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "重新扫描")
                }
            }

            // Category Tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MusicLibraryTab.entries) { tab ->
                    val selected = uiState.selectedTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab) },
                        label = { Text(tab.label) },
                        shape = if (com.aether.player.core.designsystem.theme.isRefractiveGlass)
                            androidx.compose.foundation.shape.CircleShape
                        else androidx.compose.material3.FilterChipDefaults.shape,
                        colors = aetherFilterChipColors(),
                        border = aetherFilterChipBorder(selected),
                    )
                }
            }

            // Sub-view breadcrumb header when viewing an Album / Artist / Folder / Playlist
            val groupTitle = uiState.selectedGroupTitle
            if (groupTitle != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = viewModel::closeSubView) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回分类")
                    }
                    Text(
                        text = groupTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val activePlaylistId = uiState.selectedPlaylistId
                    if (activePlaylistId != null) {
                        IconButton(
                            onClick = {
                                pendingExportPlaylistId = activePlaylistId
                                exportM3uLauncher.launch("$groupTitle.m3u8")
                            },
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = "导出 M3U8")
                        }
                    }
                }
            }

            if (uiState.tracks.isNotEmpty() &&
                !(uiState.selectedTab == MusicLibraryTab.PLAYLISTS && uiState.selectedPlaylistId == null) &&
                !((uiState.selectedTab == MusicLibraryTab.ALBUMS ||
                    uiState.selectedTab == MusicLibraryTab.ARTISTS ||
                    uiState.selectedTab == MusicLibraryTab.FOLDERS) && uiState.selectedGroupTitle == null)
            ) {
                // Clean quick shuffle + count bar across both Liquid Glass & Solid styles
                val (shuffleLaunchModifier, captureShuffleOrigin) = rememberWindowLaunchAnchor(cornerRadius = 24.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .then(shuffleLaunchModifier)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                if (uiState.tracks.isNotEmpty()) {
                                    captureShuffleOrigin()
                                    viewModel.toggleShuffle()
                                    viewModel.playTrackFromCurrentList(0)
                                    onOpenNowPlaying()
                                }
                            }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "随机播放全部",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "${uiState.tracks.size}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (uiState.isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (!hasPermission) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(top = listTopPadding),
        ) {
            PermissionPromptCard(
                title = "需要本地音频读取权限",
                description = "授权后即可自动扫描设备中的 FLAC、ALAC、WAV、MP3、CUE 整轨等无损与高清音乐文件。",
                buttonText = "授予音频权限",
                onGrantClick = { permissionLauncher.launch(audioPermission) },
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    if (isGlass) {
        // Full-bleed edge-to-edge scrolling LazyColumn so album covers & songs scroll directly
        // behind the top Progressive Gaussian Blur header and the bottom dynamic Liquid Glass capsules.
        Box(modifier = modifier.fillMaxSize()) {
            when {
                uiState.selectedTab == MusicLibraryTab.PLAYLISTS && uiState.selectedPlaylistId == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = listTopPadding),
                    ) {
                        headerControls()
                        PlaylistsSection(
                            playlists = uiState.playlists,
                            onCreateClick = { showCreatePlaylistDialog = true },
                            onImportM3uClick = { importM3uLauncher.launch(arrayOf("*/*")) },
                            onOpenPlaylist = viewModel::openPlaylist,
                            onExportPlaylist = { playlist ->
                                pendingExportPlaylistId = playlist.id
                                exportM3uLauncher.launch("${playlist.name}.m3u8")
                            },
                            onDeletePlaylist = viewModel::deletePlaylist,
                        )
                    }
                }

                (uiState.selectedTab == MusicLibraryTab.ALBUMS ||
                    uiState.selectedTab == MusicLibraryTab.ARTISTS ||
                    uiState.selectedTab == MusicLibraryTab.FOLDERS) && uiState.selectedGroupTitle == null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
                    ) {
                        item(key = "glass_header_controls") { headerControls() }
                        if (uiState.groups.isEmpty()) {
                            item(key = "empty_groups") {
                                EmptyLibraryState(
                                    icon = Icons.Rounded.Album,
                                    title = "暂无分类内容",
                                    description = "扫描本地音频后将自动按专辑、艺术家与文件夹归类。",
                                )
                            }
                        } else {
                            items(uiState.groups, key = { it.key }) { group ->
                                GroupSummaryRow(
                                    tab = uiState.selectedTab,
                                    group = group,
                                    onClick = { viewModel.openGroup(group.key) },
                                )
                            }
                        }
                    }
                }

                else -> {
                    val isInsidePlaylist = uiState.selectedPlaylistId != null
                    LazyColumn(
                        state = trackListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .aetherBackdropSource(locateFabBackdrop)
                            .hazeSource(state = locateFabHaze)
                            .background(MaterialTheme.colorScheme.background),
                        contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
                    ) {
                        item(key = "glass_header_controls") { headerControls() }
                        if (uiState.tracks.isEmpty()) {
                            item(key = "empty_tracks") {
                                EmptyLibraryState(
                                    icon = Icons.Rounded.GraphicEq,
                                    title = if (uiState.isScanning) "正在扫描无损音乐..." else "暂未发现音频文件",
                                    badgeText = "FLAC · ALAC · WAV · CUE · Hi-Res",
                                    description = "将无损音乐或 .cue 分轨镜像放入设备后点击刷新即可导入。",
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = uiState.tracks,
                                key = { _, track -> track.id },
                            ) { index, track ->
                                val isCurrent = track.id == uiState.currentPlayingId
                                AudioTrackRow(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isInsidePlaylist = isInsidePlaylist,
                                    canMoveUp = isInsidePlaylist && index > 0,
                                    canMoveDown = isInsidePlaylist && index < uiState.tracks.lastIndex,
                                    onClick = {
                                        viewModel.playTrackFromCurrentList(index)
                                        onOpenNowPlaying()
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(track) },
                                    onPlayNext = { viewModel.playNext(track) },
                                    onAddToQueue = { viewModel.addToQueue(track) },
                                    onAddToPlaylist = { trackForPlaylistPicker = track },
                                    onEditTags = { trackForTagEdit = track },
                                    onRemoveFromPlaylist = { viewModel.removeTrackFromActivePlaylist(track.id) },
                                    onMoveUp = { viewModel.reorderActivePlaylistTrack(index, index - 1) },
                                    onMoveDown = { viewModel.reorderActivePlaylistTrack(index, index + 1) },
                                )
                            }
                        }
                    }

                    // Floating Circular Apple Liquid Glass Water-Droplet Locate Orb (◎)
                    if (currentTrackListIndex >= 0) {
                        CompositionLocalProvider(
                            LocalHazeState provides locateFabHaze,
                            LocalBackdropState provides locateFabBackdrop,
                        ) {
                            AetherGlassIconButton(
                                onClick = {
                                    scope.launch {
                                        trackListState.animateScrollToItem(currentTrackListIndex + 1)
                                    }
                                },
                                size = 50.dp,
                                intensity = AetherGlassIntensity.PROMINENT,
                                useDynamicBackdrop = true,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(
                                        end = 16.dp,
                                        bottom = chromeInsets.calculateBottomPadding() + 8.dp,
                                    ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = "定位当前播放歌曲",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            headerControls()

            // Main Body: Playlists / Groups / Track list
            when {
                uiState.selectedTab == MusicLibraryTab.PLAYLISTS && uiState.selectedPlaylistId == null -> {
                    PlaylistsSection(
                        playlists = uiState.playlists,
                        onCreateClick = { showCreatePlaylistDialog = true },
                        onImportM3uClick = { importM3uLauncher.launch(arrayOf("*/*")) },
                        onOpenPlaylist = viewModel::openPlaylist,
                        onExportPlaylist = { playlist ->
                            pendingExportPlaylistId = playlist.id
                            exportM3uLauncher.launch("${playlist.name}.m3u8")
                        },
                        onDeletePlaylist = viewModel::deletePlaylist,
                    )
                }

                (uiState.selectedTab == MusicLibraryTab.ALBUMS ||
                    uiState.selectedTab == MusicLibraryTab.ARTISTS ||
                    uiState.selectedTab == MusicLibraryTab.FOLDERS) && uiState.selectedGroupTitle == null -> {
                    if (uiState.groups.isEmpty()) {
                        EmptyLibraryState(
                            icon = Icons.Rounded.Album,
                            title = "暂无分类内容",
                            description = "扫描本地音频后将自动按专辑、艺术家与文件夹归类。",
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = listBottomPadding),
                        ) {
                            items(uiState.groups, key = { it.key }) { group ->
                                GroupSummaryRow(
                                    tab = uiState.selectedTab,
                                    group = group,
                                    onClick = { viewModel.openGroup(group.key) },
                                )
                            }
                        }
                    }
                }

                uiState.tracks.isEmpty() -> {
                    EmptyLibraryState(
                        icon = Icons.Rounded.GraphicEq,
                        title = if (uiState.isScanning) "正在扫描无损音乐..." else "暂未发现音频文件",
                        badgeText = "FLAC · ALAC · WAV · CUE · Hi-Res",
                        description = "将无损音乐或 .cue 分轨镜像放入设备后点击刷新即可导入。",
                    )
                }

                else -> {
                    val isInsidePlaylist = uiState.selectedPlaylistId != null
                    LazyColumn(
                        state = trackListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                    ) {
                        itemsIndexed(
                            items = uiState.tracks,
                            key = { _, track -> track.id },
                        ) { index, track ->
                            val isCurrent = track.id == uiState.currentPlayingId
                            AudioTrackRow(
                                track = track,
                                isCurrent = isCurrent,
                                isInsidePlaylist = isInsidePlaylist,
                                canMoveUp = isInsidePlaylist && index > 0,
                                canMoveDown = isInsidePlaylist && index < uiState.tracks.lastIndex,
                                onClick = {
                                    viewModel.playTrackFromCurrentList(index)
                                    onOpenNowPlaying()
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(track) },
                                onPlayNext = { viewModel.playNext(track) },
                                onAddToQueue = { viewModel.addToQueue(track) },
                                onAddToPlaylist = { trackForPlaylistPicker = track },
                                onEditTags = { trackForTagEdit = track },
                                onRemoveFromPlaylist = { viewModel.removeTrackFromActivePlaylist(track.id) },
                                onMoveUp = { viewModel.reorderActivePlaylistTrack(index, index - 1) },
                                onMoveDown = { viewModel.reorderActivePlaylistTrack(index, index + 1) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name ->
                viewModel.createPlaylist(name)
                showCreatePlaylistDialog = false
            },
        )
    }

    trackForPlaylistPicker?.let { track ->
        AetherModalBottomSheet(onDismissRequest = { trackForPlaylistPicker = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("添加到歌单", style = MaterialTheme.typography.titleMedium)
                if (uiState.playlists.isEmpty()) {
                    Text(
                        text = "还没有自定义歌单，先创建一个吧。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            trackForPlaylistPicker = null
                            showCreatePlaylistDialog = true
                        },
                    ) { Text("新建歌单") }
                } else {
                    uiState.playlists.forEach { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addTrackToPlaylist(playlist.id, track.id)
                                    trackForPlaylistPicker = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(playlist.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(
                                "${playlist.trackCount} 首",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    trackForTagEdit?.let { track ->
        AudioTagEditorDialog(
            track = track,
            onDismiss = { trackForTagEdit = null },
            onSave = { edit ->
                viewModel.updateTrackTags(track.id, edit)
                trackForTagEdit = null
            },
        )
    }
}

@Composable
private fun PlaylistsSection(
    playlists: List<Playlist>,
    onCreateClick: () -> Unit,
    onImportM3uClick: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onExportPlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(onClick = onCreateClick, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("新建歌单")
            }
            OutlinedButton(onClick = onImportM3uClick, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("导入 M3U")
            }
        }

        if (playlists.isEmpty()) {
            EmptyLibraryState(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                title = "暂无自定义歌单",
                badgeText = "支持 .m3u / .m3u8 导入导出",
                description = "点击上方“新建歌单”整理你喜欢的无损专辑，或导入第三方歌单文件。",
            )
        } else {
            val chromeInsets = LocalFloatingChromeInsets.current
            val isGlass = isLiquidGlassStyle
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = chromeInsets.calculateBottomPadding() + 18.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    AetherAdaptiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenPlaylist(playlist.id) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${playlist.trackCount} 首曲目",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onExportPlaylist(playlist) }) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = "导出 M3U8")
                            }
                            IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "删除歌单")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSummaryRow(
    tab: MusicLibraryTab,
    group: MusicGroupSummary,
    onClick: () -> Unit,
) {
    val fallbackIcon = when (tab) {
        MusicLibraryTab.ALBUMS -> Icons.Rounded.Album
        MusicLibraryTab.ARTISTS -> Icons.Rounded.Person
        else -> Icons.Rounded.Folder
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(fallbackIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            val albumId = group.representativeAlbumId
            if (tab == MusicLibraryTab.ALBUMS && albumId != null && albumId > 0L) {
                AsyncImage(
                    model = "content://media/external/audio/albumart/$albumId",
                    contentDescription = group.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${group.subtitle} · ${group.trackCount} 首 · ${MediaFormatters.formatDuration(group.totalDurationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AudioTrackRow(
    track: AudioTrack,
    isCurrent: Boolean,
    isInsidePlaylist: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditTags: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isGlass = isLiquidGlassStyle
    val rowInteraction = remember { MutableInteractionSource() }
    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 18.dp)

    val containerColor = when {
        isGlass && isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
        isGlass -> androidx.compose.ui.graphics.Color.Transparent
        isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(launchModifier)
            .aetherPressScale(rowInteraction, pressedScale = 0.98f)
            .background(containerColor)
            .clickable(
                interactionSource = rowInteraction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = {
                    captureLaunchOrigin()
                    onClick()
                },
            )
            .padding(start = 16.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val albumId = track.albumId
            if (albumId != null && albumId > 0L) {
                AsyncImage(
                    model = "content://media/external/audio/albumart/$albumId",
                    contentDescription = track.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (track.cueStartMs != null) {
                    AudioQualityMicroBadge(
                        text = "CUE",
                        isHiRes = false,
                        isLossless = true,
                    )
                }
                if (track.compactQualityBadge.isNotBlank()) {
                    AudioQualityMicroBadge(
                        text = track.compactQualityBadge,
                        isHiRes = track.isHiRes,
                        isLossless = track.isLossless,
                    )
                }
                val subtitle = listOf(track.artist, track.album)
                    .filter { it.isNotBlank() }
                    .joinToString(" - ")
                    .ifBlank { "未知艺术家" }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }

        Text(
            text = MediaFormatters.formatDuration(track.durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, end = 2.dp),
        )

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "收藏",
                tint = if (track.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            AetherDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("下一首播放") },
                    leadingIcon = { Icon(Icons.Rounded.SkipNext, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text("加入播放队列") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    },
                )
                DropdownMenuItem(
                    text = { Text("添加到歌单") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    },
                )
                DropdownMenuItem(
                    text = { Text("编辑音频标签 (TagLib)") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onEditTags()
                    },
                )
                if (canMoveUp) {
                    DropdownMenuItem(
                        text = { Text("在歌单中上移") },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onMoveUp()
                        },
                    )
                }
                if (canMoveDown) {
                    DropdownMenuItem(
                        text = { Text("在歌单中下移") },
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onMoveDown()
                        },
                    )
                }
                if (isInsidePlaylist) {
                    DropdownMenuItem(
                        text = { Text("从当前歌单移除") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylist()
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun AudioTagEditorDialog(
    track: AudioTrack,
    onDismiss: () -> Unit,
    onSave: (AudioTagEditRequest) -> Unit,
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var year by remember(track.id) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
    var trackNum by remember(track.id) { mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "") }

    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑音频标签 (TagLib)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("艺术家") }, singleLine = true)
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("专辑") }, singleLine = true)
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("流派") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it.filter(Char::isDigit).take(4) },
                        label = { Text("年份") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = trackNum,
                        onValueChange = { trackNum = it.filter(Char::isDigit).take(3) },
                        label = { Text("音轨号") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        AudioTagEditRequest(
                            title = title,
                            artist = artist,
                            album = album,
                            genre = genre,
                            year = year.toIntOrNull() ?: 0,
                            trackNumber = trackNum.toIntOrNull() ?: 0,
                        ),
                    )
                },
            ) { Text("写入保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建歌单") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("输入歌单名称") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.ifBlank { "新建歌单" }) }) { Text("创建") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun PermissionPromptCard(
    title: String,
    description: String,
    buttonText: String,
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AetherAdaptiveCard(
        modifier = modifier.fillMaxWidth(),
        solidShape = RoundedCornerShape(20.dp),
        glassShape = RoundedCornerShape(26.dp),
        solidContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        glassIntensity = AetherGlassIntensity.PROMINENT,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onGrantClick) {
                Text(buttonText)
            }
        }
    }
}
