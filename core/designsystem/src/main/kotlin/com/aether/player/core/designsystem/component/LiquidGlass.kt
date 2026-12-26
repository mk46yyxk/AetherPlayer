package com.aether.player.core.designsystem.component

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import kotlin.math.roundToInt
import com.aether.player.core.designsystem.theme.isRefractiveGlass
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import com.aether.player.core.designsystem.theme.LocalHazeState
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

enum class AetherGlassIntensity {
    SUBTLE,
    REGULAR,
    PROMINENT,
    DARK_OVERLAY,
}

/**
 * Real-time dynamic Liquid Glass surface.
 *
 * When a sibling [HazeState] is available (via [hazeState] or [LocalHazeState]) AND [useDynamicBackdrop]
 * is true, captures and dynamically Gaussian-blurs the live scrolling content directly behind this
 * composable using Haze (`RenderEffect` / AGSL on Android 12+, RenderScript/scrim fallback on older APIs),
 * then layers curved liquid-glass specular sheen and a refractive directional rim border on top.
 *
 * Important: Only enable [useDynamicBackdrop] on floating chrome/overlays that sit as siblings
 * ABOVE a `Modifier.hazeSource(...)` container (never on children inside the `hazeSource` itself).
 */
fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    intensity: AetherGlassIntensity = AetherGlassIntensity.REGULAR,
    tintColor: Color? = null,
    useDynamicBackdrop: Boolean = false,
    hazeState: HazeState? = null,
): Modifier = composed {
    val isDark = LocalIsDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    val activeHaze = if (useDynamicBackdrop) (hazeState ?: LocalHazeState.current) else null
    val liquid = isRefractiveGlass

    val blurDp = when (intensity) {
        AetherGlassIntensity.SUBTLE -> 14.dp
        AetherGlassIntensity.REGULAR -> 18.dp
        AetherGlassIntensity.PROMINENT -> 20.dp
        AetherGlassIntensity.DARK_OVERLAY -> 18.dp
    }

    val specularTopAlpha = if (isDark || intensity == AetherGlassIntensity.DARK_OVERLAY) 0.044f else 0.10f
    val specularBottomAlpha = specularTopAlpha * 0.32f

    val borderBrush = when {
        intensity == AetherGlassIntensity.DARK_OVERLAY -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.40f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.24f),
            ),
        )
        isDark -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (activeHaze != null) 0.38f else 0.18f),
                Color.White.copy(alpha = if (activeHaze != null) 0.07f else 0.05f),
                (tintColor ?: Color.White).copy(alpha = if (activeHaze != null) 0.24f else 0.12f),
            ),
        )
        else -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.94f),
                Color.White.copy(alpha = 0.32f),
                (tintColor ?: scheme.primary).copy(alpha = if (activeHaze != null) 0.24f else 0.16f),
            ),
        )
    }

    val borderWidth = if (activeHaze != null && intensity == AetherGlassIntensity.PROMINENT) 0.72.dp else 0.55.dp

    val baseModifier = if (activeHaze != null) {
        val dynamicTint = when (intensity) {
            AetherGlassIntensity.DARK_OVERLAY -> Color(0xFF161920).copy(alpha = 0.44f)
            AetherGlassIntensity.PROMINENT -> if (isDark) {
                (tintColor ?: Color(0xFF1C2028)).copy(alpha = if (tintColor != null) 0.30f else 0.36f)
            } else {
                (tintColor ?: Color.White).copy(alpha = if (tintColor != null) 0.26f else 0.44f)
            }
            AetherGlassIntensity.REGULAR -> if (isDark) {
                (tintColor ?: Color(0xFF181C24)).copy(alpha = if (tintColor != null) 0.24f else 0.30f)
            } else {
                (tintColor ?: Color.White).copy(alpha = if (tintColor != null) 0.20f else 0.38f)
            }
            AetherGlassIntensity.SUBTLE -> if (isDark) {
                (tintColor ?: Color(0xFF161A22)).copy(alpha = 0.24f)
            } else {
                (tintColor ?: Color.White).copy(alpha = 0.30f)
            }
        }
        val fallbackColor = if (isDark || intensity == AetherGlassIntensity.DARK_OVERLAY) {
            Color(0xFF191D24).copy(alpha = 0.84f)
        } else {
            Color(0xFFF8FAFF).copy(alpha = 0.88f)
        }
        this
            .clip(shape)
            .hazeEffect(state = activeHaze) {
                blurEnabled = true
                // Haze has no lens or text mask. Retain enough blur for labels.
                blurRadius = if (liquid) blurDp * 0.45f else blurDp
                noiseFactor = if (liquid) 0f else 0.025f
                backgroundColor = scheme.background
                val tint = if (liquid) dynamicTint.copy(alpha = dynamicTint.alpha * 0.68f) else dynamicTint
                tints = listOf(HazeTint(color = tint))
                fallbackTint = HazeTint(color = fallbackColor)
            }
    } else {
        val staticBg = when (intensity) {
            AetherGlassIntensity.DARK_OVERLAY -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFF202530).copy(alpha = 0.62f),
                    Color(0xFF11141B).copy(alpha = 0.54f),
                ),
            )
            AetherGlassIntensity.PROMINENT -> if (isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        (tintColor ?: Color(0xFF20242E)).copy(alpha = if (tintColor != null) 0.24f else 0.88f),
                        Color(0xFF13161D).copy(alpha = 0.90f),
                    ),
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        (tintColor ?: Color(0xFFF0F4FC)).copy(alpha = if (tintColor != null) 0.16f else 0.86f),
                    ),
                )
            }
            AetherGlassIntensity.REGULAR -> if (isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF181B22).copy(alpha = 0.86f),
                        Color(0xFF111319).copy(alpha = 0.88f),
                    ),
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f),
                        Color(0xFFF3F6FC).copy(alpha = 0.82f),
                    ),
                )
            }
            AetherGlassIntensity.SUBTLE -> if (isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF15181F).copy(alpha = 0.72f),
                        Color(0xFF0E1016).copy(alpha = 0.72f),
                    ),
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.78f),
                        Color(0xFFF6F8FC).copy(alpha = 0.72f),
                    ),
                )
            }
        }
        this
            .clip(shape)
            .background(brush = staticBg, shape = shape)
    }

    baseModifier
        .drawWithContent {
            drawContent()
            // Top curved liquid-glass specular sheen
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = specularTopAlpha),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = size.height * 0.17f,
                ),
            )
            // Subtle bottom counter-refraction reflection
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = specularBottomAlpha),
                    ),
                    startY = size.height * 0.88f,
                    endY = size.height,
                ),
            )
        }
        .border(BorderStroke(borderWidth, borderBrush), shape)
}

/**
 * Clean high-contrast canvas behind scrollable lists (allowing vivid real album art & thumbnails
 * to be the dynamic color source refracted through floating Liquid Glass surfaces), with optional
 * soft ambient artwork glow for full-screen player views when [accentColor] is supplied.
 */
@Composable
fun AetherAmbientBackdrop(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isGlass = isLiquidGlassStyle
    val isDark = LocalIsDarkTheme.current
    val scheme = MaterialTheme.colorScheme

    if (!isGlass || accentColor == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(scheme.background),
            content = content,
        )
        return
    }

    // Dynamic album-artwork-colored atmospheric backdrop for Music Player screen
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(32.dp)
        } else {
            Modifier
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier),
        ) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isDark) 0.56f else 0.44f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.24f, h * 0.22f),
                    radius = w * 0.95f,
                ),
                radius = w * 0.95f,
                center = Offset(w * 0.24f, h * 0.22f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        scheme.primary.copy(alpha = if (isDark) 0.28f else 0.24f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.82f, h * 0.72f),
                    radius = w * 0.88f,
                ),
                radius = w * 0.88f,
                center = Offset(w * 0.82f, h * 0.72f),
            )
        }

        content()
    }
}

/**
 * Seamless edge-to-edge Progressive Gaussian Blur top header (顶部平滑渐变高斯模糊).
 * Scrolling content melts continuously from 0dp blur at the bottom edge up to 26dp Gaussian blur
 * behind the title and status bar with zero hard box seam.
 */
@Composable
fun LiquidGlassProgressiveTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val isDark = LocalIsDarkTheme.current
    val bgColor = MaterialTheme.colorScheme.background

    val progressiveModifier = if (hazeState != null) {
        Modifier.hazeEffect(state = hazeState) {
            blurEnabled = true
            blurRadius = 26.dp
            noiseFactor = 0.02f
            backgroundColor = bgColor
            tints = listOf(
                HazeTint(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            bgColor.copy(alpha = if (isDark) 0.84f else 0.88f),
                            bgColor.copy(alpha = if (isDark) 0.46f else 0.54f),
                            Color.Transparent,
                        ),
                    ),
                ),
            )
            fallbackTint = HazeTint(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        bgColor.copy(alpha = 0.94f),
                        bgColor.copy(alpha = 0.72f),
                        Color.Transparent,
                    ),
                ),
            )
            progressive = HazeProgressive.verticalGradient(
                startIntensity = 1f,
                endIntensity = 0f,
            )
        }
    } else {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    bgColor.copy(alpha = 0.94f),
                    bgColor.copy(alpha = 0.70f),
                    Color.Transparent,
                ),
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(progressiveModifier)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 22.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Crossfade(title, animationSpec = tween(160), label = "sectionTitle") { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = trailing,
                )
            }
        }
    }
}

/**
 * Dual-style adaptive container card for cards inside scrollable pages.
 */
@Composable
fun AetherAdaptiveCard(
    modifier: Modifier = Modifier,
    solidShape: Shape = RoundedCornerShape(16.dp),
    glassShape: Shape = RoundedCornerShape(22.dp),
    solidContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    glassIntensity: AetherGlassIntensity = AetherGlassIntensity.REGULAR,
    glassTintColor: Color? = null,
    useDynamicBackdrop: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressModifier = if (onClick != null) {
        Modifier.aetherPressScale(interactionSource, pressedScale = 0.975f)
    } else {
        Modifier
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    if (isLiquidGlassStyle) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = modifier
                    .then(pressModifier)
                    .liquidGlassSurface(
                        shape = glassShape,
                        intensity = glassIntensity,
                        tintColor = glassTintColor,
                        useDynamicBackdrop = useDynamicBackdrop,
                    )
                    .then(clickModifier),
                content = content,
            )
        }
    } else {
        Card(
            modifier = modifier
                .then(pressModifier)
                .then(clickModifier),
            shape = solidShape,
            colors = CardDefaults.cardColors(containerColor = solidContainerColor),
            content = content,
        )
    }
}

/**
 * Dual-style icon button: clean IconButton in SOLID mode, circular glass orb in LIQUID_GLASS mode.
 */
@Composable
fun AetherGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    intensity: AetherGlassIntensity = AetherGlassIntensity.REGULAR,
    useDynamicBackdrop: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (isLiquidGlassStyle) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val liquid = com.aether.player.core.designsystem.theme.isRefractiveGlass
        val pressScale by animateFloatAsState(
            targetValue = if (!isPressed) 1f else if (liquid) 1.045f else 0.98f,
            animationSpec = spring(
                dampingRatio = if (liquid) 0.68f else Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "glassOrbScale",
        )
        val touchGlow by animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "glassOrbGlow",
        )
        val density = LocalDensity.current
        val centerPx = with(density) { (size / 2).toPx() }

        AppleLiquidGlassBox(
            shape = CircleShape,
            cornerRadius = size / 2,
            intensity = intensity,
            useDynamicBackdrop = useDynamicBackdrop,
            touchPos = Offset(centerPx, centerPx),
            touchGlow = touchGlow,
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                ),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    content()
                }
            }
        }
    } else {
        IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                content()
            }
        }
    }
}

/**
 * Dual-style search field: standard Material OutlinedTextField in SOLID mode,
 * sleek frosted capsule search bar in LIQUID_GLASS mode.
 */
@Composable
fun AetherAdaptiveSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val isGlass = isLiquidGlassStyle
    val fieldModifier = if (isGlass) {
        modifier
            .height(44.dp)
            .liquidGlassSurface(
                shape = RoundedCornerShape(22.dp),
                intensity = AetherGlassIntensity.SUBTLE,
                useDynamicBackdrop = false,
            )
            .padding(horizontal = 14.dp)
    } else {
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(horizontal = 14.dp)
    }

    Row(
        modifier = fieldModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun aetherFilterChipColors(): SelectableChipColors {
    val isGlass = isLiquidGlassStyle
    val isDark = LocalIsDarkTheme.current
    return if (isRefractiveGlass) {
        FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.10f else 0.045f),
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.19f else 0.12f),
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            labelColor = MaterialTheme.colorScheme.onSurface,
        )
    } else if (isGlass) {
        FilterChipDefaults.filterChipColors(
            containerColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f),
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.28f else 0.20f),
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
        )
    } else {
        FilterChipDefaults.filterChipColors()
    }
}

@Composable
fun aetherFilterChipBorder(selected: Boolean): BorderStroke? {
    if (isRefractiveGlass) return null
    val isGlass = isLiquidGlassStyle
    val isDark = LocalIsDarkTheme.current
    return if (isGlass) {
        BorderStroke(
            width = 0.85.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else if (isDark) {
                Color.White.copy(alpha = 0.14f)
            } else {
                Color.White.copy(alpha = 0.80f)
            },
        )
    } else {
        FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
    }
}

data class LiquidDockDestination(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * Apple iOS 26-inspired Interactive Liquid Glass Floating Capsule Dock.
 *
 * Features:
 * - GPU AGSL optical convex refraction, chromatic dispersion & dual-arc Fresnel rim over live content.
 * - Interactive horizontal finger scrubbing across tabs AND tap navigation.
 * - A stable dock with a lightly raised selection during touch and drag.
 */
@Composable
fun LiquidGlassFloatingDock(
    destinations: List<LiquidDockDestination>,
    modifier: Modifier = Modifier,
) {
    if (destinations.isEmpty()) return
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val selectedIndex = destinations.indexOfFirst { it.selected }.coerceAtLeast(0)

    val latestDestinations by rememberUpdatedState(destinations)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)

    var isTouching by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubbingIndex by remember { mutableIntStateOf(selectedIndex) }
    var scrubOffsetPx by remember { mutableFloatStateOf(0f) }
    var touchPoint by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(selectedIndex, isScrubbing) {
        if (!isScrubbing) {
            scrubbingIndex = selectedIndex
        }
    }

    val liquid = isRefractiveGlass
    val activeVisualIndex = if (isScrubbing || (liquid && isTouching)) scrubbingIndex else selectedIndex

    val activeTouchGlow by animateFloatAsState(
        targetValue = when {
            isScrubbing -> 1f
            isTouching -> 0.72f
            else -> 0f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "dockTouchGlow",
    )
    val selectionScale by animateFloatAsState(
        targetValue = when {
            liquid && isScrubbing -> 1.043f
            liquid && isTouching -> 1.038f
            isScrubbing -> 1.025f
            isTouching -> 1.012f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = if (liquid) 0.68f else 1f, stiffness = 850f),
        label = "dockSelectionScale",
    )
    val inset = if (liquid) 4.dp else 5.dp
    val height = 64.dp
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = if (liquid) 16.dp else 18.dp, vertical = 6.dp)
            .height(height),
    ) {
        val slotWidth = (maxWidth - inset * 2) / destinations.size
        val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
        val maxOffsetPx = slotWidthPx * (destinations.size - 1)
        val target = if (isScrubbing) scrubOffsetPx.coerceIn(0f, maxOffsetPx)
            else slotWidthPx * activeVisualIndex
        // Track every pixel during a swipe. Spring only the release and the tap.
        val offsetPx by animateFloatAsState(
            targetValue = target,
            animationSpec = when {
                isScrubbing && liquid -> androidx.compose.animation.core.snap()
                isScrubbing -> spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
                else -> spring(dampingRatio = if (liquid) 0.80f else 0.96f, stiffness = 720f)
            },
            label = "dockSelectionX",
        )
        val pillX = offsetPx.coerceIn(0f, maxOffsetPx)
        val pillScaleY = if (liquid) 1f + (selectionScale - 1f) * 0.68f else selectionScale
        val selector = with(density) {
            val cx = inset.toPx() + pillX + slotWidthPx / 2f
            val cy = height.toPx() / 2f
            val rx = slotWidthPx * selectionScale / 2f
            val ry = (cy - inset.toPx()) * pillScaleY
            Rect(cx - rx, cy - ry, cx + rx, cy + ry)
        }
        val fill = when {
            liquid && isDark -> Color.White.copy(alpha = 0.125f - 0.065f * activeTouchGlow)
            liquid -> Color(0xFF21334C).copy(alpha = 0.082f - 0.052f * activeTouchGlow)
            isDark -> Color.White.copy(alpha = if (isScrubbing) 0.19f else 0.13f)
            else -> Color.Black.copy(alpha = if (isScrubbing) 0.11f else 0.075f)
        }
        AppleLiquidGlassBox(
            shape = RoundedCornerShape(32.dp),
            cornerRadius = 32.dp,
            intensity = AetherGlassIntensity.PROMINENT,
            touchPos = touchPoint + with(density) { Offset(inset.toPx(), inset.toPx()) },
            touchGlow = activeTouchGlow,
            selector = selector,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .padding(inset)
                    .offset { IntOffset(pillX.roundToInt(), 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = selectionScale
                        scaleY = pillScaleY
                    }
                    .background(fill, CircleShape),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inset)
                    .pointerInput(destinations.size, slotWidthPx, liquid) {
                        val dragThresholdPx = 6.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startY = down.position.y
                            touchPoint = down.position
                            isTouching = true
                            var dragged = false
                            var lastTriggeredIdx = latestSelectedIndex
                            scrubOffsetPx = slotWidthPx * latestSelectedIndex
                            scrubbingIndex = if (liquid) {
                                (startX / slotWidthPx).toInt().coerceIn(0, latestDestinations.lastIndex)
                            } else latestSelectedIndex

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val pos = change.position
                                touchPoint = pos
                                val dxTotal = pos.x - startX
                                val dyTotal = pos.y - startY

                                if (!dragged && abs(dxTotal) > dragThresholdPx && abs(dxTotal) >= abs(dyTotal) * 0.7f) {
                                    dragged = true
                                    isScrubbing = true
                                }

                                if (dragged) {
                                    change.consume()
                                    scrubOffsetPx = (pos.x - slotWidthPx * 0.5f).coerceIn(0f, maxOffsetPx)

                                    val hoveredIdx = (pos.x / slotWidthPx)
                                        .toInt()
                                        .coerceIn(0, latestDestinations.lastIndex)
                                    scrubbingIndex = hoveredIdx

                                    if (hoveredIdx != lastTriggeredIdx) {
                                        lastTriggeredIdx = hoveredIdx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestDestinations[hoveredIdx].onClick()
                                    }
                                }
                            }

                            if (!dragged) {
                                val tappedIdx = (touchPoint.x / slotWidthPx)
                                    .toInt()
                                    .coerceIn(0, latestDestinations.lastIndex)
                                if (tappedIdx != latestSelectedIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestDestinations[tappedIdx].onClick()
                                }
                            }

                            isTouching = false
                            isScrubbing = false
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { idx, dest ->
                    val isActive = idx == activeVisualIndex
                    val tint by animateColorAsState(
                        targetValue = if (isActive) {
                            if (liquid) MaterialTheme.colorScheme.primary
                            else if (isDark) Color.White else MaterialTheme.colorScheme.primary
                        } else {
                            if (liquid) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "dockItemTint",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (liquid && isActive && isTouching) 1.13f
                        else if (isActive) 1.025f else 1f,
                        animationSpec = spring(
                            dampingRatio = if (liquid) 0.74f else Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "dockIconScale",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                selected = isActive
                                onClick { dest.onClick(); true }
                            }
                            .clip(RoundedCornerShape(26.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier
                                .size(if (liquid) 24.dp else 22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Classic Material 3 Solid bottom navigation bar upgraded with interactive horizontal drag-to-scrub
 * selection pill physics and haptic slot feedback so users can slide the selection pill across tabs
 * seamlessly in Solid mode too.
 */
@Composable
fun SolidDraggableNavigationBar(
    destinations: List<LiquidDockDestination>,
    modifier: Modifier = Modifier,
) {
    if (destinations.isEmpty()) return
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val selectedIndex = destinations.indexOfFirst { it.selected }.coerceAtLeast(0)

    val latestDestinations by rememberUpdatedState(destinations)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubbingIndex by remember { mutableIntStateOf(selectedIndex) }
    var scrubOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragVelocityStretch by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(selectedIndex, isScrubbing) {
        if (!isScrubbing) {
            scrubbingIndex = selectedIndex
        }
    }

    val activeVisualIndex = if (isScrubbing) scrubbingIndex else selectedIndex

    val indicatorScaleX by animateFloatAsState(
        targetValue = if (isScrubbing) 1.07f + dragVelocityStretch else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "solidPillScaleX",
    )
    val indicatorScaleY by animateFloatAsState(
        targetValue = if (isScrubbing) 1.05f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "solidPillScaleY",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .height(54.dp),
        ) {
            val slotWidth = maxWidth / destinations.size
            val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
            val maxOffsetPx = slotWidthPx * (destinations.size - 1)
            val targetOffsetDp = if (isScrubbing) {
                with(density) { scrubOffsetPx.coerceIn(0f, maxOffsetPx).toDp() }
            } else {
                slotWidth * selectedIndex
            }
            val pillOffset by animateDpAsState(
                targetValue = targetOffsetDp,
                animationSpec = if (isScrubbing) {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh,
                    )
                } else {
                    spring(
                        dampingRatio = 0.72f,
                        stiffness = 440f,
                    )
                },
                label = "solidDockPillOffset",
            )

            // Sliding Material 3 tonal pill indicator
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .graphicsLayer {
                        scaleX = indicatorScaleX
                        scaleY = indicatorScaleY
                    }
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(destinations.size, slotWidthPx) {
                        val dragThresholdPx = 6.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startY = down.position.y
                            var lastPosX = startX
                            var dragged = false
                            var lastTriggeredIdx = latestSelectedIndex
                            scrubOffsetPx = slotWidthPx * latestSelectedIndex
                            scrubbingIndex = latestSelectedIndex

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val pos = change.position
                                val dxTotal = pos.x - startX
                                val dyTotal = pos.y - startY

                                if (!dragged && abs(dxTotal) > dragThresholdPx && abs(dxTotal) >= abs(dyTotal) * 0.7f) {
                                    dragged = true
                                    isScrubbing = true
                                }

                                if (dragged) {
                                    change.consume()
                                    val stepDelta = pos.x - lastPosX
                                    dragVelocityStretch = (abs(stepDelta) / 28f).coerceIn(0f, 0.12f)
                                    scrubOffsetPx = (pos.x - slotWidthPx * 0.5f).coerceIn(0f, maxOffsetPx)

                                    val hoveredIdx = (pos.x / slotWidthPx)
                                        .toInt()
                                        .coerceIn(0, latestDestinations.lastIndex)
                                    scrubbingIndex = hoveredIdx

                                    if (hoveredIdx != lastTriggeredIdx) {
                                        lastTriggeredIdx = hoveredIdx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestDestinations[hoveredIdx].onClick()
                                    }
                                }
                                lastPosX = pos.x
                            }

                            if (!dragged) {
                                val tappedIdx = (lastPosX / slotWidthPx)
                                    .toInt()
                                    .coerceIn(0, latestDestinations.lastIndex)
                                if (tappedIdx != latestSelectedIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestDestinations[tappedIdx].onClick()
                                }
                            }

                            isScrubbing = false
                            dragVelocityStretch = 0f
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { idx, dest ->
                    val isActive = idx == activeVisualIndex
                    val tint by animateColorAsState(
                        targetValue = if (isActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "solidDockItemTint",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isActive) 1.08f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "solidDockIconScale",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
