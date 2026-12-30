package com.aether.player.feature.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.AppleLiquidGlassBox
import com.aether.player.core.designsystem.component.AudioQualityMicroBadge
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.model.SleepTimerState
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NowPlaying(
    state: PlaybackState,
    viewModel: MusicLibraryViewModel,
    document: LyricsDocument?,
    userOffsetMs: Long,
    timer: SleepTimerState,
    ink: Color,
    artwork: @Composable (Modifier) -> Unit,
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
    onInspect: () -> Unit,
    onOpenDsp: () -> Unit,
    onTimer: () -> Unit,
    onSpeed: () -> Unit,
    onEdit: () -> Unit,
    onQueue: () -> Unit,
) {
    val track = (state.currentMedia as? PlayableMedia.Audio)?.track
    val active = document?.activeLineIndex(state.positionMs, userOffsetMs) ?: -1
    val preview = remember(document, active) { document?.previewAt(active) }
    val favorites by viewModel.favoriteTrackIds.collectAsStateWithLifecycle(initialValue = null)
    val favorite = track != null && (favorites?.contains(track.id) ?: track.isFavorite)
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout))
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth >= 490.dp && maxWidth > maxHeight * 1.10f
        val compact = maxHeight < 630.dp || maxWidth < 350.dp || fontScale > 1.45f
        val canPreview = maxHeight >= when {
            wide -> 215.dp + 78.dp * fontScale
            compact -> 435.dp + 112.dp * fontScale
            else -> 490.dp + 125.dp * fontScale
        }
        val margin = if (compact) 16.dp else 24.dp
        val header: @Composable () -> Unit = {
            PlaybackHeader(track, timer, state.signalPath?.pureDirectActive == true, ink, onBack, onInspect, onOpenLyrics)
        }
        val controls: @Composable () -> Unit = {
            TrackInfo(
                title = state.currentMedia?.title ?: "未选择曲目",
                track = track,
                ink = ink,
                compact = compact,
                favorite = favorite,
                onFavorite = { track?.let { viewModel.toggleFavorite(it.copy(isFavorite = favorite)) } },
            )
            if (canPreview) {
                InlineLyrics(preview, compact, ink, onOpenLyrics)
            }
            Spacer(Modifier.height(if (compact) 4.dp else 14.dp))
            PlaybackTimeline(state, ink, compact, viewModel::seekTo)
            Spacer(Modifier.height(if (compact) 2.dp else 10.dp))
            PlaybackTransport(
                state.isPlaying, viewModel, ink, compact,
                shuffleEnabled = state.shuffleEnabled, repeatMode = state.repeatMode,
            )
            Spacer(Modifier.height(if (compact) 6.dp else 18.dp))
            PlayerTools(
                ink, timer.isActive, state.playbackSpeed, onOpenDsp, onTimer, onSpeed,
                onEdit.takeIf { track != null }, onQueue,
            )
        }
        if (wide) {
            Row(
                Modifier.widthIn(max = 1100.dp).fillMaxSize().padding(horizontal = margin),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(0.92f), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    CoverStage(state, viewModel, artwork, onOpenLyrics, Modifier.weight(1f))
                }
                Column(Modifier.weight(1.08f)) { controls() }
            }
        } else {
            Column(
                Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = margin),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                header()
                CoverStage(state, viewModel, artwork, onOpenLyrics, Modifier.weight(1f))
                controls()
                Spacer(Modifier.height(if (compact) 2.dp else 8.dp))
            }
        }
    }
}

@Composable
private fun PlaybackHeader(
    track: AudioTrack?,
    timer: SleepTimerState,
    direct: Boolean,
    ink: Color,
    onBack: () -> Unit,
    onInspect: () -> Unit,
    onOpenLyrics: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AetherGlassIconButton(onClick = onBack, useDynamicBackdrop = true) {
            Icon(Icons.Rounded.KeyboardArrowDown, "收起播放页", tint = ink)
        }
        val label = remember(track, direct) {
            val quality = track?.qualityBadge.orEmpty().ifBlank { "音频信号链路" }
            if (direct) "$quality · DIRECT" else quality
        }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(20.dp)).clickable(onClick = onInspect, onClickLabel = "音频信号链路"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.GraphicEq, "音频信号链路", Modifier.size(17.dp), tint = ink)
                Text(
                    label, style = MaterialTheme.typography.labelMedium, color = ink,
                    modifier = Modifier.basicMarquee(), maxLines = 1,
                )
            }
            if (timer.isActive) {
                Text(
                    if (timer.stopAtEndOfTrack) "播完当前曲目后停止" else "定时 ${MediaFormatters.formatDuration(timer.remainingMs)}",
                    style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1,
                )
            }
        }
        AetherGlassIconButton(onClick = onOpenLyrics, useDynamicBackdrop = true) {
            Icon(Icons.Rounded.Lyrics, "切换歌词", tint = ink)
        }
    }
}

@Composable
private fun CoverStage(
    state: PlaybackState,
    viewModel: MusicLibraryViewModel,
    artwork: @Composable (Modifier) -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier,
) {
    var drag by remember(state.currentMedia?.id) { mutableFloatStateOf(0f) }
    val travel by animateFloatAsState(drag * 0.35f, spring(0.84f, 580f), label = "coverTravel")
    val scale by animateFloatAsState(
        if (state.isPlaying) 1f else 0.954f,
        spring(dampingRatio = 0.84f, stiffness = 280f),
        label = "playingCover",
    )
    Box(modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        artwork(
            Modifier.widthIn(max = 462.dp).aspectRatio(1f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = travel
                    rotationZ = travel / size.width.coerceAtLeast(1f) * 7f
                }
                .pointerInput(state.currentMedia?.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragCancel = { drag = 0f },
                        onDragEnd = {
                            if (shouldSkipTrack(drag, size.width)) {
                                if (drag < 0f) viewModel.skipToNext() else viewModel.skipToPrevious()
                            }
                            drag = 0f
                        },
                    ) { _, amount -> drag = (drag + amount).coerceIn(-size.width.toFloat(), size.width.toFloat()) }
                }
                .clickable(interactionSource = null, indication = null, onClickLabel = "全屏歌词", onClick = onOpenLyrics),
        )
    }
}

// Compute the corner at the current measured size, including in-between
// shared-element frames. Changing screens must not snap the radius.
private val AlbumShape = RoundedCornerShape(object : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float = with(density) {
        (shapeSize.minDimension * 0.062f).coerceIn(10.dp.toPx(), 22.dp.toPx())
    }
})

@Composable
internal fun PlayerArtwork(albumId: Long?, album: String?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.graphicsLayer {
            shadowElevation = (size.minDimension * 0.045f).coerceIn(2.dp.toPx(), 16.dp.toPx())
            shape = AlbumShape
            clip = true
        }
            .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.tertiaryContainer)))
            .border(0.8.dp, Color.White.copy(alpha = 0.25f), AlbumShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MusicNote, contentDescription = null,
            modifier = Modifier.fillMaxSize(0.28f), tint = colors.onPrimaryContainer.copy(alpha = 0.66f),
        )
        Crossfade(albumId, animationSpec = tween(360), label = "albumArt") { id ->
            if (id != null && id > 0L) {
                AsyncImage(
                    model = "content://media/external/audio/albumart/$id",
                    contentDescription = album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun TrackInfo(
    title: String,
    track: AudioTrack?,
    ink: Color,
    compact: Boolean,
    favorite: Boolean,
    onFavorite: () -> Unit,
) {
    val subtitle = remember(track?.artist, track?.album) {
        listOfNotNull(track?.artist, track?.album)
            .filter { it.isNotBlank() && it != "<unknown>" }.distinct().joinToString(" · ")
            .ifBlank { "未知艺术家" }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title, maxLines = 1, modifier = Modifier.basicMarquee(),
                fontSize = if (compact) 21.sp else 25.sp, lineHeight = if (compact) 26.sp else 32.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp, color = ink,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (track != null) {
                    AudioQualityMicroBadge(track.compactQualityBadge, track.isHiRes, track.isLossless)
                }
                Text(
                    subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink.copy(alpha = 0.8f),
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (track != null) {
            val size by animateFloatAsState(if (favorite) 1.1f else 1f, spring(0.5f, 440f), label = "favorite")
            IconButton(onClick = onFavorite) {
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (favorite) "取消收藏" else "收藏",
                    Modifier.size(26.dp).graphicsLayer {
                        scaleX = size
                        scaleY = size
                    },
                    tint = if (favorite) MaterialTheme.colorScheme.error else ink,
                )
            }
        }
    }
}

@Composable
private fun InlineLyrics(preview: LyricPreview?, compact: Boolean, ink: Color, onOpenLyrics: () -> Unit) {
    AnimatedContent(
        targetState = preview,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
        transitionSpec = {
            val enter = fadeIn(tween(175, delayMillis = 95, easing = LinearOutSlowInEasing)) +
                slideInVertically(tween(315)) { it / 2 }
            val exit = fadeOut(tween(100, easing = LinearEasing)) + slideOutVertically(tween(175)) { -it / 4 }
            enter togetherWith exit
        },
        label = "inlineLyrics",
    ) {
        if (it == null) return@AnimatedContent
        Column(
            Modifier.fillMaxWidth()
                .clickable(interactionSource = null, indication = null, onClickLabel = "全屏歌词", onClick = onOpenLyrics)
                .padding(top = if (compact) 8.dp else 16.dp, bottom = 2.dp),
        ) {
            Text(
                it.main, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!compact) {
                Text(
                    it.secondary.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                    color = ink.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PlayerTools(
    ink: Color,
    timerActive: Boolean,
    speed: Float,
    onDsp: () -> Unit,
    onTimer: () -> Unit,
    onSpeed: () -> Unit,
    onEdit: (() -> Unit)?,
    onQueue: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val (launch, capture) = rememberWindowLaunchAnchor(cornerRadius = 20.dp)
            IconButton(onClick = {
                capture()
                onDsp()
            }, modifier = launch) {
                Icon(Icons.Rounded.Equalizer, "均衡器与 DSP", tint = ink, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onTimer) {
                Icon(
                    Icons.Rounded.Bedtime, "睡眠定时", modifier = Modifier.size(21.dp),
                    tint = if (timerActive) MaterialTheme.colorScheme.primary else ink,
                )
            }
            IconButton(
                onClick = onSpeed,
                modifier = Modifier.semantics {
                    contentDescription = "倍速"
                    stateDescription = "${speed}倍"
                },
            ) {
                if (abs(speed - 1f) < 0.01f) {
                    Icon(Icons.Rounded.Speed, null, tint = ink, modifier = Modifier.size(23.dp))
                } else {
                    Text(
                        "${speed}×", style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold, color = ink, maxLines = 1, softWrap = false,
                    )
                }
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, "编辑标签", tint = ink, modifier = Modifier.size(20.dp))
                }
            }
            IconButton(onClick = onQueue) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, "播放队列", tint = ink, modifier = Modifier.size(24.dp))
            }
        }
    }
    if (isLiquidGlassStyle) {
        AppleLiquidGlassBox(
            shape = RoundedCornerShape(26.dp),
            cornerRadius = 26.dp,
            intensity = AetherGlassIntensity.SUBTLE,
        ) { content() }
    } else {
        content()
    }
}
