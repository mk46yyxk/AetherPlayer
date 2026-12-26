package com.aether.player.feature.video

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFramePercent
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherAdaptiveCard
import com.aether.player.core.designsystem.component.AetherAdaptiveSearchField
import com.aether.player.core.designsystem.component.AetherAlertDialog
import com.aether.player.core.designsystem.component.AetherDropdownMenu
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.AetherSortMenuItem
import com.aether.player.core.designsystem.component.EmptyLibraryState
import com.aether.player.core.designsystem.component.QualityBadge
import com.aether.player.core.designsystem.component.aetherFilterChipBorder
import com.aether.player.core.designsystem.component.aetherFilterChipColors
import com.aether.player.core.designsystem.component.aetherPressScale
import com.aether.player.core.designsystem.component.liquidGlassSurface
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.AetherHdrCyan
import com.aether.player.core.designsystem.theme.LocalFloatingChromeInsets
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.HdrType
import com.aether.player.core.model.VideoItem
import com.aether.player.core.model.VideoSortOption
import com.aether.player.core.model.VideoViewMode
import kotlin.math.roundToInt

@Composable
fun VideoLibraryScreen(
    onOpenVideoPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoLibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val videoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, videoPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var showSortMenu by remember { mutableStateOf(false) }
    var videoForRename by remember { mutableStateOf<VideoItem?>(null) }
    var videoForDetails by remember { mutableStateOf<VideoItem?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted) viewModel.scanLibrary()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && uiState.videos.isEmpty() && uiState.folders.isEmpty()) {
            viewModel.scanLibrary()
        }
    }

    val isGlass = isLiquidGlassStyle
    val chromeInsets = LocalFloatingChromeInsets.current
    val listTopPadding = if (isGlass) chromeInsets.calculateTopPadding() else 0.dp
    val listBottomPadding = chromeInsets.calculateBottomPadding() + 18.dp

    if (!hasPermission) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(top = listTopPadding),
        ) {
            AetherAdaptiveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                solidShape = RoundedCornerShape(20.dp),
                glassShape = RoundedCornerShape(26.dp),
                solidContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                glassIntensity = AetherGlassIntensity.PROMINENT,
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(text = "需要本地视频读取权限", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "授权后即可扫描设备中的 MKV、MP4、WebM、MOV 等全格式视频并生成缩略图。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(onClick = { permissionLauncher.launch(videoPermission) }) {
                        Text("授予视频权限")
                    }
                }
            }
        }
        return
    }

    val videoHeaderControls: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Search + Hidden Toggle + Sort + Scan
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isGlass) 6.dp else 2.dp),
            ) {
                AetherAdaptiveSearchField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = "搜索视频或文件夹",
                    modifier = Modifier.weight(1f),
                )
                AetherGlassIconButton(onClick = viewModel::toggleShowHidden) {
                    Icon(
                        imageVector = if (uiState.showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (uiState.showHidden) "隐藏私密项" else "显示私密项",
                        tint = if (uiState.showHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    AetherGlassIconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "排序")
                    }
                    AetherDropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        VideoSortOption.entries.forEach { opt ->
                            AetherSortMenuItem(
                                label = opt.label,
                                isSelected = uiState.sortOption == opt,
                                onClick = {
                                    viewModel.setSortOption(opt)
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                }
                AetherGlassIconButton(onClick = viewModel::scanLibrary, enabled = !uiState.isScanning) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "扫描视频")
                }
            }

            // View Mode Switcher (Folders / List / Grid)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VideoViewMode.entries.forEach { mode ->
                    val selected = uiState.viewMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.setViewMode(mode) },
                        label = { Text(mode.label) },
                        shape = if (com.aether.player.core.designsystem.theme.isRefractiveGlass)
                            androidx.compose.foundation.shape.CircleShape
                        else androidx.compose.material3.FilterChipDefaults.shape,
                        colors = aetherFilterChipColors(),
                        border = aetherFilterChipBorder(selected),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${uiState.videos.size} 个",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Breadcrumb when inside a folder
            val folderName = uiState.selectedFolderName
            if (folderName != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = viewModel::closeFolder) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回文件夹")
                    }
                    Text(
                        text = folderName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (uiState.isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Continue Watching Carousel (top-level only)
            if (uiState.selectedFolderPath == null && uiState.recentlyPlayed.isNotEmpty() && uiState.searchQuery.isBlank()) {
                Text(
                    text = "继续观看",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(uiState.recentlyPlayed, key = { "recent_${it.id}" }) { video ->
                        RecentVideoCard(
                            video = video,
                            onClick = {
                                viewModel.playVideo(video)
                                onOpenVideoPlayer()
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (isGlass) {
        // Edge-to-edge scrolling video lists so thumbnails & cards glide behind the top Progressive
        // Gaussian Blur header and the floating dynamic Liquid Glass bottom chrome.
        when {
            uiState.viewMode == VideoViewMode.FOLDERS && uiState.selectedFolderPath == null -> {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "video_glass_header") { videoHeaderControls() }
                    if (uiState.folders.isEmpty()) {
                        item(key = "video_empty_folders") {
                            EmptyLibraryState(
                                icon = Icons.Rounded.Movie,
                                title = if (uiState.isScanning) "正在扫描本地视频..." else "暂未发现视频文件",
                                badgeText = "MKV · MP4 · HEVC · AV1 · ASS",
                                description = "将视频放入 Movies 或 Download 目录后刷新，或从文件管理器直接打开。",
                            )
                        }
                    } else {
                        items(uiState.folders, key = { it.folderPath }) { folder ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                VideoFolderRow(
                                    folder = folder,
                                    onClick = { viewModel.openFolder(folder.folderPath) },
                                    onToggleHidden = { viewModel.toggleFolderHidden(folder) },
                                )
                            }
                        }
                    }
                }
            }

            uiState.viewMode == VideoViewMode.GRID -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "video_glass_grid_header", span = { GridItemSpan(2) }) {
                        videoHeaderControls()
                    }
                    if (uiState.videos.isEmpty()) {
                        item(key = "video_grid_empty", span = { GridItemSpan(2) }) {
                            EmptyLibraryState(
                                icon = Icons.Rounded.Movie,
                                title = if (uiState.isScanning) "正在扫描本地视频..." else "暂无视频文件",
                                badgeText = "MKV · 4K HDR · 60fps · ASS",
                                description = "切换“显示私密项”可查看已隐藏的视频文件夹。",
                            )
                        }
                    } else {
                        items(uiState.videos, key = { it.id }) { video ->
                            Box(modifier = Modifier.padding(horizontal = 6.dp)) {
                                VideoGridCard(
                                    video = video,
                                    onClick = {
                                        viewModel.playVideo(video)
                                        onOpenVideoPlayer()
                                    },
                                    onPlayFromStart = {
                                        viewModel.playVideo(video, fromStart = true)
                                        onOpenVideoPlayer()
                                    },
                                    onRename = { videoForRename = video },
                                    onDetails = { videoForDetails = video },
                                    onToggleHidden = { viewModel.toggleVideoHidden(video) },
                                    onDelete = { viewModel.deleteVideo(video.id) },
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "video_glass_list_header") { videoHeaderControls() }
                    if (uiState.videos.isEmpty()) {
                        item(key = "video_list_empty") {
                            EmptyLibraryState(
                                icon = Icons.Rounded.Movie,
                                title = if (uiState.isScanning) "正在扫描本地视频..." else "暂无视频文件",
                                badgeText = "MKV · 4K HDR · 60fps · ASS",
                                description = "切换“显示私密项”可查看已隐藏的视频文件夹。",
                            )
                        }
                    } else {
                        items(uiState.videos, key = { it.id }) { video ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                VideoItemRow(
                                    video = video,
                                    onClick = {
                                        viewModel.playVideo(video)
                                        onOpenVideoPlayer()
                                    },
                                    onPlayFromStart = {
                                        viewModel.playVideo(video, fromStart = true)
                                        onOpenVideoPlayer()
                                    },
                                    onRename = { videoForRename = video },
                                    onDetails = { videoForDetails = video },
                                    onToggleHidden = { viewModel.toggleVideoHidden(video) },
                                    onDelete = { viewModel.deleteVideo(video.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            videoHeaderControls()

            when {
                uiState.viewMode == VideoViewMode.FOLDERS && uiState.selectedFolderPath == null -> {
                    if (uiState.folders.isEmpty()) {
                        EmptyLibraryState(
                            icon = Icons.Rounded.Movie,
                            title = if (uiState.isScanning) "正在扫描本地视频..." else "暂未发现视频文件",
                            badgeText = "MKV · MP4 · HEVC · AV1 · ASS",
                            description = "将视频放入 Movies 或 Download 目录后刷新，或从文件管理器直接打开。",
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(uiState.folders, key = { it.folderPath }) { folder ->
                                VideoFolderRow(
                                    folder = folder,
                                    onClick = { viewModel.openFolder(folder.folderPath) },
                                    onToggleHidden = { viewModel.toggleFolderHidden(folder) },
                                )
                            }
                        }
                    }
                }

                uiState.videos.isEmpty() -> {
                    EmptyLibraryState(
                        icon = Icons.Rounded.Movie,
                        title = if (uiState.isScanning) "正在扫描本地视频..." else "暂无视频文件",
                        badgeText = "MKV · 4K HDR · 60fps · ASS",
                        description = "切换“显示私密项”可查看已隐藏的视频文件夹。",
                    )
                }

                uiState.viewMode == VideoViewMode.GRID -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = listBottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(uiState.videos, key = { it.id }) { video ->
                            VideoGridCard(
                                video = video,
                                onClick = {
                                    viewModel.playVideo(video)
                                    onOpenVideoPlayer()
                                },
                                onPlayFromStart = {
                                    viewModel.playVideo(video, fromStart = true)
                                    onOpenVideoPlayer()
                                },
                                onRename = { videoForRename = video },
                                onDetails = { videoForDetails = video },
                                onToggleHidden = { viewModel.toggleVideoHidden(video) },
                                onDelete = { viewModel.deleteVideo(video.id) },
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = listBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.videos, key = { it.id }) { video ->
                            VideoItemRow(
                                video = video,
                                onClick = {
                                    viewModel.playVideo(video)
                                    onOpenVideoPlayer()
                                },
                                onPlayFromStart = {
                                    viewModel.playVideo(video, fromStart = true)
                                    onOpenVideoPlayer()
                                },
                                onRename = { videoForRename = video },
                                onDetails = { videoForDetails = video },
                                onToggleHidden = { viewModel.toggleVideoHidden(video) },
                                onDelete = { viewModel.deleteVideo(video.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    videoForRename?.let { video ->
        var title by remember(video.id) { mutableStateOf(video.title) }
        AetherAlertDialog(
            onDismissRequest = { videoForRename = null },
            title = { Text("重命名视频") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameVideo(video.id, title)
                        videoForRename = null
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { videoForRename = null }) { Text("取消") }
            },
        )
    }

    videoForDetails?.let { video ->
        AetherAlertDialog(
            onDismissRequest = { videoForDetails = null },
            title = { Text("视频媒体详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("标题：${video.title}", style = MaterialTheme.typography.bodyMedium)
                    Text("路径：${video.filePath}", style = MaterialTheme.typography.bodyMedium)
                    Text("分辨率：${video.width} × ${video.height} (${video.resolutionBadge.ifBlank { "--" }})", style = MaterialTheme.typography.bodyMedium)
                    Text("帧率：${if (video.frameRate > 0f) "${video.frameRate.roundToInt()} fps" else "--"}", style = MaterialTheme.typography.bodyMedium)
                    Text("编码：视频 ${video.videoCodec.ifBlank { "--" }} · 音频 ${video.audioCodec.ifBlank { "--" }}", style = MaterialTheme.typography.bodyMedium)
                    Text("动态范围：${video.hdrType.name}", style = MaterialTheme.typography.bodyMedium)
                    Text("时长：${MediaFormatters.formatDuration(video.durationMs)} · 大小：${MediaFormatters.formatFileSize(video.fileSizeBytes)}", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { videoForDetails = null }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun RecentVideoCard(
    video: VideoItem,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(video.uri) {
        ImageRequest.Builder(context).data(video.uri).videoFramePercent(0.15).build()
    }
    val interactionSource = remember { MutableInteractionSource() }
    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 14.dp)
    Column(
        modifier = Modifier
            .width(156.dp)
            .then(launchModifier)
            .aetherPressScale(interactionSource, pressedScale = 0.965f)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = {
                    captureLaunchOrigin()
                    onClick()
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black),
        ) {
            AsyncImage(model = request, contentDescription = video.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (video.watchedFraction > 0.01f) {
                LinearProgressIndicator(
                    progress = { video.watchedFraction },
                    modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = video.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun VideoFolderRow(
    folder: VideoFolderSummary,
    onClick: () -> Unit,
    onToggleHidden: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    AetherAdaptiveCard(
        modifier = Modifier.fillMaxWidth(),
        solidShape = RoundedCornerShape(16.dp),
        glassShape = RoundedCornerShape(22.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 14.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(folder.folderName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (folder.isHiddenFolder) QualityBadge(text = "已隐藏")
                }
                Text(
                    text = "${folder.videoCount} 个视频 · ${MediaFormatters.formatFileSize(folder.totalSizeBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "文件夹操作")
                }
                AetherDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (folder.isHiddenFolder) "取消隐藏文件夹" else "设为私密隐藏文件夹") },
                        onClick = {
                            menuOpen = false
                            onToggleHidden()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoGridCard(
    video: VideoItem,
    onClick: () -> Unit,
    onPlayFromStart: () -> Unit,
    onRename: () -> Unit,
    onDetails: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val thumbRequest = remember(video.uri) {
        ImageRequest.Builder(context).data(video.uri).videoFramePercent(0.15).build()
    }
    var menuOpen by remember { mutableStateOf(false) }
    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 20.dp)

    AetherAdaptiveCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(launchModifier),
        solidShape = RoundedCornerShape(14.dp),
        glassShape = RoundedCornerShape(22.dp),
        onClick = {
            captureLaunchOrigin()
            onClick()
        },
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                AsyncImage(model = thumbRequest, contentDescription = video.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                ) {
                    Text(
                        text = MediaFormatters.formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                if (video.watchedFraction > 0.01f) {
                    LinearProgressIndicator(
                        progress = { video.watchedFraction },
                        modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(video.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (video.resolutionBadge.isNotBlank()) QualityBadge(text = video.resolutionBadge)
                        if (video.hdrType != HdrType.SDR) {
                            QualityBadge(text = video.hdrType.name.replace('_', ' '), containerColor = AetherHdrCyan.copy(alpha = 0.2f), contentColor = AetherHdrCyan)
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "操作")
                    }
                    VideoItemContextMenu(
                        expanded = menuOpen,
                        isHidden = video.isHidden,
                        onDismiss = { menuOpen = false },
                        onPlayFromStart = {
                            captureLaunchOrigin()
                            onPlayFromStart()
                        },
                        onDetails = onDetails,
                        onRename = onRename,
                        onToggleHidden = onToggleHidden,
                        onDelete = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoItemRow(
    video: VideoItem,
    onClick: () -> Unit,
    onPlayFromStart: () -> Unit,
    onRename: () -> Unit,
    onDetails: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val thumbRequest = remember(video.uri) {
        ImageRequest.Builder(context)
            .data(video.uri)
            .videoFramePercent(0.15)
            .build()
    }
    var menuOpen by remember { mutableStateOf(false) }
    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 18.dp)

    AetherAdaptiveCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(launchModifier),
        solidShape = RoundedCornerShape(16.dp),
        glassShape = RoundedCornerShape(22.dp),
        onClick = {
            captureLaunchOrigin()
            onClick()
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(134.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black),
            ) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = MediaFormatters.formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                if (video.watchedFraction > 0.01f) {
                    LinearProgressIndicator(
                        progress = { video.watchedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter),
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (video.resolutionBadge.isNotBlank()) QualityBadge(text = video.resolutionBadge)
                    if (video.hdrType != HdrType.SDR) {
                        QualityBadge(
                            text = video.hdrType.name.replace('_', ' '),
                            containerColor = AetherHdrCyan.copy(alpha = 0.2f),
                            contentColor = AetherHdrCyan,
                        )
                    }
                    if (video.frameRate >= 23f) {
                        QualityBadge(text = "${video.frameRate.roundToInt()}fps")
                    }
                    if (video.videoCodec.isNotBlank()) QualityBadge(text = video.videoCodec)
                    if (video.isHidden) QualityBadge(text = "私密")
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOf(
                        MediaFormatters.formatFileSize(video.fileSizeBytes),
                        video.audioCodec.takeIf { it.isNotBlank() },
                    ).filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "视频操作")
                }
                VideoItemContextMenu(
                    expanded = menuOpen,
                    isHidden = video.isHidden,
                    onDismiss = { menuOpen = false },
                    onPlayFromStart = {
                        captureLaunchOrigin()
                        onPlayFromStart()
                    },
                    onDetails = onDetails,
                    onRename = onRename,
                    onToggleHidden = onToggleHidden,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun VideoItemContextMenu(
    expanded: Boolean,
    isHidden: Boolean,
    onDismiss: () -> Unit,
    onPlayFromStart: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: () -> Unit,
) {
    AetherDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("从头播放") },
            leadingIcon = { Icon(Icons.Rounded.Replay, contentDescription = null) },
            onClick = {
                onDismiss()
                onPlayFromStart()
            },
        )
        DropdownMenuItem(
            text = { Text("视频详情") },
            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
            onClick = {
                onDismiss()
                onDetails()
            },
        )
        DropdownMenuItem(
            text = { Text("重命名") },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            onClick = {
                onDismiss()
                onRename()
            },
        )
        DropdownMenuItem(
            text = { Text(if (isHidden) "取消隐藏" else "设为私密隐藏") },
            leadingIcon = { Icon(if (isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = null) },
            onClick = {
                onDismiss()
                onToggleHidden()
            },
        )
        DropdownMenuItem(
            text = { Text("删除") },
            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            onClick = {
                onDismiss()
                onDelete()
            },
        )
    }
}
