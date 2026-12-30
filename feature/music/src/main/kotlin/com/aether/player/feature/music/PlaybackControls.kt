package com.aether.player.feature.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherSlimSlider
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.RepeatMode
import kotlin.math.roundToInt

// A long track can report several positions before the thumb moves even
// one display pixel. Keep the actual media clock and drag values unrounded.
internal fun timelineFraction(positionMs: Long, durationMs: Long, widthPx: Int): Float {
    if (durationMs <= 0L) return 0f
    val fraction = (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0)
    return if (widthPx > 0) (fraction * widthPx).roundToInt().toFloat() / widthPx else fraction.toFloat()
}

@Composable
internal fun PlaybackTimeline(
    state: PlaybackState,
    ink: Color,
    compact: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Drop an unfinished drag if a headset or the queue changes the track.
    var drag by remember(state.currentMedia?.id) { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(0L)
    val position = drag?.let { (it * duration).toLong() } ?: state.positionMs
    val elapsed = remember(position / 1000L) { MediaFormatters.formatDuration(position) }
    val total = remember(duration) { MediaFormatters.formatDuration(duration) }
    val thumbPx = with(LocalDensity.current) { 14.dp.roundToPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    val progress = drag ?: timelineFraction(position, duration, widthPx)
    val timeStyle = MaterialTheme.typography.labelMedium.copy(
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Medium,
    )
    val secondary = ink.copy(alpha = 0.78f)
    val slider: @Composable (Modifier) -> Unit = { bar ->
        AetherSlimSlider(
            value = progress,
            enabled = duration > 0,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { onSeek((it * duration).toLong().coerceIn(0, duration)) }
                drag = null
            },
            activeTrackColor = ink,
            thumbColor = ink,
            inactiveTrackColor = ink.copy(alpha = 0.19f),
            modifier = bar.onSizeChanged { widthPx = (it.width - thumbPx).coerceAtLeast(0) }.semantics {
                contentDescription = "播放进度"
                stateDescription = "$elapsed / $total"
            },
        )
    }
    if (compact) {
        Row(
            modifier.fillMaxWidth().height(40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(elapsed, color = if (drag != null) ink else secondary, style = timeStyle, maxLines = 1)
            slider(Modifier.weight(1f))
            Text(total, color = secondary, style = timeStyle, maxLines = 1)
        }
    } else {
        Column(modifier.fillMaxWidth()) {
            slider(Modifier.fillMaxWidth().height(32.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(elapsed, color = if (drag != null) ink else secondary, style = timeStyle, maxLines = 1)
                Text(total, color = secondary, style = timeStyle, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun PlaybackTransport(
    playing: Boolean,
    viewModel: MusicLibraryViewModel,
    ink: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onLyricSettings: (() -> Unit)? = null,
    onShowQueue: (() -> Unit)? = null,
    shuffleEnabled: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
) {
    val secondary = ink.copy(alpha = 0.78f)
    val sideSize = if (compact) 32.dp else 38.dp
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onLyricSettings != null) {
            IconButton(onClick = onLyricSettings) {
                Icon(Icons.Rounded.Tune, "歌词设置", tint = secondary)
            }
        } else {
            IconButton(
                onClick = viewModel::toggleShuffle,
                modifier = Modifier.semantics {
                    stateDescription = if (shuffleEnabled) "已开启" else "已关闭"
                },
            ) {
                Icon(Icons.Rounded.Shuffle, "随机播放", tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary else secondary)
            }
        }
        IconButton(onClick = viewModel::skipToPrevious) {
            Icon(Icons.Rounded.SkipPrevious, "上一首", Modifier.size(sideSize).playerElement(PlayerElement.Previous), tint = ink)
        }
        PlayPauseButton(playing, ink, compact, viewModel::togglePlayPause)
        IconButton(onClick = viewModel::skipToNext) {
            Icon(Icons.Rounded.SkipNext, "下一首", Modifier.size(sideSize).playerElement(PlayerElement.Next), tint = ink)
        }
        if (onShowQueue != null) {
            IconButton(onClick = onShowQueue) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, "播放队列", tint = secondary)
            }
        } else {
            IconButton(
                onClick = viewModel::cycleRepeatMode,
                modifier = Modifier.semantics {
                    stateDescription = when (repeatMode) {
                        RepeatMode.OFF -> "已关闭"
                        RepeatMode.ONE -> "单曲循环"
                        else -> "列表循环"
                    }
                },
            ) {
                Icon(
                    if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "循环模式",
                    tint = if (repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else secondary,
                )
            }
        }
    }
}

@Composable
internal fun PlayPauseButton(
    playing: Boolean,
    ink: Color,
    compact: Boolean,
    onToggle: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.9f else 1f,
        spring(dampingRatio = 0.74f, stiffness = 620f),
        label = "transportPress",
    )
    FilledIconButton(
        onClick = onToggle,
        interactionSource = source,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = ink,
            contentColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.size(if (compact) 52.dp else 68.dp)
            .playerElement(PlayerElement.PlayPause)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { contentDescription = if (playing) "暂停" else "播放" },
    ) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (scaleIn(spring(0.78f, 590f), initialScale = 0.65f) + fadeIn(tween(140))) togetherWith
                    (scaleOut(tween(110), targetScale = 0.7f) + fadeOut(tween(90)))
            },
            label = "playPause",
        ) {
            Icon(
                if (it) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 32.dp else 40.dp),
            )
        }
    }
}
