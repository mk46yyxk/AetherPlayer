package com.aether.player.core.playermedia3.ui

import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.aether.player.core.model.SubtitleStyle
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.playerapi.PlaybackController
import com.aether.player.core.playerapi.VideoSurfaceHandle

class Media3SurfaceHandle(
    val playerView: PlayerView,
) : VideoSurfaceHandle

@OptIn(UnstableApi::class)
internal fun applySubtitleStyleToPlayerView(
    playerView: PlayerView,
    style: SubtitleStyle,
) {
    val subView = playerView.subtitleView ?: return
    val captionStyle = CaptionStyleCompat(
        style.textColorArgb.toInt(),
        style.backgroundColorArgb.toInt(),
        Color.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        style.strokeColorArgb.toInt(),
        if (style.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT,
    )
    subView.setApplyEmbeddedStyles(true)
    subView.setApplyEmbeddedFontSizes(false)
    subView.setStyle(captionStyle)
    subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp.coerceIn(12f, 36f))
    subView.setBottomPaddingFraction(style.bottomPaddingFraction.coerceIn(0.02f, 0.35f))
}

/**
 * Engine-agnostic Compose video rendering container supporting:
 * - SurfaceView default rendering (HDR10 / HLG / Dolby Vision accurate & power efficient)
 * - All 6 aspect ratio modes (FIT, FILL, STRETCH, 16:9, 4:3, 21:9)
 * - Pinch-to-zoom & pan transform matrix
 * - Live SubtitleView styling (font size, text/stroke/background color, bottom padding, bold)
 */
@OptIn(UnstableApi::class)
@Composable
fun AetherVideoSurface(
    playbackController: PlaybackController,
    aspectRatio: VideoAspectRatio,
    modifier: Modifier = Modifier,
    subtitleStyle: SubtitleStyle = SubtitleStyle(),
    zoomScale: Float = 1f,
    panX: Float = 0f,
    panY: Float = 0f,
) {
    val context = LocalContext.current
    val playerView = remember(context) {
        PlayerView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            useController = false
            keepScreenOn = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        }
    }
    val surfaceHandle = remember(playerView) { Media3SurfaceHandle(playerView) }

    DisposableEffect(playbackController, surfaceHandle) {
        playbackController.attachVideoSurface(surfaceHandle)
        onDispose {
            playbackController.detachVideoSurface()
        }
    }

    val containerRatioModifier = when (aspectRatio) {
        VideoAspectRatio.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
        VideoAspectRatio.RATIO_4_3 -> Modifier.aspectRatio(4f / 3f)
        VideoAspectRatio.RATIO_21_9 -> Modifier.aspectRatio(21f / 9f)
        else -> Modifier.fillMaxSize()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = zoomScale.coerceIn(1f, 3f)
                scaleY = zoomScale.coerceIn(1f, 3f)
                translationX = panX
                translationY = panY
            },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { playerView },
            update = { view ->
                view.resizeMode = when (aspectRatio) {
                    VideoAspectRatio.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    VideoAspectRatio.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    VideoAspectRatio.STRETCH,
                    VideoAspectRatio.RATIO_16_9,
                    VideoAspectRatio.RATIO_4_3,
                    VideoAspectRatio.RATIO_21_9,
                    -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
                applySubtitleStyleToPlayerView(view, subtitleStyle)
            },
            modifier = containerRatioModifier,
        )
    }
}
