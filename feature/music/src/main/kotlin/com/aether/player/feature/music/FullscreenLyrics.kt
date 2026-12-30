package com.aether.player.feature.music

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import kotlinx.coroutines.delay

@Composable
internal fun FullscreenLyrics(
    playback: State<PlaybackState>,
    viewModel: MusicLibraryViewModel,
    ink: Color,
    artwork: @Composable (Modifier) -> Unit,
    document: LyricsDocument?,
    userOffsetMs: Long,
    fontSizeSp: Float,
    centered: Boolean,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onQueue: () -> Unit,
) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousBehavior = controller?.systemBarsBehavior
        val insets = ViewCompat.getRootWindowInsets(view)
        val status = WindowInsetsCompat.Type.statusBars()
        val navigation = WindowInsetsCompat.Type.navigationBars()
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(status or navigation)
        onDispose {
            if (insets?.isVisible(status) != false) controller?.show(status)
            if (insets?.isVisible(navigation) != false) controller?.show(navigation)
            if (previousBehavior != null) controller.systemBarsBehavior = previousBehavior
        }
    }

    // Avoid rebuilding the header and controls on each 200 ms position tick.
    val media by remember(playback) { derivedStateOf { playback.value.currentMedia } }
    val playing by remember(playback) { derivedStateOf { playback.value.isPlaying } }
    val speed by remember(playback) { derivedStateOf { playback.value.playbackSpeed } }
    val position = remember(playback) { { playback.value.positionMs } }
    val timeline: @Composable (Modifier) -> Unit = {
        PlaybackTimeline(playback.value, ink, true, viewModel::seekTo, it)
    }
    val track = (media as? PlayableMedia.Audio)?.track
    val controls = Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 24.dp)
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .clickable(interactionSource = null, indication = null, onClickLabel = "返回封面", onClick = onClose)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val short = maxHeight < 420.dp && maxWidth > 470.dp
        Column(Modifier.widthIn(max = 752.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                artwork(Modifier.size(if (short) 40.dp else 48.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        media?.title ?: "正在播放",
                        style = MaterialTheme.typography.titleMedium, color = ink,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!track?.artist.isNullOrBlank()) {
                        Text(
                            track?.artist.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                            color = ink.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                AetherGlassIconButton(onClick = onClose, useDynamicBackdrop = true) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "返回封面", tint = ink)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                key(media?.id) {
                    if (document == null || document.lines.isEmpty()) {
                        EmptyLyrics(ink)
                    } else {
                        LyricViewport(
                            document = document,
                            positionMs = position,
                            playing = playing,
                            playbackSpeed = speed,
                            userOffsetMs = userOffsetMs,
                            fontSizeSp = fontSizeSp,
                            ink = ink,
                            centered = centered,
                            onClose = onClose,
                            onSeek = viewModel::seekTo,
                        )
                    }
                }
            }
            if (short) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSettings) { Icon(Icons.Rounded.Tune, "歌词设置", tint = ink) }
                    IconButton(onClick = viewModel::skipToPrevious) { Icon(Icons.Rounded.SkipPrevious, "上一首", Modifier.size(28.dp).playerElement(PlayerElement.Previous), tint = ink) }
                    PlayPauseButton(playing, ink, true, viewModel::togglePlayPause)
                    IconButton(onClick = viewModel::skipToNext) { Icon(Icons.Rounded.SkipNext, "下一首", Modifier.size(28.dp).playerElement(PlayerElement.Next), tint = ink) }
                    timeline(Modifier.weight(1f))
                    IconButton(onClick = onQueue) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "播放队列", tint = ink) }
                }
            } else {
                timeline(controls)
                PlaybackTransport(
                    playing, viewModel, ink, compact = true,
                    modifier = controls, onLyricSettings = onSettings, onShowQueue = onQueue,
                )
            }
        }
    }
}

@Composable
private fun EmptyLyrics(ink: Color) {
    // A new track briefly has no document while its local file is being read.
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(320)
        visible = true
    }
    AnimatedVisibility(visible, enter = fadeIn(tween(220))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Lyrics, null, Modifier.size(40.dp), tint = ink.copy(alpha = 0.55f))
            Spacer(Modifier.height(16.dp))
            Text("暂无歌词", style = MaterialTheme.typography.titleLarge, color = ink)
            Spacer(Modifier.height(8.dp))
            Text("支持同名 .lrc 文件和内嵌歌词", color = ink.copy(alpha = 0.75f))
        }
    }
}

@Composable
internal fun LyricSettings(
    document: LyricsDocument?,
    offsetMs: Long,
    fontSizeSp: Float,
    centered: Boolean,
    onChangeSize: (Float) -> Unit,
    onChangeAlignment: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("歌词设置", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("完成") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("字号", Modifier.weight(1f))
            IconButton(onClick = { onChangeSize(fontSizeSp - 2f) }, enabled = fontSizeSp > 16f) {
                Icon(Icons.Rounded.Remove, "减小字号")
            }
            Text("${fontSizeSp.toInt()}", modifier = Modifier.padding(horizontal = 8.dp))
            IconButton(onClick = { onChangeSize(fontSizeSp + 2f) }, enabled = fontSizeSp < 30f) {
                Icon(Icons.Rounded.Add, "增大字号")
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("对齐方式", Modifier.weight(1f))
            TextButton(onClick = onChangeAlignment) {
                Icon(if (centered) Icons.Rounded.FormatAlignCenter else Icons.AutoMirrored.Rounded.FormatAlignLeft, null)
                Text(if (centered) "居中" else "靠左", modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (document?.isSynced == true && document.lines.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("歌词时间偏移", Modifier.weight(1f))
                TextButton(onClick = onResetOffset, enabled = offsetMs != 0L) { Text("重置") }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onAdjustOffset(-500L) }, enabled = offsetMs > -15_000L) {
                    Text("−0.5 s", maxLines = 1)
                }
                Text(
                    "${if (offsetMs > 0) "+" else ""}${offsetMs / 1000f} s",
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                )
                TextButton(onClick = { onAdjustOffset(500L) }, enabled = offsetMs < 15_000L) {
                    Text("+0.5 s", maxLines = 1)
                }
            }
            Text(
                "轻点歌词返回封面，长按跳到对应位置",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
