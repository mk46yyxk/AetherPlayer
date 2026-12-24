package com.aether.player.core.designsystem.component

import android.os.Build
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
    val centerX: Float get() = leftPx + widthPx * 0.5f
    val centerY: Float get() = topPx + heightPx * 0.5f
}

/**
 * Shared transition state carrying the most recently tapped media item's on-screen bounds
 * into full-screen player / DSP windows without coupling feature modules to navigation.
 */
@Stable
class AetherWindowTransitionState {
    var originBounds by mutableStateOf<WindowLaunchBounds?>(null)
        private set

    fun captureOrigin(bounds: WindowLaunchBounds) {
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
fun rememberAetherWindowTransitionState(): AetherWindowTransitionState =
    remember { AetherWindowTransitionState() }

private class MutableRectHolder(var rect: Rect? = null)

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
    val rectHolder = remember { MutableRectHolder() }
    val trackingModifier = remember(rectHolder) {
        Modifier.onGloballyPositioned { coords ->
            rectHolder.rect = coords.boundsInRoot()
        }
    }
    val captureAction: () -> Unit = remember(transitionState, rectHolder, cornerRadius) {
        {
            val rect = rectHolder.rect
            if (rect != null && transitionState != null) {
                transitionState.captureOrigin(
                    WindowLaunchBounds(
                        leftPx = rect.left,
                        topPx = rect.top,
                        widthPx = rect.width,
                        heightPx = rect.height,
                        cornerRadiusDp = cornerRadius,
                    ),
                )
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
            dampingRatio = Spring.DampingRatioMediumBouncy,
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

/**
 * GPU-accelerated Container-Transform full-screen window wrapper synced to [AnimatedContentScope.transition].
 *
 * When entering (`PreEnter -> Visible`), smoothly blooms a rounded window directly from the tapped
 * item's [WindowLaunchBounds] into full-screen edge-to-edge layout; when closing (`Visible -> PostExit`),
 * collapses the full-screen window gracefully back toward that origin item.
 *
 * Once settled (`progress >= 0.999f`), removes clipping and identity transforms so steady-state
 * audio/video playback incurs zero extra GPU layer overhead.
 */
@Composable
fun AnimatedContentScope.AetherExpandingWindowContainer(
    modifier: Modifier = Modifier,
    containsHardwareSurfaceView: Boolean = false,
    collapseOnExit: Boolean = true,
    content: @Composable () -> Unit,
) {
    val transitionState = LocalWindowTransitionState.current
    val density = LocalDensity.current
    // Snapshot origin bounds once when this route enters so exit collapses back to the same anchor
    val origin = remember { transitionState?.originBounds }

    val flexWindow = com.aether.player.core.designsystem.theme.isRefractiveGlass && !containsHardwareSurfaceView
    val progress by transition.animateFloat(
        transitionSpec = {
            when {
                flexWindow && (EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible) ->
                    spring(dampingRatio = 0.74f, stiffness = 430f)
                EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible ->
                    tween(
                        durationMillis = AETHER_WINDOW_OPEN_DURATION_MS,
                        easing = AetherEmphasizedDecelerate,
                    )
                EnterExitState.Visible isTransitioningTo EnterExitState.PostExit ->
                    tween(
                        durationMillis = AETHER_WINDOW_CLOSE_DURATION_MS,
                        easing = AetherEmphasizedAccelerate,
                    )
                else -> spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMediumLow,
                )
            }
        },
        label = "aetherWindowExpandProgress",
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> 0f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> if (collapseOnExit) 0f else 1f
        }
    }

    val settled = if (flexWindow) progress == 1f else progress >= 0.999f
    val allowRoundedClip = !containsHardwareSurfaceView || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val defaultCornerPx = with(density) { 26.dp.toPx() }
    val maxShadowPx = with(density) { 18.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                if (settled) {
                    alpha = 1f
                    scaleX = 1f
                    scaleY = 1f
                    translationX = 0f
                    translationY = 0f
                    shadowElevation = 0f
                    clip = false
                    return@graphicsLayer
                }

                val p = progress.coerceIn(0f, 1f)
                val fullW = size.width.coerceAtLeast(1f)
                val fullH = size.height.coerceAtLeast(1f)

                val anchorLeft = origin?.leftPx?.coerceIn(0f, fullW * 0.85f) ?: (fullW * 0.08f)
                val anchorTop = origin?.topPx?.coerceIn(0f, fullH * 0.90f) ?: (fullH * 0.72f)
                val anchorW = origin?.widthPx?.coerceIn(fullW * 0.28f, fullW) ?: (fullW * 0.84f)
                val anchorH = origin?.heightPx?.coerceIn(fullH * 0.07f, fullH * 0.55f) ?: (fullH * 0.14f)
                val startCornerPx = origin?.let { with(density) { it.cornerRadiusDp.toPx() } } ?: defaultCornerPx

                val anchorCenterX = anchorLeft + anchorW * 0.5f
                val anchorCenterY = anchorTop + anchorH * 0.5f

                // Smoothly reveal opacity early so the blooming window reads as a crisp solid card
                alpha = (p / 0.24f).coerceIn(0f, 1f)

                if (allowRoundedClip) {
                    // True container-transform expanding rounded window bounds + subtle internal zoom
                    val curLeft = lerp(anchorLeft, 0f, p)
                    val curTop = lerp(anchorTop, 0f, p)
                    val curW = lerp(anchorW, fullW, p)
                    val curH = lerp(anchorH, fullH, p)
                    val curCorner = lerp(startCornerPx.coerceAtLeast(defaultCornerPx * 0.65f), 0f, p)

                    // Gentle content scale centered on the tapped item while the rounded window blooms out
                    val settle = if (flexWindow) (progress - 1f).coerceIn(0f, 0.04f) else 0f
                    val contentScale = lerp(0.94f, 1f, p) + settle * 0.55f
                    val pivotX = (anchorCenterX / fullW).coerceIn(0.08f, 0.92f)
                    val pivotY = (anchorCenterY / fullH).coerceIn(0.08f, 0.92f)

                    transformOrigin = TransformOrigin(pivotX, pivotY)
                    scaleX = contentScale
                    scaleY = contentScale
                    translationX = 0f
                    translationY = 0f
                    shadowElevation = lerp(maxShadowPx, 0f, p)
                    shape = MorphingWindowClipShape(
                        leftPx = curLeft,
                        topPx = curTop,
                        widthPx = curW,
                        heightPx = curH,
                        cornerRadiusPx = curCorner,
                    )
                    clip = true
                } else {
                    // API 26-32 hardware SurfaceView safe path: origin-anchored zoom without rounded SurfaceView hole
                    val startScale = (anchorW / fullW).coerceIn(0.48f, 0.88f)
                    val curScale = lerp(startScale, 1f, p)
                    val pivotX = (anchorCenterX / fullW).coerceIn(0.1f, 0.9f)
                    val pivotY = (anchorCenterY / fullH).coerceIn(0.1f, 0.9f)
                    transformOrigin = TransformOrigin(pivotX, pivotY)
                    scaleX = curScale
                    scaleY = curScale
                    translationX = 0f
                    translationY = lerp((anchorCenterY - fullH * 0.5f) * 0.18f, 0f, p)
                    clip = false
                }
            },
    ) {
        content()
    }
}
