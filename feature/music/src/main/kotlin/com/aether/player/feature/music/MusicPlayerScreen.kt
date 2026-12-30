package com.aether.player.feature.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherAlertDialog
import com.aether.player.core.designsystem.component.AetherModalBottomSheet
import com.aether.player.core.designsystem.component.LocalBackdropState
import com.aether.player.core.designsystem.component.LocalMenuBackdrop
import com.aether.player.core.designsystem.component.aetherBackdropSource
import com.aether.player.core.designsystem.component.aetherFilterChipBorder
import com.aether.player.core.designsystem.component.aetherFilterChipColors
import com.aether.player.core.designsystem.component.rememberAetherBackdropState
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.LocalHazeState
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.AudioSignalPath
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.SleepTimerState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MusicPlayerScreen(
    onBack: () -> Unit,
    onOpenDspControl: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MusicLibraryViewModel = hiltViewModel(),
) {
    val playback = viewModel.playbackState.collectAsStateWithLifecycle()
    val state by playback
    val lyricsDoc by viewModel.lyricsDocument.collectAsStateWithLifecycle()
    val lyricsUserOffsetMs by viewModel.lyricsUserOffsetMs.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerState.collectAsStateWithLifecycle()

    val currentAudio = remember(playback) {
        derivedStateOf { (playback.value.currentMedia as? PlayableMedia.Audio)?.track }
    }.value

    var showLyricsView by rememberSaveable { mutableStateOf(false) }
    var lyricsFontSizeSp by rememberSaveable { mutableFloatStateOf(20f) }
    var showSignalPathDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }

    val artwork = rememberAlbumBackdrop(currentAudio?.albumId)
    val ink by animateColorAsState(
        lyricHighlight(artwork?.accent ?: MaterialTheme.colorScheme.primary, LocalIsDarkTheme.current),
        animationSpec = tween(480), label = "playerInk",
    )
    var showLyricsSettings by remember { mutableStateOf(false) }
    var centerLyrics by rememberSaveable { mutableStateOf(true) }
    BackHandler(enabled = showLyricsView) { showLyricsView = false }

    val playerContent: @Composable () -> Unit = {
        SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = showLyricsView,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    // Keep the shared cover and controls in flight while unrelated
                    // labels fade through. Crossfading the labels superimposes text.
                    val enter = fadeIn(tween(215, delayMillis = 115, easing = LinearOutSlowInEasing))
                    (enter togetherWith fadeOut(tween(110, easing = LinearEasing))).using(null)
                },
                label = "playerMode",
            ) { lyrics ->
                val motion = remember(this) { PlayerTransition(this@SharedTransitionLayout, this) }
                CompositionLocalProvider(LocalPlayerTransition provides motion) {
                    val cover: @Composable (Modifier) -> Unit = { bounds ->
                        PlayerArtwork(currentAudio?.albumId, currentAudio?.album, bounds.playerElement(PlayerElement.Cover))
                    }
                    if (lyrics) {
                        FullscreenLyrics(
                            playback = playback,
                            viewModel = viewModel,
                            ink = ink,
                            artwork = cover,
                            document = lyricsDoc,
                            userOffsetMs = lyricsUserOffsetMs,
                            fontSizeSp = lyricsFontSizeSp,
                            centered = centerLyrics,
                            onClose = { showLyricsView = false },
                            onSettings = { showLyricsSettings = true },
                            onQueue = { showQueueSheet = true },
                        )
                    } else {
                        NowPlaying(
                            state = state,
                            viewModel = viewModel,
                            document = lyricsDoc,
                            userOffsetMs = lyricsUserOffsetMs,
                            timer = sleepTimer,
                            ink = ink,
                            artwork = cover,
                            onBack = onBack,
                            onOpenLyrics = { showLyricsView = true },
                            onInspect = { showSignalPathDialog = true },
                            onOpenDsp = onOpenDspControl,
                            onTimer = { showSleepTimerSheet = true },
                            onSpeed = { showSpeedSheet = true },
                            onEdit = { showTagEditor = true },
                            onQueue = { showQueueSheet = true },
                        )
                    }
                }
            }
        }
    }

    val playerBackdropState = if (isLiquidGlassStyle) rememberAetherBackdropState(overArtwork = true) else null
    Box(modifier.fillMaxSize()) {
        if (playerBackdropState != null) {
            val haze = rememberHazeState()
            Box(Modifier.fillMaxSize().aetherBackdropSource(playerBackdropState).hazeSource(state = haze)) {
                PlayerBackdrop(showLyricsView, artwork)
            }
            CompositionLocalProvider(
                LocalHazeState provides haze,
                LocalBackdropState provides playerBackdropState,
            ) { playerContent() }
        } else {
            PlayerBackdrop(showLyricsView, artwork)
            playerContent()
        }
    }

    CompositionLocalProvider(LocalMenuBackdrop provides playerBackdropState) {
        if (showLyricsSettings && showLyricsView) {
            AetherModalBottomSheet(onDismissRequest = { showLyricsSettings = false }) {
                LyricSettings(
                    document = lyricsDoc,
                    offsetMs = lyricsUserOffsetMs,
                    fontSizeSp = lyricsFontSizeSp,
                    centered = centerLyrics,
                    onChangeSize = { lyricsFontSizeSp = it },
                    onChangeAlignment = { centerLyrics = !centerLyrics },
                    onAdjustOffset = viewModel::adjustLyricsOffset,
                    onResetOffset = viewModel::resetLyricsOffset,
                    onDone = { showLyricsSettings = false },
                )
            }
        }

        if (showSignalPathDialog) {
            SignalPathInspectorDialog(
                signalPath = state.signalPath,
                onOpenDsp = {
                    showSignalPathDialog = false
                    onOpenDspControl()
                },
                onDismiss = { showSignalPathDialog = false },
            )
        }

        if (showQueueSheet) {
            AetherModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
                PlaybackQueueSheetContent(
                    queue = state.queue,
                    currentIndex = state.currentQueueIndex,
                    onSelectIndex = {
                        viewModel.skipToQueueIndex(it)
                        showQueueSheet = false
                    },
                    onMoveUp = { idx -> viewModel.moveQueueItem(idx, idx - 1) },
                    onMoveDown = { idx -> viewModel.moveQueueItem(idx, idx + 1) },
                    onRemove = viewModel::removeFromQueue,
                    onClear = {
                        viewModel.clearQueue()
                        showQueueSheet = false
                    },
                    onSaveAsPlaylist = { name ->
                        viewModel.saveCurrentQueueAsPlaylist(name)
                    },
                )
            }
        }

        if (showSleepTimerSheet) {
            AetherModalBottomSheet(onDismissRequest = { showSleepTimerSheet = false }) {
                SleepTimerSheetContent(
                    timerState = sleepTimer,
                    onSelectMinutes = { mins ->
                        viewModel.startSleepTimerMinutes(mins)
                        showSleepTimerSheet = false
                    },
                    onEndOfTrack = {
                        viewModel.startSleepTimerEndOfTrack()
                        showSleepTimerSheet = false
                    },
                    onCancel = {
                        viewModel.cancelSleepTimer()
                        showSleepTimerSheet = false
                    },
                )
            }
        }

        if (showSpeedSheet) {
            AetherModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
                PlaybackSpeedSheetContent(
                    currentSpeed = state.playbackSpeed,
                    onSelectSpeed = { spd ->
                        viewModel.setPlaybackSpeed(spd)
                        showSpeedSheet = false
                    },
                )
            }
        }

        if (showTagEditor && currentAudio != null) {
            AudioTagEditorDialog(
                track = currentAudio,
                onDismiss = { showTagEditor = false },
                onSave = { edit ->
                    viewModel.updateTrackTags(currentAudio.id, edit)
                    showTagEditor = false
                },
            )
        }
    }
}

@Composable
private fun PlaybackQueueSheetContent(
    queue: List<PlayableMedia>,
    currentIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onSaveAsPlaylist: (String) -> Unit,
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("当前播放队列 (${queue.size})", style = MaterialTheme.typography.titleMedium)
            Row {
                TextButton(onClick = { showSaveDialog = true }, enabled = queue.isNotEmpty()) {
                    Text("存为歌单")
                }
                TextButton(onClick = onClear, enabled = queue.isNotEmpty()) {
                    Text("清空")
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
        ) {
            itemsIndexed(queue) { idx, item ->
                val isCurrent = idx == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectIndex(idx) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val artist = (item as? PlayableMedia.Audio)?.track?.artist.orEmpty()
                        if (artist.isNotBlank()) {
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    if (idx > 0) {
                        IconButton(onClick = { onMoveUp(idx) }) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移")
                        }
                    }
                    if (idx < queue.lastIndex) {
                        IconButton(onClick = { onMoveDown(idx) }) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移")
                        }
                    }
                    IconButton(onClick = { onRemove(idx) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "移除")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AetherAlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("将队列保存为歌单") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("输入歌单名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveAsPlaylist(name.ifBlank { "队列歌单" })
                        showSaveDialog = false
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PlaybackSpeedSheetContent(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("播放速度", style = MaterialTheme.typography.titleMedium)
            if (abs(currentSpeed - 1.0f) >= 0.01f) {
                TextButton(onClick = { onSelectSpeed(1.0f) }) {
                    Text("恢复原速")
                }
            }
        }
        speeds.chunked(3).forEach { rowSpeeds ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowSpeeds.forEach { spd ->
                    val selected = abs(currentSpeed - spd) < 0.01f
                    Surface(
                        selected = selected,
                        onClick = { onSelectSpeed(spd) },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isLiquidGlassStyle) 0.48f else 1f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${spd}x",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SleepTimerSheetContent(
    timerState: SleepTimerState,
    onSelectMinutes: (Int) -> Unit,
    onEndOfTrack: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("睡眠定时器（结束前 5 秒平滑渐弱）", style = MaterialTheme.typography.titleMedium)
        listOf(15, 30, 45, 60).chunked(2).forEach { rowMins ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowMins.forEach { mins ->
                    Surface(
                        onClick = { onSelectMinutes(mins) },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isLiquidGlassStyle) 0.48f else 1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${mins} 分钟",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
        FilterChip(
            selected = timerState.isActive && timerState.stopAtEndOfTrack,
            colors = aetherFilterChipColors(),
            border = aetherFilterChipBorder(timerState.isActive && timerState.stopAtEndOfTrack),
            onClick = onEndOfTrack,
            label = { Text("播完当前曲目后停止") },
        )
        if (timerState.isActive) {
            TextButton(onClick = onCancel) { Text("关闭定时器") }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SignalPathInspectorDialog(
    signalPath: AudioSignalPath?,
    onOpenDsp: () -> Unit,
    onDismiss: () -> Unit,
) {
    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("音频信号链路 (Audio Path)") },
        text = {
            if (signalPath == null) {
                Text("当前暂无活动音频流。")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "1. 源文件：${signalPath.sourceCodec.ifBlank { "--" }} · " +
                            "${MediaFormatters.formatSampleRate(signalPath.sourceSampleRateHz)} · " +
                            "${if (signalPath.sourceBitDepth > 0) "${signalPath.sourceBitDepth}-bit" else "--"} · " +
                            "${signalPath.sourceChannels}ch",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "2. 解码层：${signalPath.engineName} (${signalPath.decoderName})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "3. 处理层：${
                            if (signalPath.pureDirectActive) {
                                "Pure Direct（直通旁路全部软件 DSP）"
                            } else {
                                signalPath.activeDspStages.joinToString(" → ").ifBlank { "Standard" }
                            }
                        }",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "4. 输出层：${signalPath.outputDeviceName} · ${signalPath.outputMode.name} " +
                            "(${MediaFormatters.formatSampleRate(signalPath.outputSampleRateHz)})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            val (anchor, capture) = rememberWindowLaunchAnchor()
            TextButton(
                onClick = {
                    capture()
                    onOpenDsp()
                },
                modifier = anchor,
            ) { Text("打开 DSP 控制台") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
