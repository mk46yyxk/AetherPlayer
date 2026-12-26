package com.aether.player.core.designsystem.component

import android.os.Build
import android.view.View
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * Apple / Material 3 emphasized spring-like deceleration curve for fluid window openings.
 */
val AetherEmphasizedDecelerate = CubicBezierEasing(0.18f, 1.0f, 0.30f, 1.0f)

/**
 * Smooth exit curve for collapsing full-screen windows back into their originating item.
 */
val AetherEmphasizedAccelerate = CubicBezierEasing(0.32f, 0.0f, 0.24f, 1.0f)

const val AETHER_WINDOW_OPEN_DURATION_MS = 400
const val AETHER_WINDOW_CLOSE_DURATION_MS = 330

/**
 * Exact root-space rectangle of a tapped media item (song row, video card, file row, mini-player)
 * used as the geometric launch anchor for full-screen window expansion animations.
 */
@Immutable
data class WindowLaunchBounds(
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val cornerRadiusDp: Dp = 18.dp,
) {
    companion object {
        val Saver = listSaver<WindowLaunchBounds, Float>(
            save = { listOf(it.leftPx, it.topPx, it.widthPx, it.heightPx, it.cornerRadiusDp.value) },
            restore = { WindowLaunchBounds(it[0], it[1], it[2], it[3], it[4].dp) },
        )
    }
}

/**
 * Shared transition state carrying the most recently tapped media item's on-screen bounds
 * into full-screen player / DSP windows without coupling feature modules to navigation.
 */
@Stable
class AetherWindowTransitionState(private val host: View) {
    var originBounds by mutableStateOf<WindowLaunchBounds?>(null)
        private set

    internal fun captureOrigin(coords: LayoutCoordinates, cornerRadius: Dp) {
        val hostPosition = IntArray(2)
        host.getLocationOnScreen(hostPosition)
        val screenOffset = coords.findRootCoordinates().positionOnScreen() -
            Offset(hostPosition[0].toFloat(), hostPosition[1].toFloat())
        val rect = coords.boundsInRoot().translate(screenOffset)
        val bounds = WindowLaunchBounds(rect.left, rect.top, rect.width, rect.height, cornerRadius)
        if (bounds.widthPx > 1f && bounds.heightPx > 1f) {
            originBounds = bounds
        }
    }

    fun clearOrigin() {
        originBounds = null
    }
}

val LocalWindowTransitionState = compositionLocalOf<AetherWindowTransitionState?> { null }

@Composable
fun rememberAetherWindowTransitionState(): AetherWindowTransitionState {
    val host = LocalView.current
    return remember(host) { AetherWindowTransitionState(host) }
}

private class LaunchAnchor(var coordinates: LayoutCoordinates? = null)

/**
 * Zero-recomposition launch-origin tracker for list rows, grid cards, file rows, and mini-players.
 *
 * Attach [Modifier] to the clickable container and invoke the returned lambda inside `onClick`
 * right before navigating to a full-screen window so the target window blooms straight out of
 * this exact item on screen.
 */
@Composable
fun rememberWindowLaunchAnchor(
    cornerRadius: Dp = 18.dp,
): Pair<Modifier, () -> Unit> {
    val transitionState = LocalWindowTransitionState.current
    val anchor = remember { LaunchAnchor() }
    val trackingModifier = remember(anchor) {
        Modifier.onGloballyPositioned { anchor.coordinates = it }
    }
    val captureAction: () -> Unit = remember(transitionState, anchor, cornerRadius) {
        {
            val coordinates = anchor.coordinates
            if (coordinates != null && coordinates.isAttached) {
                transitionState?.captureOrigin(coordinates, cornerRadius)
            }
        }
    }
    return trackingModifier to captureAction
}

/**
 * Subtle tactile spring press compression for list rows and media cards so tapping feels crisp
 * right before the full-screen window expands outward.
 */
fun Modifier.aetherPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "aetherPressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private class MorphingWindowClipShape(
    private val leftPx: Float,
    private val topPx: Float,
    private val widthPx: Float,
    private val heightPx: Float,
    private val cornerRadiusPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clampedLeft = leftPx.coerceIn(0f, size.width)
        val clampedTop = topPx.coerceIn(0f, size.height)
        val clampedRight = (leftPx + widthPx).coerceIn(clampedLeft, size.width)
        val clampedBottom = (topPx + heightPx).coerceIn(clampedTop, size.height)
        val r = cornerRadiusPx.coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = clampedLeft,
                top = clampedTop,
                right = clampedRight,
                bottom = clampedBottom,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

// The visible frame follows the tapped item. Scaling the content uniformly inside
// that frame avoids squashing text or artwork when the source is a very wide row.
internal fun WindowLaunchBounds.frameAt(size: Size, progress: Float): Rect {
    val w = size.width
    val h = size.height
    val p = progress.coerceIn(0f, 1f)
    val fallback = widthPx <= 1f || heightPx <= 1f || leftPx >= w || topPx >= h
    val start = if (fallback) {
        Rect(w * 0.12f, h * 0.74f, w * 0.88f, h * 0.88f)
    } else {
        Rect(leftPx, topPx, leftPx + widthPx, topPx + heightPx).intersect(Rect(0f, 0f, w, h))
    }
    // Width leads height slightly as the source opens into a card.
    val x = p + 0.42f * p * (1f - p)
    return Rect(
        lerp(start.left, 0f, x), lerp(start.top, 0f, p),
        lerp(start.right, w, x), lerp(start.bottom, h, p),
    )
}

@Composable
fun AnimatedContentScope.AetherExpandingWindowContainer(
    modifier: Modifier = Modifier,
    containsHardwareSurfaceView: Boolean = false,
    collapseOnExit: Boolean = true,
    content: @Composable () -> Unit,
) {
    val transitionState = LocalWindowTransitionState.current
    // Each back-stack entry owns its anchor. Returning from DSP must restore the
    // player in place instead of opening it again out of the equalizer button.
    val origin = rememberSaveable(saver = WindowLaunchBounds.Saver) {
        transitionState?.originBounds ?: WindowLaunchBounds(0f, 0f, 0f, 0f, 28.dp)
    }
    var presented by rememberSaveable { mutableStateOf(false) }
    val opening = remember { !presented }
    LaunchedEffect(Unit) {
        presented = true
        if (transitionState?.originBounds === origin) transitionState.clearOrigin()
    }

    val progress by transition.animateFloat(
        transitionSpec = {
            if (containsHardwareSurfaceView) {
                if (targetState == EnterExitState.Visible) {
                    tween(AETHER_WINDOW_OPEN_DURATION_MS, easing = AetherEmphasizedDecelerate)
                } else {
                    tween(AETHER_WINDOW_CLOSE_DURATION_MS, easing = AetherEmphasizedAccelerate)
                }
            } else if (targetState == EnterExitState.Visible) {
                spring(dampingRatio = 0.87f, stiffness = 350f, visibilityThreshold = 0.001f)
            } else {
                tween(AETHER_WINDOW_CLOSE_DURATION_MS, easing = AetherEmphasizedAccelerate)
            }
        },
        label = "windowProgress",
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> if (opening) 0f else 1f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> if (collapseOnExit) 0f else 1f
        }
    }
    val allowClip = !containsHardwareSurfaceView || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    Box(
        modifier.fillMaxSize().graphicsLayer {
            // Read the animation only in the layer, never recompose the player per frame.
            val p = progress.coerceIn(0f, 1f)
            if (p == 1f || size.isEmpty()) {
                alpha = 1f
                scaleX = 1f
                scaleY = 1f
                translationX = 0f
                translationY = 0f
                shadowElevation = 0f
                clip = false
                return@graphicsLayer
            }
            val frame = origin.frameAt(size, p)
            val scale = maxOf(frame.width / size.width, frame.height / size.height, 0.38f)
            alpha = (p / 0.26f).coerceIn(0f, 1f)
            transformOrigin = TransformOrigin.Center
            scaleX = scale
            scaleY = scale
            translationX = frame.center.x - size.width * 0.5f
            translationY = frame.center.y - size.height * 0.5f
            // Older SurfaceViews cannot reliably track a rounded clip.
            clip = allowClip
            if (allowClip) {
                val width = frame.width / scale
                val height = frame.height / scale
                val radius = lerp(origin.cornerRadiusDp.toPx(), 32.dp.toPx(), p) *
                    ((1f - p) / 0.28f).coerceIn(0f, 1f)
                shadowElevation = 12.dp.toPx() * (1f - p)
                shape = MorphingWindowClipShape(
                    leftPx = (size.width - width) * 0.5f,
                    topPx = (size.height - height) * 0.5f,
                    widthPx = width,
                    heightPx = height,
                    cornerRadiusPx = minOf(radius / scale, width / 2f, height / 2f),
                )
            }
        },
    ) { content() }
}
