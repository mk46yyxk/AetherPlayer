package com.aether.player.feature.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.AetherModalBottomSheet
import com.aether.player.core.designsystem.component.AetherSlimSlider
import com.aether.player.core.designsystem.component.LocalMenuBackdrop
import com.aether.player.core.designsystem.component.aetherBackdropSource
import com.aether.player.core.designsystem.component.aetherFilterChipBorder
import com.aether.player.core.designsystem.component.aetherFilterChipColors
import com.aether.player.core.designsystem.component.liquidGlassSurface
import com.aether.player.core.designsystem.component.rememberAetherBackdropState
import com.aether.player.core.designsystem.theme.AetherHdrCyan
import com.aether.player.core.designsystem.theme.AetherHiResGold
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.MediaTrackInfo
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.TrackType
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.model.VideoChapter
import com.aether.player.core.model.VideoOrientationMode
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoPlayerScreen(
    onBack: () -> Unit,
    isInPictureInPicture: Boolean,
    onRequestPip: () -> Unit,
    videoSurface: @Composable (
        aspectRatio: VideoAspectRatio,
        subtitleStyle: SubtitleStyle,
        zoomScale: Float,
        panX: Float,
        panY: Float,
        modifier: Modifier,
    ) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoLibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val state by viewModel.playbackState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val orientationMode by viewModel.orientationMode.collectAsStateWithLifecycle()

    val maxStreamVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    val gestureMachine = remember {
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val initialVolPct = ((currentVol.toFloat() / maxStreamVolume.toFloat()) * 100f).toInt()
        VideoGestureStateMachine(initialBrightness = 0.5f, initialVolumePercent = initialVolPct)
    }
    var gestureState by remember { mutableStateOf(gestureMachine.state) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    var controlsVisible by remember { mutableStateOf(true) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var showTrackAndSubtitleSheet by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    val menuVisible = showTrackAndSubtitleSheet || showToolsSheet
    // Never record the hardware video surface. The menu samples only the composited HUD.
    val menuBackdrop = if (isLiquidGlassStyle && menuVisible) rememberAetherBackdropState() else null
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
        viewModel.attachExternalSubtitle(uri.toString(), name)
    }

    // Apply immersive fullscreen system bars while playing
    DisposableEffect(activity, view) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.let {
                val attrs = it.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                it.attributes = attrs
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            viewModel.persistCurrentVideoProgress()
            if (!viewModel.playbackState.value.backgroundAudioEnabled && !isInPictureInPicture) {
                viewModel.pause()
            }
        }
    }

    // Apply user screen orientation preference
    LaunchedEffect(orientationMode, activity) {
        activity?.requestedOrientation = when (orientationMode) {
            VideoOrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            VideoOrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            VideoOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            VideoOrientationMode.REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        }
    }

    // Auto-hide controls after 4s while playing
    LaunchedEffect(controlsVisible, state.isPlaying, isScrubbing, gestureState.isLocked, menuVisible) {
        if (controlsVisible && state.isPlaying && !isScrubbing && !gestureState.isLocked && !menuVisible) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    // Auto-hide unlock affordance chip after 3s
    LaunchedEffect(unlockButtonVisible) {
        if (unlockButtonVisible) {
            delay(3_000L)
            unlockButtonVisible = false
        }
    }

    // Auto-clear transient HUD text (e.g. double-tap or reset zoom)
    LaunchedEffect(gestureState.hudText, gestureState.activeGesture) {
        if (gestureState.hudText != null && gestureState.activeGesture == ActiveVideoGesture.NONE) {
            delay(900L)
            gestureState = gestureMachine.clearHud()
        }
    }

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val effectivePosMs = gestureState.seekPreviewMs ?: state.positionMs
    val progress = if (isScrubbing) {
        scrubProgress
    } else {
        (effectivePosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun applyHardwareBrightness(fraction: Float) {
        val window = activity?.window ?: return
        val attrs = window.attributes
        attrs.screenBrightness = fraction.coerceIn(0.01f, 1.0f)
        window.attributes = attrs
    }

    fun applyVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 200)
        if (clamped <= 100) {
            val streamIndex = ((clamped / 100f) * maxStreamVolume).toInt().coerceIn(0, maxStreamVolume)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, streamIndex, 0)
            viewModel.setVolumeBoostPercent(100)
        } else {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxStreamVolume, 0)
            viewModel.setVolumeBoostPercent(clamped)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewportSize = it }
            // Pinch-to-zoom & pan (2-finger transform)
            .pointerInput(gestureState.isLocked, viewportSize) {
                if (gestureState.isLocked) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pinchActive = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f || pan.x != 0f || pan.y != 0f) {
                                pinchActive = true
                                gestureState = gestureMachine.onPinchTransform(
                                    zoomFactor = zoom,
                                    panDeltaX = pan.x,
                                    panDeltaY = pan.y,
                                    width = viewportSize.width.toFloat(),
                                    height = viewportSize.height.toFloat(),
                                )
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (pinchActive) {
                        gestureState = gestureMachine.onPinchEnd()
                    }
                }
            }
            // Tap, Double-Tap (left rewind / center pause / right forward), Long-Press 2x speed
            .pointerInput(gestureState.isLocked, viewportSize, preferences.doubleTapSeekSeconds) {
                detectTapGestures(
                    onTap = {
                        if (gestureState.isLocked) {
                            unlockButtonVisible = !unlockButtonVisible
                        } else {
                            controlsVisible = !controlsVisible
                        }
                    },
                    onDoubleTap = { offset ->
                        val action = gestureMachine.onDoubleTap(
                            tapX = offset.x,
                            width = viewportSize.width.toFloat(),
                            doubleTapSeekSeconds = preferences.doubleTapSeekSeconds,
                        )
                        gestureState = gestureMachine.state
                        when (action) {
                            is DoubleTapAction.SeekBy -> viewModel.seekBy(action.deltaMs)
                            DoubleTapAction.TogglePlayPause -> viewModel.togglePlayPause()
                            DoubleTapAction.Ignored -> Unit
                        }
                    },
                    onLongPress = {
                        val speed = gestureMachine.onLongPressStart(state.playbackSpeed, boostSpeed = 2.0f)
                        if (speed != null) {
                            gestureState = gestureMachine.state
                            viewModel.setPlaybackSpeed(speed)
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        val restoreSpeed = gestureMachine.onLongPressEnd()
                        if (restoreSpeed != null) {
                            gestureState = gestureMachine.state
                            viewModel.setPlaybackSpeed(restoreSpeed)
                        }
                    },
                )
            }
            // Single-finger drag: Left Brightness / Right Volume (0-200%) / Horizontal Seek
            .pointerInput(gestureState.isLocked, viewportSize) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val curVolPct = if (state.volumeBoostPercent > 100) {
                            state.volumeBoostPercent
                        } else {
                            ((curVol.toFloat() / maxStreamVolume.toFloat()) * 100f).toInt()
                        }
                        val curBright = activity?.window?.attributes?.screenBrightness
                            ?.takeIf { it > 0f } ?: gestureState.brightnessFraction
                        gestureMachine.syncHardwareState(curBright, curVolPct)
                        gestureMachine.onDragStart(
                            startX = startOffset.x,
                            width = viewportSize.width.toFloat(),
                            currentPositionMs = state.positionMs,
                        )
                    },
                    onDrag = { change, dragAmount ->
                        if (!gestureState.isLocked) {
                            change.consume()
                            val updated = gestureMachine.onDragDelta(
                                dx = dragAmount.x,
                                dy = dragAmount.y,
                                width = viewportSize.width.toFloat(),
                                height = viewportSize.height.toFloat(),
                                durationMs = state.durationMs,
                            )
                            gestureState = updated
                            when (updated.activeGesture) {
                                ActiveVideoGesture.BRIGHTNESS -> applyHardwareBrightness(updated.brightnessFraction)
                                ActiveVideoGesture.VOLUME -> applyVolumePercent(updated.volumePercent)
                                else -> Unit
                            }
                        }
                    },
                    onDragEnd = {
                        val committedSeek = gestureMachine.onDragEnd()
                        gestureState = gestureMachine.state
                        if (committedSeek != null) {
                            viewModel.seekTo(committedSeek)
                        }
                    },
                    onDragCancel = {
                        gestureMachine.onDragEnd()
                        gestureState = gestureMachine.state
                    },
                )
            },
    ) {
        // 1. Engine-agnostic HDR SurfaceView video container
        videoSurface(
            state.aspectRatio,
            preferences.subtitleStyle,
            gestureState.zoomScale,
            gestureState.panX,
            gestureState.panY,
            Modifier.fillMaxSize(),
        )

        // In Picture-in-Picture mode, render pure video without any overlay chrome
        if (isInPictureInPicture) return@Box

        // 2. Active status banners (Long-press 2x speed, A-B loop, Auto HW->SW notice)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (gestureState.isLongPressSpeedActive) {
                CapsuleHudBanner(
                    text = "⏩ ${gestureState.longPressSpeed}x 倍速播放中（松手恢复）",
                    accentColor = AetherHiResGold,
                )
            }
            if (state.abLoop.pointAMs != null) {
                val aStr = MediaFormatters.formatDuration(state.abLoop.pointAMs ?: 0L)
                val bStr = state.abLoop.pointBMs?.let { MediaFormatters.formatDuration(it) } ?: "--:--"
                CapsuleHudBanner(
                    text = "A-B 循环：$aStr → $bStr",
                    accentColor = AetherHdrCyan,
                )
            }
            state.activeDecoderFallbackNotice?.let { notice ->
                CapsuleHudBanner(text = notice, accentColor = AetherHiResGold)
            }
        }

        // 3. Center Capsule HUD for Gesture Feedback (Brightness / Volume 200% / Seek / Zoom)
        val isGlass = isLiquidGlassStyle
        val hudText = gestureState.hudText
        if (hudText != null && !gestureState.isLongPressSpeedActive) {
            Box(
                modifier = if (isGlass) {
                    Modifier
                        .align(Alignment.Center)
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(28.dp),
                            intensity = AetherGlassIntensity.DARK_OVERLAY,
                        )
                } else {
                    Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(24.dp))
                },
            ) {
                Text(
                    text = hudText,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (gestureState.activeGesture == ActiveVideoGesture.VOLUME && gestureState.volumePercent > 100) {
                        AetherHiResGold
                    } else {
                        Color.White
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }

        // 4. Child Lock Floating Unlock Button
        if (gestureState.isLocked && unlockButtonVisible) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(24.dp)
                    .then(
                        if (isGlass) {
                            Modifier.liquidGlassSurface(
                                shape = RoundedCornerShape(26.dp),
                                intensity = AetherGlassIntensity.DARK_OVERLAY,
                            )
                        } else {
                            Modifier.background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                        },
                    )
                    .clickable {
                        gestureState = gestureMachine.toggleLock()
                        controlsVisible = true
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = "解锁屏幕", tint = Color.White)
                Text("点击解锁", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }

        // 5. Full Control Overlay (hidden when locked)
        AnimatedVisibility(
            visible = controlsVisible && !gestureState.isLocked,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize().then(
                if (menuBackdrop != null) Modifier.aetherBackdropSource(menuBackdrop) else Modifier,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isGlass) {
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.42f),
                                ),
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.76f),
                                    Color.Black.copy(alpha = 0.14f),
                                    Color.Black.copy(alpha = 0.82f),
                                ),
                            )
                        },
                    ),
            ) {
                // Top Bar: Floating Glass Capsule in LIQUID_GLASS vs Docked Edge-to-Edge Bar in SOLID
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            horizontal = if (isGlass) 14.dp else 10.dp,
                            vertical = if (isGlass) 10.dp else 6.dp,
                        )
                        .then(
                            if (isGlass) {
                                Modifier
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(26.dp),
                                        intensity = AetherGlassIntensity.DARK_OVERLAY,
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            } else {
                                Modifier
                            },
                        )
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        viewModel.persistCurrentVideoProgress()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
                    }
                    Text(
                        text = state.currentMedia?.title ?: "视频播放",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    AssistChip(
                        onClick = viewModel::cycleDecoderMode,
                        label = {
                            val label = when (state.decoderMode) {
                                DecoderMode.AUTO -> "HW+"
                                DecoderMode.HARDWARE -> "HW"
                                DecoderMode.SOFTWARE -> "SW"
                                DecoderMode.MPV -> "MPV"
                            }
                            Text(label, color = Color.White)
                        },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.16f)),
                    )
                    IconButton(onClick = { showTrackAndSubtitleSheet = true }) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = "音轨与字幕", tint = Color.White)
                    }
                    IconButton(onClick = onRequestPip) {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "画中画", tint = Color.White)
                    }
                    IconButton(onClick = { showToolsSheet = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多工具", tint = Color.White)
                    }
                }

                // Center Transport Controls: Refractive Glass Orbs in LIQUID_GLASS vs Flat Buttons in SOLID
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .then(
                                if (isGlass) {
                                    Modifier.liquidGlassSurface(
                                        shape = CircleShape,
                                        intensity = AetherGlassIntensity.DARK_OVERLAY,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { viewModel.seekBy(-preferences.doubleTapSeekSeconds * 1000L) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "快退", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(if (isGlass) 74.dp else 68.dp)
                            .then(
                                if (isGlass) {
                                    Modifier.liquidGlassSurface(
                                        shape = CircleShape,
                                        intensity = AetherGlassIntensity.DARK_OVERLAY,
                                        tintColor = AetherHdrCyan,
                                    )
                                } else {
                                    Modifier.background(Color.White.copy(alpha = 0.24f), CircleShape)
                                },
                            )
                            .clickable(onClick = viewModel::togglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .then(
                                if (isGlass) {
                                    Modifier.liquidGlassSurface(
                                        shape = CircleShape,
                                        intensity = AetherGlassIntensity.DARK_OVERLAY,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { viewModel.seekBy(preferences.doubleTapSeekSeconds * 1000L) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "快进", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }

                // Bottom Controls: Detached Floating Glass Dock in LIQUID_GLASS vs Docked Scrubber in SOLID
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(
                            horizontal = if (isGlass) 14.dp else 16.dp,
                            vertical = if (isGlass) 12.dp else 10.dp,
                        )
                        .then(
                            if (isGlass) {
                                Modifier
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(28.dp),
                                        intensity = AetherGlassIntensity.DARK_OVERLAY,
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            } else {
                                Modifier
                            },
                        )
                        .align(Alignment.BottomCenter),
                ) {
                    AetherSlimSlider(
                        value = progress,
                        onValueChange = {
                            isScrubbing = true
                            scrubProgress = it
                        },
                        onValueChangeFinished = {
                            viewModel.seekTo((scrubProgress * durationMs).toLong())
                            isScrubbing = false
                        },
                        activeTrackColor = AetherHdrCyan,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                        thumbColor = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val shownMs = if (isScrubbing) (scrubProgress * durationMs).toLong() else effectivePosMs
                        Text(
                            text = "${MediaFormatters.formatDuration(shownMs)} / ${MediaFormatters.formatDuration(state.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    gestureState = gestureMachine.toggleLock()
                                    unlockButtonVisible = true
                                },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = "锁定屏幕", tint = Color.White)
                            }
                            IconButton(
                                onClick = viewModel::cycleOrientationMode,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(Icons.Rounded.ScreenRotation, contentDescription = "切换横竖屏", tint = Color.White)
                            }
                            IconButton(
                                onClick = viewModel::cycleAspectRatio,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "画面比例", tint = Color.White)
                            }
                            IconButton(
                                onClick = { viewModel.setBackgroundAudioEnabled(!state.backgroundAudioEnabled) },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "后台纯音频播放",
                                    tint = if (state.backgroundAudioEnabled) AetherHdrCyan else Color.White,
                                )
                            }
                            val nextSpeed = when {
                                state.playbackSpeed < 1.0f -> 1.0f
                                state.playbackSpeed < 1.25f -> 1.25f
                                state.playbackSpeed < 1.5f -> 1.5f
                                state.playbackSpeed < 2.0f -> 2.0f
                                state.playbackSpeed < 3.0f -> 3.0f
                                else -> 0.5f
                            }
                            AssistChip(
                                onClick = { viewModel.setPlaybackSpeed(nextSpeed) },
                                label = {
                                    Text(
                                        text = "${state.playbackSpeed}x",
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.16f)),
                            )
                        }
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalMenuBackdrop provides menuBackdrop) {
        // Track, External Subtitle (with GBK->UTF-8 auto-decode), Delay & Style Bottom Sheet
        if (showTrackAndSubtitleSheet) {
            AetherModalBottomSheet(onDismissRequest = { showTrackAndSubtitleSheet = false }) {
                TrackAndSubtitleSheetContent(
                    tracks = state.tracks,
                    audioDelayMs = state.audioDelayMs,
                    subtitleDelayMs = state.subtitleDelayMs,
                    subtitleStyle = preferences.subtitleStyle,
                    onSelectTrack = { id ->
                        viewModel.selectTrack(id)
                    },
                    onDisableSubtitles = viewModel::disableSubtitles,
                    onLoadExternalSubtitle = {
                        subtitlePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onAdjustAudioDelay = viewModel::adjustAudioDelay,
                    onResetAudioDelay = viewModel::resetAudioDelay,
                    onAdjustSubtitleDelay = viewModel::adjustSubtitleDelay,
                    onResetSubtitleDelay = viewModel::resetSubtitleDelay,
                    onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
                )
            }
        }

        // Advanced Video Tools Bottom Sheet (Decoder, Aspect Ratios, Orientation, A-B Loop, Chapters, Background Audio)
        if (showToolsSheet) {
            AetherModalBottomSheet(onDismissRequest = { showToolsSheet = false }) {
                VideoToolsSheetContent(
                    decoderMode = state.decoderMode,
                    aspectRatio = state.aspectRatio,
                    orientationMode = orientationMode,
                    backgroundAudioEnabled = state.backgroundAudioEnabled,
                    zoomScale = gestureState.zoomScale,
                    abLoopPointA = state.abLoop.pointAMs,
                    abLoopPointB = state.abLoop.pointBMs,
                    chapters = state.chapters,
                    onSelectDecoder = viewModel::setDecoderMode,
                    onSelectAspectRatio = viewModel::setAspectRatio,
                    onSelectOrientation = viewModel::setOrientationMode,
                    onToggleBackgroundAudio = viewModel::setBackgroundAudioEnabled,
                    onResetZoom = { gestureState = gestureMachine.resetZoom() },
                    onMarkA = viewModel::markAbPointA,
                    onMarkB = viewModel::markAbPointB,
                    onClearAb = viewModel::clearAbLoop,
                    onSelectChapter = { chapter ->
                        viewModel.seekToChapter(chapter)
                        showToolsSheet = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CapsuleHudBanner(text: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.72f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackAndSubtitleSheetContent(
    tracks: List<MediaTrackInfo>,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    subtitleStyle: SubtitleStyle,
    onSelectTrack: (String) -> Unit,
    onDisableSubtitles: () -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onAdjustAudioDelay: (Long) -> Unit,
    onResetAudioDelay: () -> Unit,
    onAdjustSubtitleDelay: (Long) -> Unit,
    onResetSubtitleDelay: () -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyle) -> Unit,
) {
    val audioTracks = tracks.filter { it.type == TrackType.AUDIO }
    val subtitleTracks = tracks.filter { it.type == TrackType.SUBTITLE }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("多音轨与同步", style = MaterialTheme.typography.titleMedium)
        if (audioTracks.isEmpty()) {
            Text("当前视频无可切换音轨", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            audioTracks.forEach { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrack(track.id) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = track.isSelected, onClick = { onSelectTrack(track.id) })
                    Text(text = track.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("音频同步延迟：${audioDelayMs} ms", style = MaterialTheme.typography.bodyMedium)
            Row {
                TextButton(onClick = { onAdjustAudioDelay(-50L) }) { Text("-50ms") }
                TextButton(onClick = onResetAudioDelay) { Text("归零") }
                TextButton(onClick = { onAdjustAudioDelay(50L) }) { Text("+50ms") }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("字幕轨道 (支持 ASS 特效与中文防乱码)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onLoadExternalSubtitle) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("外挂字幕")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onDisableSubtitles)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = subtitleTracks.none { it.isSelected }, onClick = onDisableSubtitles)
            Text("关闭字幕", style = MaterialTheme.typography.bodyLarge)
        }
        subtitleTracks.forEach { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(track.id) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = track.isSelected, onClick = { onSelectTrack(track.id) })
                Text(text = track.label, style = MaterialTheme.typography.bodyLarge)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("外挂字幕时间偏移：${subtitleDelayMs} ms", style = MaterialTheme.typography.bodyMedium)
            Row {
                TextButton(onClick = { onAdjustSubtitleDelay(-500L) }) { Text("-0.5s") }
                TextButton(onClick = onResetSubtitleDelay) { Text("归零") }
                TextButton(onClick = { onAdjustSubtitleDelay(500L) }) { Text("+0.5s") }
            }
        }

        HorizontalDivider()
        Text("字幕样式自定义", style = MaterialTheme.typography.titleMedium)

        Text("字号：${subtitleStyle.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = subtitleStyle.fontSizeSp,
            onValueChange = { onUpdateSubtitleStyle(subtitleStyle.copy(fontSizeSp = it)) },
            valueRange = 14f..32f,
        )

        Text("字幕底部高度：${(subtitleStyle.bottomPaddingFraction * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = subtitleStyle.bottomPaddingFraction,
            onValueChange = { onUpdateSubtitleStyle(subtitleStyle.copy(bottomPaddingFraction = it)) },
            valueRange = 0.03f..0.28f,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val colors = listOf(
                "纯白" to 0xFFFFFFFFL,
                "影院黄" to 0xFFFFE066L,
                "冰青" to 0xFF7DD3FCL,
            )
            colors.forEach { (label, argb) ->
                FilterChip(
                    selected = subtitleStyle.textColorArgb == argb,
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(subtitleStyle.textColorArgb == argb),
                    onClick = { onUpdateSubtitleStyle(subtitleStyle.copy(textColorArgb = argb)) },
                    label = { Text(label) },
                )
            }
            FilterChip(
                selected = subtitleStyle.bold,
                colors = aetherFilterChipColors(),
                border = aetherFilterChipBorder(subtitleStyle.bold),
                onClick = { onUpdateSubtitleStyle(subtitleStyle.copy(bold = !subtitleStyle.bold)) },
                label = { Text("粗体") },
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoToolsSheetContent(
    decoderMode: DecoderMode,
    aspectRatio: VideoAspectRatio,
    orientationMode: VideoOrientationMode,
    backgroundAudioEnabled: Boolean,
    zoomScale: Float,
    abLoopPointA: Long?,
    abLoopPointB: Long?,
    chapters: List<VideoChapter>,
    onSelectDecoder: (DecoderMode) -> Unit,
    onSelectAspectRatio: (VideoAspectRatio) -> Unit,
    onSelectOrientation: (VideoOrientationMode) -> Unit,
    onToggleBackgroundAudio: (Boolean) -> Unit,
    onResetZoom: () -> Unit,
    onMarkA: () -> Unit,
    onMarkB: () -> Unit,
    onClearAb: () -> Unit,
    onSelectChapter: (VideoChapter) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("解码器模式（硬解失败自动回退软解）", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                DecoderMode.AUTO to "自动 (HW+)",
                DecoderMode.HARDWARE to "强制硬解 (HW)",
                DecoderMode.SOFTWARE to "FFmpeg 软解 (SW)",
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = decoderMode == mode,
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(decoderMode == mode),
                    onClick = { onSelectDecoder(mode) },
                    label = { Text(label) },
                )
            }
        }

        Text("画面比例", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoAspectRatio.entries.forEach { ratio ->
                val label = when (ratio) {
                    VideoAspectRatio.FIT -> "自适应"
                    VideoAspectRatio.FILL -> "裁剪铺满"
                    VideoAspectRatio.STRETCH -> "拉伸"
                    VideoAspectRatio.RATIO_16_9 -> "16:9"
                    VideoAspectRatio.RATIO_4_3 -> "4:3"
                    VideoAspectRatio.RATIO_21_9 -> "21:9"
                }
                FilterChip(
                    selected = aspectRatio == ratio,
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(aspectRatio == ratio),
                    onClick = { onSelectAspectRatio(ratio) },
                    label = { Text(label) },
                )
            }
            if (zoomScale > 1.02f) {
                OutlinedButton(onClick = onResetZoom) { Text("重置缩放 (${(zoomScale * 100).toInt()}%)") }
            }
        }

        Text("屏幕方向", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoOrientationMode.entries.forEach { mode ->
                FilterChip(
                    selected = orientationMode == mode,
                    colors = aetherFilterChipColors(),
                    border = aetherFilterChipBorder(orientationMode == mode),
                    onClick = { onSelectOrientation(mode) },
                    label = { Text(mode.label) },
                )
            }
        }

        Text("A-B 区间循环（外语学习 / 片段精看）", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onMarkA) {
                Text(abLoopPointA?.let { "A: ${MediaFormatters.formatDuration(it)}" } ?: "标记 A 点")
            }
            OutlinedButton(onClick = onMarkB, enabled = abLoopPointA != null) {
                Text(abLoopPointB?.let { "B: ${MediaFormatters.formatDuration(it)}" } ?: "标记 B 点")
            }
            if (abLoopPointA != null || abLoopPointB != null) {
                TextButton(onClick = onClearAb) { Text("清除") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("后台纯音频播放模式", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "退出播放页或熄屏后继续在通知栏播放视频音轨",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = backgroundAudioEnabled, onCheckedChange = onToggleBackgroundAudio)
        }

        if (chapters.isNotEmpty()) {
            HorizontalDivider()
            Text("视频章节 (${chapters.size})", style = MaterialTheme.typography.titleMedium)
            chapters.forEach { chapter ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectChapter(chapter) }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${chapter.index}. ${chapter.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = MediaFormatters.formatDuration(chapter.startTimeMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
