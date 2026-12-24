package com.aether.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFramePercent
import com.aether.player.core.designsystem.component.AETHER_WINDOW_CLOSE_DURATION_MS
import com.aether.player.core.designsystem.component.AETHER_WINDOW_OPEN_DURATION_MS
import com.aether.player.core.designsystem.component.AetherEmphasizedAccelerate
import com.aether.player.core.designsystem.component.AetherEmphasizedDecelerate
import com.aether.player.core.designsystem.component.AetherExpandingWindowContainer
import com.aether.player.core.designsystem.component.LiquidDockDestination
import com.aether.player.core.designsystem.component.LiquidGlassFloatingDock
import com.aether.player.core.designsystem.component.LiquidGlassProgressiveTopBar
import com.aether.player.core.designsystem.component.LocalBackdropState
import com.aether.player.core.designsystem.component.LocalWindowTransitionState
import com.aether.player.core.designsystem.component.MiniPlayerBar
import com.aether.player.core.designsystem.component.SolidDraggableNavigationBar
import com.aether.player.core.designsystem.component.aetherBackdropSource
import com.aether.player.core.designsystem.component.rememberAetherBackdropState
import com.aether.player.core.designsystem.component.rememberAetherWindowTransitionState
import com.aether.player.core.designsystem.theme.LocalFloatingChromeInsets
import com.aether.player.core.designsystem.theme.LocalHazeState
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackState
import com.aether.player.core.playerapi.EngineId
import com.aether.player.core.playerapi.PlaybackController
import com.aether.player.core.playermedia3.ui.AetherVideoSurface
import com.aether.player.core.playermpv.ui.MpvVideoSurface
import com.aether.player.feature.browser.BrowserScreen
import com.aether.player.feature.dsp.DspControlScreen
import com.aether.player.feature.music.MusicLibraryScreen
import com.aether.player.feature.music.MusicPlayerScreen
import com.aether.player.feature.settings.SettingsScreen
import com.aether.player.feature.video.VideoLibraryScreen
import com.aether.player.feature.video.VideoPlayerScreen
import com.aether.player.navigation.BrowseRoute
import com.aether.player.navigation.DspRoute
import com.aether.player.navigation.MusicPlayerRoute
import com.aether.player.navigation.MusicRoute
import com.aether.player.navigation.SettingsRoute
import com.aether.player.navigation.TopLevelDestination
import com.aether.player.navigation.VideoPlayerRoute
import com.aether.player.navigation.VideoRoute
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.SharedFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AetherAppShell(
    playbackState: PlaybackState,
    playbackController: PlaybackController,
    externalOpenEvents: SharedFlow<MediaType>,
    isInPictureInPicture: Boolean,
    onRequestPip: () -> Unit,
    onVideoPlayerActiveChanged: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val activeEngineId by playbackController.activeEngineId.collectAsStateWithLifecycle()
    val isGlass = isLiquidGlassStyle
    val windowTransitionState = rememberAetherWindowTransitionState()

    val isVideoPlayerRoute = currentDestination?.hasRoute(VideoPlayerRoute::class) == true
    val isDspRoute = currentDestination?.hasRoute(DspRoute::class) == true
    val isFullScreenPlayer = currentDestination.isFullscreenRoute()

    LaunchedEffect(isVideoPlayerRoute) {
        onVideoPlayerActiveChanged(isVideoPlayerRoute)
    }

    val currentTopLevel = TopLevelDestination.entries.firstOrNull { dest ->
        currentDestination?.hasRoute(dest.route::class) == true
    } ?: TopLevelDestination.MUSIC

    val headerTitle = if (currentTopLevel == TopLevelDestination.MUSIC) {
        "歌曲"
    } else {
        currentTopLevel.label
    }

    LaunchedEffect(externalOpenEvents) {
        externalOpenEvents.collect { type ->
            windowTransitionState.clearOrigin()
            val targetRoute: Any = when (type) {
                MediaType.AUDIO -> MusicPlayerRoute
                MediaType.VIDEO -> VideoPlayerRoute
            }
            navController.navigate(targetRoute) {
                launchSingleTop = true
            }
        }
    }

    fun navigateTopLevel(destination: TopLevelDestination) {
        if (navController.currentDestination?.hasRoute(destination.route::class) == true) return
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val activeMedia = playbackState.currentMedia
    val dockDestinations = TopLevelDestination.entries.map { destination ->
        LiquidDockDestination(
            label = destination.label,
            icon = destination.icon,
            selected = currentDestination?.hasRoute(destination.route::class) == true,
            onClick = { navigateTopLevel(destination) },
        )
    }

    CompositionLocalProvider(LocalWindowTransitionState provides windowTransitionState) {
        if (isGlass) {
            // Apple iOS 26 Real-Time Optical Liquid Glass Layout:
            // - `shellBackdropState` feeds Android 13+ AGSL GPU convex lens refraction + chromatic dispersion
            //   + dual-arc Fresnel specular rim to floating capsules & draggable dock.
            // - `shellHazeState` powers seamless top Progressive Gaussian Blur and Android 8-12 fallback.
            val shellHazeState = rememberHazeState()
            val shellBackdropState = rememberAetherBackdropState()
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val floatingInsets = PaddingValues(
                top = statusBarTop + 62.dp,
                bottom = navBarBottom + 84.dp + if (activeMedia != null) 74.dp else 0.dp,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                // 1. Live scrollable content layer captured as sibling optical backdrop source
                CompositionLocalProvider(
                    LocalFloatingChromeInsets provides floatingInsets,
                    LocalHazeState provides null,
                    LocalBackdropState provides null,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (!isFullScreenPlayer) {
                                    Modifier
                                        .aetherBackdropSource(shellBackdropState)
                                        .hazeSource(state = shellHazeState)
                                } else {
                                    Modifier
                                },
                            )
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        AetherNavHost(
                            navController = navController,
                            playbackController = playbackController,
                            activeEngineId = activeEngineId,
                            isInPictureInPicture = isInPictureInPicture,
                            isDspOpen = isDspRoute,
                            topLevelContentPadding = PaddingValues(0.dp),
                            onRequestPip = onRequestPip,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Fade the exposed strip underneath the dock. The captured layer
                // remains untouched, so the rim can still sample full-color pixels.
                if (com.aether.player.core.designsystem.theme.isRefractiveGlass && !isFullScreenPlayer) {
                    val canvas = MaterialTheme.colorScheme.background
                    val extra = if (activeMedia == null) 0.dp else 74.dp
                    Box(
                        Modifier.align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(navBarBottom + 90.dp + extra)
                            .background(
                                Brush.verticalGradient(
                                    0f to canvas.copy(alpha = 0f),
                                    0.40f to canvas.copy(alpha = if (activeMedia == null) 0.31f else 0.995f),
                                    0.73f to canvas.copy(alpha = 0.99f),
                                    1f to canvas,
                                ),
                            ),
                    )
                }

                // 2. Sibling Apple Liquid Glass Chrome with smooth enter/exit transitions
                CompositionLocalProvider(
                    LocalHazeState provides shellHazeState,
                    LocalBackdropState provides shellBackdropState,
                ) {
                    AnimatedVisibility(
                        visible = !isFullScreenPlayer,
                        enter = slideInVertically(
                            animationSpec = tween(300, easing = AetherEmphasizedDecelerate),
                            initialOffsetY = { -it / 2 },
                        ) + fadeIn(tween(240)),
                        exit = slideOutVertically(
                            animationSpec = tween(220, easing = AetherEmphasizedAccelerate),
                            targetOffsetY = { -it / 2 },
                        ) + fadeOut(tween(180)),
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        LiquidGlassProgressiveTopBar(
                            title = headerTitle,
                            hazeState = shellHazeState,
                        )
                    }

                    AnimatedVisibility(
                        visible = !isFullScreenPlayer,
                        enter = slideInVertically(
                            animationSpec = tween(300, easing = AetherEmphasizedDecelerate),
                            initialOffsetY = { it / 2 },
                        ) + fadeIn(tween(240)),
                        exit = slideOutVertically(
                            animationSpec = tween(220, easing = AetherEmphasizedAccelerate),
                            targetOffsetY = { it / 2 },
                        ) + fadeOut(tween(180)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AnimatedVisibility(
                                visible = activeMedia != null,
                                enter = slideInVertically(tween(260, easing = AetherEmphasizedDecelerate)) { it / 2 } + fadeIn(tween(220)),
                                exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160)),
                            ) {
                                activeMedia?.let { media ->
                                    AetherMiniPlayerHost(
                                        activeMedia = media,
                                        playbackState = playbackState,
                                        activeEngineId = activeEngineId,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSkipNext = onSkipNext,
                                        onOpenPlayer = { target ->
                                            navController.navigate(target) { launchSingleTop = true }
                                        },
                                    )
                                }
                            }

                            LiquidGlassFloatingDock(destinations = dockDestinations)
                        }
                    }
                }
            }
        } else {
            // Classic Material 3 Solid Layout with draggable bottom selection pill & zero-jump fullscreen expand
            val density = LocalDensity.current
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            var measuredTopBarDp by remember { mutableStateOf(statusBarTop + 64.dp) }
            var measuredBottomBarDp by remember { mutableStateOf(navBarBottom + 74.dp) }

            val solidTopLevelPadding = PaddingValues(
                top = measuredTopBarDp,
                bottom = 0.dp,
            )
            val solidFloatingBottomInsets = PaddingValues(
                top = 0.dp,
                bottom = measuredBottomBarDp,
            )

            CompositionLocalProvider(
                LocalFloatingChromeInsets provides solidFloatingBottomInsets,
                LocalHazeState provides null,
                LocalBackdropState provides null,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AetherNavHost(
                        navController = navController,
                        playbackController = playbackController,
                        activeEngineId = activeEngineId,
                        isInPictureInPicture = isInPictureInPicture,
                        isDspOpen = isDspRoute,
                        topLevelContentPadding = solidTopLevelPadding,
                        onRequestPip = onRequestPip,
                        modifier = Modifier.fillMaxSize(),
                    )

                    AnimatedVisibility(
                        visible = !isFullScreenPlayer,
                        enter = slideInVertically(
                            animationSpec = tween(280, easing = AetherEmphasizedDecelerate),
                            initialOffsetY = { -it / 2 },
                        ) + fadeIn(tween(220)),
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = AetherEmphasizedAccelerate),
                            targetOffsetY = { -it / 2 },
                        ) + fadeOut(tween(160)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                if (!isFullScreenPlayer && size.height > 0) {
                                    measuredTopBarDp = with(density) { size.height.toDp() }
                                }
                            },
                    ) {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = if (currentTopLevel == TopLevelDestination.MUSIC) {
                                        "AetherPlayer"
                                    } else {
                                        currentTopLevel.label
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            },
                        )
                    }

                    AnimatedVisibility(
                        visible = !isFullScreenPlayer,
                        enter = slideInVertically(
                            animationSpec = tween(280, easing = AetherEmphasizedDecelerate),
                            initialOffsetY = { it / 2 },
                        ) + fadeIn(tween(220)),
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = AetherEmphasizedAccelerate),
                            targetOffsetY = { it / 2 },
                        ) + fadeOut(tween(160)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                if (!isFullScreenPlayer && size.height > 0) {
                                    measuredBottomBarDp = with(density) { size.height.toDp() }
                                }
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                            MaterialTheme.colorScheme.surfaceContainer,
                                        ),
                                    ),
                                ),
                        ) {
                            AnimatedVisibility(
                                visible = activeMedia != null,
                                enter = slideInVertically(tween(240, easing = AetherEmphasizedDecelerate)) { it / 2 } + fadeIn(tween(200)),
                                exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(150)),
                            ) {
                                activeMedia?.let { media ->
                                    AetherMiniPlayerHost(
                                        activeMedia = media,
                                        playbackState = playbackState,
                                        activeEngineId = activeEngineId,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSkipNext = onSkipNext,
                                        onOpenPlayer = { target ->
                                            navController.navigate(target) { launchSingleTop = true }
                                        },
                                    )
                                }
                            }

                            SolidDraggableNavigationBar(destinations = dockDestinations)
                        }
                    }
                }
            }
        }
    }
}

private fun NavDestination?.topLevelIndex(): Int? = when {
    this == null -> null
    hasRoute(MusicRoute::class) -> 0
    hasRoute(VideoRoute::class) -> 1
    hasRoute(BrowseRoute::class) -> 2
    hasRoute(SettingsRoute::class) -> 3
    else -> null
}

private fun NavDestination?.isFullscreenRoute(): Boolean =
    this != null && (
        hasRoute(MusicPlayerRoute::class) ||
            hasRoute(VideoPlayerRoute::class) ||
            hasRoute(DspRoute::class)
        )

@Composable
private fun AetherMiniPlayerHost(
    activeMedia: PlayableMedia,
    playbackState: PlaybackState,
    activeEngineId: EngineId?,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenPlayer: (Any) -> Unit,
) {
    val context = LocalContext.current
    val subtitle = when (activeMedia) {
        is PlayableMedia.Audio -> activeMedia.track.artist.ifBlank { "未知艺术家" }
        is PlayableMedia.Video -> if (playbackState.backgroundAudioEnabled) {
            "后台纯音频播放中"
        } else {
            activeMedia.item.resolutionBadge.ifBlank { "视频播放中" }
        }
        is PlayableMedia.External -> if (activeEngineId == EngineId.MPV) {
            "libmpv Pro 播放中"
        } else {
            "网络 / 外部媒体"
        }
    }
    val badge = when (activeMedia) {
        is PlayableMedia.Audio -> activeMedia.track.compactQualityBadge
        is PlayableMedia.Video -> activeMedia.item.videoCodec
        is PlayableMedia.External -> if (activeEngineId == EngineId.MPV) "MPV" else null
    }
    val isHiResBadge = (activeMedia as? PlayableMedia.Audio)?.track?.isHiRes == true
    val isLosslessBadge = (activeMedia as? PlayableMedia.Audio)?.track?.isLossless == true
    val progress = if (playbackState.durationMs > 0L) {
        playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()
    } else {
        0f
    }

    val artworkModel: Any? = when (activeMedia) {
        is PlayableMedia.Audio -> activeMedia.track.albumId?.takeIf { it > 0L }?.let {
            "content://media/external/audio/albumart/$it"
        }
        is PlayableMedia.Video -> remember(activeMedia.item.uri) {
            ImageRequest.Builder(context)
                .data(activeMedia.item.uri)
                .videoFramePercent(0.15)
                .build()
        }
        is PlayableMedia.External -> null
    }

    MiniPlayerBar(
        title = activeMedia.title,
        subtitle = subtitle,
        badge = badge,
        isHiResBadge = isHiResBadge,
        isLosslessBadge = isLosslessBadge,
        isPlaying = playbackState.isPlaying,
        progress = progress,
        onTogglePlayPause = onTogglePlayPause,
        onSkipNext = onSkipNext,
        onOpenPlayer = {
            val target: Any = if (activeMedia.mediaType == MediaType.VIDEO) {
                VideoPlayerRoute
            } else {
                MusicPlayerRoute
            }
            onOpenPlayer(target)
        },
        artworkContent = if (artworkModel != null) {
            {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = activeMedia.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            null
        },
    )
}

@Composable
private fun AetherNavHost(
    navController: NavHostController,
    playbackController: PlaybackController,
    activeEngineId: EngineId?,
    isInPictureInPicture: Boolean,
    isDspOpen: Boolean,
    topLevelContentPadding: PaddingValues,
    onRequestPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liquidMotion = com.aether.player.core.designsystem.theme.isRefractiveGlass
    NavHost(
        navController = navController,
        startDestination = MusicRoute,
        modifier = modifier,
        enterTransition = {
            val fromIdx = initialState.destination.topLevelIndex()
            val toIdx = targetState.destination.topLevelIndex()
            when {
                targetState.destination.isFullscreenRoute() -> {
                    // Keep transition alive for the exact GPU window expansion duration
                    fadeIn(
                        animationSpec = tween(AETHER_WINDOW_OPEN_DURATION_MS),
                        initialAlpha = 0.99f,
                    )
                }
                fromIdx != null && toIdx != null -> {
                    val dir = if (toIdx >= fromIdx) 1 else -1
                    slideInHorizontally(
                        animationSpec = if (liquidMotion) {
                            androidx.compose.animation.core.spring(dampingRatio = 0.76f, stiffness = 670f)
                        } else tween(290, easing = AetherEmphasizedDecelerate),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.22f * dir).toInt() },
                    ) + fadeIn(
                        animationSpec = tween(220),
                    ) + scaleIn(
                        initialScale = 0.975f,
                        animationSpec = if (liquidMotion) {
                            androidx.compose.animation.core.spring(dampingRatio = 0.76f, stiffness = 670f)
                        } else tween(290, easing = AetherEmphasizedDecelerate),
                    )
                }
                else -> fadeIn(tween(240))
            }
        },
        exitTransition = {
            val fromIdx = initialState.destination.topLevelIndex()
            val toIdx = targetState.destination.topLevelIndex()
            when {
                targetState.destination.isFullscreenRoute() -> {
                    scaleOut(
                        targetScale = 0.93f,
                        animationSpec = tween(AETHER_WINDOW_OPEN_DURATION_MS, easing = AetherEmphasizedDecelerate),
                    ) + fadeOut(
                        animationSpec = tween(260),
                        targetAlpha = 0.65f,
                    )
                }
                fromIdx != null && toIdx != null -> {
                    val dir = if (toIdx >= fromIdx) 1 else -1
                    slideOutHorizontally(
                        animationSpec = tween(260, easing = AetherEmphasizedDecelerate),
                        targetOffsetX = { fullWidth -> (-fullWidth * 0.16f * dir).toInt() },
                    ) + fadeOut(
                        animationSpec = tween(180),
                    ) + scaleOut(
                        targetScale = 0.975f,
                        animationSpec = tween(260, easing = AetherEmphasizedDecelerate),
                    )
                }
                else -> fadeOut(tween(200))
            }
        },
        popEnterTransition = {
            val fromIdx = initialState.destination.topLevelIndex()
            val toIdx = targetState.destination.topLevelIndex()
            when {
                initialState.destination.isFullscreenRoute() -> {
                    scaleIn(
                        initialScale = 0.93f,
                        animationSpec = tween(AETHER_WINDOW_CLOSE_DURATION_MS, easing = AetherEmphasizedDecelerate),
                    ) + fadeIn(
                        animationSpec = tween(240),
                        initialAlpha = 0.65f,
                    )
                }
                fromIdx != null && toIdx != null -> {
                    val dir = if (toIdx >= fromIdx) 1 else -1
                    slideInHorizontally(
                        animationSpec = if (liquidMotion) {
                            androidx.compose.animation.core.spring(dampingRatio = 0.76f, stiffness = 670f)
                        } else tween(290, easing = AetherEmphasizedDecelerate),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.22f * dir).toInt() },
                    ) + fadeIn(tween(220))
                }
                else -> fadeIn(tween(240))
            }
        },
        popExitTransition = {
            val fromIdx = initialState.destination.topLevelIndex()
            val toIdx = targetState.destination.topLevelIndex()
            when {
                initialState.destination.isFullscreenRoute() -> {
                    // Keep transition alive while AetherExpandingWindowContainer shrinks back to origin
                    fadeOut(
                        animationSpec = tween(AETHER_WINDOW_CLOSE_DURATION_MS),
                        targetAlpha = 0.99f,
                    )
                }
                fromIdx != null && toIdx != null -> {
                    val dir = if (toIdx >= fromIdx) 1 else -1
                    slideOutHorizontally(
                        animationSpec = tween(260, easing = AetherEmphasizedDecelerate),
                        targetOffsetX = { fullWidth -> (-fullWidth * 0.16f * dir).toInt() },
                    ) + fadeOut(tween(180))
                }
                else -> fadeOut(tween(200))
            }
        },
    ) {
        composable<MusicRoute> {
            MusicLibraryScreen(
                onOpenNowPlaying = {
                    navController.navigate(MusicPlayerRoute) { launchSingleTop = true }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(topLevelContentPadding),
            )
        }
        composable<VideoRoute> {
            VideoLibraryScreen(
                onOpenVideoPlayer = {
                    navController.navigate(VideoPlayerRoute) { launchSingleTop = true }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(topLevelContentPadding),
            )
        }
        composable<BrowseRoute> {
            BrowserScreen(
                onOpenAudioPlayer = {
                    navController.navigate(MusicPlayerRoute) { launchSingleTop = true }
                },
                onOpenVideoPlayer = {
                    navController.navigate(VideoPlayerRoute) { launchSingleTop = true }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(topLevelContentPadding),
            )
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onOpenDspControl = {
                    navController.navigate(DspRoute) { launchSingleTop = true }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(topLevelContentPadding),
            )
        }
        composable<MusicPlayerRoute> {
            AetherExpandingWindowContainer(
                containsHardwareSurfaceView = false,
                collapseOnExit = !isDspOpen,
            ) {
                MusicPlayerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDspControl = {
                        navController.navigate(DspRoute) { launchSingleTop = true }
                    },
                )
            }
        }
        composable<DspRoute> {
            AetherExpandingWindowContainer(
                containsHardwareSurfaceView = false,
            ) {
                DspControlScreen(
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable<VideoPlayerRoute> {
            AetherExpandingWindowContainer(
                containsHardwareSurfaceView = true,
            ) {
                VideoPlayerScreen(
                    onBack = { navController.popBackStack() },
                    isInPictureInPicture = isInPictureInPicture,
                    onRequestPip = onRequestPip,
                    videoSurface = { ratio, subStyle, zoom, panX, panY, surfaceModifier ->
                        // Seamless dual-engine surface dispatch without touching :feature:video
                        if (activeEngineId == EngineId.MPV) {
                            MpvVideoSurface(
                                playbackController = playbackController,
                                aspectRatio = ratio,
                                zoomScale = zoom,
                                panX = panX,
                                panY = panY,
                                modifier = surfaceModifier,
                            )
                        } else {
                            AetherVideoSurface(
                                playbackController = playbackController,
                                aspectRatio = ratio,
                                subtitleStyle = subStyle,
                                zoomScale = zoom,
                                panX = panX,
                                panY = panY,
                                modifier = surfaceModifier,
                            )
                        }
                    },
                )
            }
        }
    }
}
