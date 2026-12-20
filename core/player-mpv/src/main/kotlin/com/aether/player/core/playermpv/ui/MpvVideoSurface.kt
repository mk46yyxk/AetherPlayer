package com.aether.player.core.playermpv.ui

import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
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
import com.aether.player.core.model.VideoAspectRatio
import com.aether.player.core.playerapi.PlaybackController
import com.aether.player.core.playerapi.VideoSurfaceHandle

class MpvSurfaceHandle(
    val surfaceView: SurfaceView,
) : VideoSurfaceHandle

/**
 * Compose SurfaceView container for the pluggable libmpv engine.
 * Attaches/detaches cleanly via [PlaybackController] without leaking libmpv into UI features.
 */
@Composable
fun MpvVideoSurface(
    playbackController: PlaybackController,
    aspectRatio: VideoAspectRatio,
    modifier: Modifier = Modifier,
    zoomScale: Float = 1f,
    panX: Float = 0f,
    panY: Float = 0f,
) {
    val context = LocalContext.current
    val surfaceView = remember(context) {
        SurfaceView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            keepScreenOn = true
        }
    }
    val handle = remember(surfaceView) { MpvSurfaceHandle(surfaceView) }

    DisposableEffect(playbackController, handle) {
        playbackController.attachVideoSurface(handle)
        onDispose {
            playbackController.detachVideoSurface()
        }
    }

    val ratioModifier = when (aspectRatio) {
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
            factory = { surfaceView },
            modifier = ratioModifier,
        )
    }
}
