package com.aether.player.feature.music

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import android.os.Build
import com.aether.player.core.designsystem.theme.LocalHazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherAmbientBackdrop
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.AetherSlimSlider
import com.aether.player.core.designsystem.component.AppleLiquidGlassBox
import com.aether.player.core.designsystem.component.LocalBackdropState
import com.aether.player.core.designsystem.component.QualityBadge
import com.aether.player.core.designsystem.component.aetherBackdropSource
import com.aether.player.core.designsystem.component.liquidGlassSurface
import com.aether.player.core.designsystem.component.rememberAetherBackdropState
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.AetherHiResGold
import com.aether.player.core.designsystem.theme.AetherHiResGoldLight
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.AudioSignalPath
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.model.SleepTimerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerScreen(
    onBack: () -> Unit,
    onOpenDspControl: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MusicLibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.playbackState.collectAsStateWithLifecycle()
    val lyricsDoc by viewModel.lyricsDocument.collectAsStateWithLifecycle()
    val lyricsUserOffsetMs by viewModel.lyricsUserOffsetMs.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerState.collectAsStateWithLifecycle()

    val currentAudio = (state.currentMedia as? PlayableMedia.Audio)?.track

    var showLyricsView by remember { mutableStateOf(false) }
    var lyricsFontSizeSp by remember { mutableFloatStateOf(20f) }
    var showSignalPathDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }

    // Palette-extracted ambient gradient from album artwork
    val fallbackColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface
    var extractedTopColor by remember { mutableStateOf(fallbackColor) }

    LaunchedEffect(currentAudio?.albumId) {
        val albumId = currentAudio?.albumId
        if (albumId == null || albumId <= 0L) {
            extractedTopColor = fallbackColor
            return@LaunchedEffect
        }
        val swatchColor = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse("content://media/external/audio/albumart/$albumId")
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use null
                    val palette = Palette.from(bmp).generate()
                    bmp.recycle()
                    palette.darkMutedSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                }
            }.getOrNull()
        }
        extractedTopColor = swatchColor?.let { Color(it).copy(alpha = 0.55f) } ?: fallbackColor
    }

    val animatedTopColor by animateColorAsState(
        targetValue = extractedTopColor,
        animationSpec = tween(durationMillis = 650),
        label = "ambientTopColor",
    )

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val sliderValue = if (isScrubbing) {
        scrubPosition
    } else {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
    val isGlass = isLiquidGlassStyle
    val liquid = com.aether.player.core.designsystem.theme.isRefractiveGlass

    val playerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isGlass) 16.dp else 20.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: pixel-exact centered title regardless of asymmetric left/right action counts
            val isDark = LocalIsDarkTheme.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                AetherGlassIconButton(
                    onClick = onBack,
                    useDynamicBackdrop = true,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "收起播放页",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Box(modifier = Modifier.align(Alignment.Center)) {
                    if (isGlass) {
                        AppleLiquidGlassBox(
                            shape = RoundedCornerShape(50),
                            cornerRadius = 22.dp,
                            intensity = AetherGlassIntensity.SUBTLE,
                            useDynamicBackdrop = true,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "NOW PLAYING",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (sleepTimer.isActive) {
                                    val timerLabel = if (sleepTimer.stopAtEndOfTrack) {
                                        "播完当前曲目后停止"
                                    } else {
                                        "定时 ${MediaFormatters.formatDuration(sleepTimer.remainingMs)}"
                                    }
                                    Text(
                                        text = timerLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "正在播放",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            if (sleepTimer.isActive) {
                                val timerLabel = if (sleepTimer.stopAtEndOfTrack) {
                                    "播完当前曲目后停止"
                                } else {
                                    "定时 ${MediaFormatters.formatDuration(sleepTimer.remainingMs)}"
                                }
                                Text(
                                    text = timerLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(if (isGlass) 8.dp else 0.dp),
                ) {
                    AetherGlassIconButton(onClick = { showLyricsView = !showLyricsView }, useDynamicBackdrop = true) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "切换歌词",
                            tint = if (showLyricsView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    AetherGlassIconButton(onClick = { showSignalPathDialog = true }, useDynamicBackdrop = true) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "音频信号链路",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Center Stage: Cover Artwork <-> Synced Lyrics
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = showLyricsView,
                    label = "coverLyricsSwitch",
                ) { showingLyrics ->
                    if (!showingLyrics) {
                        if (isGlass) {
                            // Sleek Apple Liquid Glass optical crystal bezel refracting the real album backdrop
                            AppleLiquidGlassBox(
                                shape = RoundedCornerShape(30.dp),
                                cornerRadius = 30.dp,
                                intensity = AetherGlassIntensity.SUBTLE,
                                useDynamicBackdrop = true,
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .aspectRatio(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable { showLyricsView = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(72.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val albumId = currentAudio?.albumId
                                    if (albumId != null && albumId > 0L) {
                                        AsyncImage(
                                            model = "content://media/external/audio/albumart/$albumId",
                                            contentDescription = currentAudio.album,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .aspectRatio(1f)
                                    .clickable { showLyricsView = true },
                                shape = RoundedCornerShape(28.dp),
                                tonalElevation = 6.dp,
                                shadowElevation = 10.dp,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(72.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val albumId = currentAudio?.albumId
                                    if (albumId != null && albumId > 0L) {
                                        AsyncImage(
                                            model = "content://media/external/audio/albumart/$albumId",
                                            contentDescription = currentAudio.album,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = if (isGlass) {
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 8.dp)
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(28.dp),
                                        intensity = AetherGlassIntensity.REGULAR,
                                        useDynamicBackdrop = true,
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            } else {
                                Modifier.fillMaxSize()
                            },
                        ) {
                            SyncedLyricsPane(
                                document = lyricsDoc,
                                positionMs = state.positionMs,
                                userOffsetMs = lyricsUserOffsetMs,
                                fontSizeSp = lyricsFontSizeSp,
                                onSeekToMs = viewModel::seekTo,
                                onAdjustOffset = viewModel::adjustLyricsOffset,
                                onResetOffset = viewModel::resetLyricsOffset,
                                onCycleFontSize = {
                                    lyricsFontSizeSp = when {
                                        lyricsFontSizeSp < 20f -> 20f
                                        lyricsFontSizeSp < 24f -> 24f
                                        else -> 16f
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Compact Lower Control Deck: sleek condensed Apple Liquid Glass Deck vs minimal Solid Deck
            val deckInnerContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isGlass) 14.dp else 0.dp,
                            vertical = if (isGlass) 10.dp else 2.dp,
                        ),
                ) {
                    // Row 1: Track title, inline quality/output badges & compact favorite button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.currentMedia?.title ?: "未选择曲目",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val badge = currentAudio?.qualityBadge.orEmpty()
                                if (badge.isNotBlank()) {
                                    val isHiRes = currentAudio?.isHiRes == true
                                    val hiResAccent = if (isDark) AetherHiResGold else AetherHiResGoldLight
                                    QualityBadge(
                                        text = badge,
                                        containerColor = if (isHiRes && liquid) {
                                            if (isDark) Color(0xCC33260B) else Color(0xE6FFF4D9)
                                        } else if (isHiRes) {
                                            hiResAccent.copy(alpha = if (isDark) 0.22f else 0.14f)
                                        } else {
                                            Color.Unspecified
                                        },
                                        contentColor = if (isHiRes) {
                                            hiResAccent
                                        } else {
                                            Color.Unspecified
                                        },
                                    )
                                }
                                Text(
                                    text = currentAudio?.let {
                                        listOf(it.artist, it.album).filter { s -> s.isNotBlank() }.joinToString(" · ")
                                    }?.ifBlank { "未知艺术家" } ?: "本地无损音频",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                state.signalPath?.let { path ->
                                    val modeTag = if (path.pureDirectActive) "DIRECT" else path.outputMode.name
                                    Surface(
                                        onClick = { showSignalPathDialog = true },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                                            alpha = if (isGlass) 0.45f else 0.85f,
                                        ),
                                    ) {
                                        Text(
                                            text = modeTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (currentAudio != null) {
                            IconButton(
                                onClick = { viewModel.toggleFavorite(currentAudio) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = if (currentAudio.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "收藏",
                                    tint = if (currentAudio.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Row 2: Sleek Slim Scrubber Slider & tight timestamp bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AetherSlimSlider(
                            value = sliderValue,
                            onValueChange = {
                                isScrubbing = true
                                scrubPosition = it
                            },
                            onValueChangeFinished = {
                                viewModel.seekTo((scrubPosition * durationMs).toLong())
                                isScrubbing = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val displayedMs = if (isScrubbing) (scrubPosition * durationMs).toLong() else state.positionMs
                        Text(
                            text = MediaFormatters.formatDuration(displayedMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (abs(state.playbackSpeed - 1.0f) >= 0.01f) {
                            Text(
                                text = "${state.playbackSpeed}x",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { showSpeedSheet = true }
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        Text(
                            text = MediaFormatters.formatDuration(state.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Row 3: Streamlined Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = viewModel::toggleShuffle,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "随机播放",
                                tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        AetherGlassIconButton(
                            onClick = viewModel::skipToPrevious,
                            useDynamicBackdrop = liquid,
                            size = 42.dp,
                            intensity = AetherGlassIntensity.SUBTLE,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", modifier = Modifier.size(26.dp))
                        }
                        if (isGlass) {
                            AetherGlassIconButton(
                                onClick = viewModel::togglePlayPause,
                                size = 54.dp,
                                intensity = AetherGlassIntensity.PROMINENT,
                                useDynamicBackdrop = true,
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        } else {
                            FilledIconButton(
                                onClick = viewModel::togglePlayPause,
                                modifier = Modifier.size(54.dp).clip(CircleShape),
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        AetherGlassIconButton(
                            onClick = viewModel::skipToNext,
                            useDynamicBackdrop = liquid,
                            size = 42.dp,
                            intensity = AetherGlassIntensity.SUBTLE,
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", modifier = Modifier.size(26.dp))
                        }
                        IconButton(
                            onClick = viewModel::cycleRepeatMode,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "循环模式",
                                tint = if (state.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Row 4: Slim Single-Row Utility Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val (dspLaunchModifier, captureDspOrigin) = rememberWindowLaunchAnchor(cornerRadius = 20.dp)
                        IconButton(
                            onClick = {
                                captureDspOrigin()
                                onOpenDspControl()
                            },
                            modifier = dspLaunchModifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Equalizer,
                                contentDescription = "均衡器与 DSP",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = { showSleepTimerSheet = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "睡眠定时",
                                tint = if (sleepTimer.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = { showSpeedSheet = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            if (abs(state.playbackSpeed - 1.0f) >= 0.01f) {
                                Text(
                                    text = "${state.playbackSpeed}x",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = "倍速",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (currentAudio != null) {
                            IconButton(
                                onClick = { showTagEditor = true },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "编辑标签",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { showQueueSheet = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "播放队列",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (isGlass) {
                AppleLiquidGlassBox(
                    shape = RoundedCornerShape(26.dp),
                    cornerRadius = 26.dp,
                    intensity = AetherGlassIntensity.PROMINENT,
                    useDynamicBackdrop = true,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    deckInnerContent()
                }
            } else {
                deckInnerContent()
            }
        }
    }

    if (isGlass) {
        val playerHazeState = rememberHazeState()
        val playerBackdropState = rememberAetherBackdropState(overArtwork = true)
        Box(modifier = modifier.fillMaxSize()) {
            // Dynamic live backdrop layer: full-bleed blurred album artwork + Palette aurora
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .aetherBackdropSource(playerBackdropState)
                    .hazeSource(state = playerHazeState),
            ) {
                AetherAmbientBackdrop(accentColor = animatedTopColor) {
                    val albumId = currentAudio?.albumId
                    if (albumId != null && albumId > 0L) {
                        val artBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(if (liquid) 8.dp else 36.dp)
                        } else {
                            Modifier
                        }
                        AsyncImage(
                            model = "content://media/external/audio/albumart/$albumId",
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = if (liquid) 0.81f else 0.62f,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(artBlur),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            surfaceColor.copy(alpha = if (liquid) 0.32f else 0.22f),
                                            surfaceColor.copy(alpha = if (liquid) 0.12f else 0.36f),
                                            surfaceColor.copy(alpha = if (liquid) 0.21f else 0.60f),
                                        ),
                                    ),
                                ),
                        )
                    }
                }
            }

            // Floating Apple Liquid Glass controls dynamically refracting the real album artwork
            CompositionLocalProvider(
                LocalHazeState provides playerHazeState,
                LocalBackdropState provides playerBackdropState,
            ) {
                playerContent()
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            animatedTopColor,
                            surfaceColor.copy(alpha = 0.94f),
                            surfaceColor,
                        ),
                    ),
                ),
        ) {
            playerContent()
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
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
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
        ModalBottomSheet(onDismissRequest = { showSleepTimerSheet = false }) {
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
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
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

@Composable
private fun SyncedLyricsPane(
    document: LyricsDocument?,
    positionMs: Long,
    userOffsetMs: Long,
    fontSizeSp: Float,
    onSeekToMs: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onCycleFontSize: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (document == null || document.lines.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("未找到歌词", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "支持同目录同名 .lrc 歌词文件与音频内嵌 LYRICS 标签",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return
        }

        val effectiveOffset = document.offsetMs + userOffsetMs
        val activeIndex = remember(document, positionMs, effectiveOffset) {
            if (!document.isSynced) -1 else {
                val adj = positionMs + effectiveOffset
                document.lines.indexOfLast { it.startTimeMs <= adj }
            }
        }

        val listState = rememberLazyListState()
        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0) {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(vertical = 48.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(document.lines) { idx, line ->
                val isActive = idx == activeIndex
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = document.isSynced) {
                            onSeekToMs((line.startTimeMs - effectiveOffset).coerceAtLeast(0L))
                        }
                        .padding(vertical = 4.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = line.text,
                        fontSize = if (isActive) (fontSizeSp + 2f).sp else fontSizeSp.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                        },
                        textAlign = TextAlign.Center,
                    )
                    if (!line.translation.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = line.translation!!,
                            fontSize = (fontSizeSp - 4f).coerceAtLeast(12f).sp,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            },
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Offset & font controls (single-line compact pills so labels never wrap)
        val conciseSource = remember(document.source) {
            document.source.substringBefore(" (").ifBlank { "歌词" }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { onAdjustOffset(-500L) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("-0.5s", maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = onResetOffset,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    text = if (userOffsetMs == 0L) conciseSource else "${userOffsetMs / 1000f}s",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = { onAdjustOffset(500L) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("+0.5s", maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = onCycleFontSize,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("字号", maxLines = 1, softWrap = false)
            }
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
        AlertDialog(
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
            .navigationBarsPadding()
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
                            MaterialTheme.colorScheme.surfaceContainerHigh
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
            .navigationBarsPadding()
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
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
    AlertDialog(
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
            TextButton(onClick = onOpenDsp) { Text("打开 DSP 控制台") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
