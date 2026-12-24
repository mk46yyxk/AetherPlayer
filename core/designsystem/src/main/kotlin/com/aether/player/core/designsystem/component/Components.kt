package com.aether.player.core.designsystem.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.player.core.designsystem.theme.AetherHiResGold
import com.aether.player.core.designsystem.theme.AetherHiResGoldLight
import com.aether.player.core.designsystem.theme.AetherHqAmberDark
import com.aether.player.core.designsystem.theme.AetherHqAmberLight
import com.aether.player.core.designsystem.theme.AetherLosslessCyanDark
import com.aether.player.core.designsystem.theme.AetherLosslessCyanLight
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle

@Composable
fun QualityBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
) {
    if (text.isBlank()) return
    val isGlass = isLiquidGlassStyle
    val isDark = LocalIsDarkTheme.current
    val shape = if (isGlass) RoundedCornerShape(50) else RoundedCornerShape(6.dp)

    val usingDefaultColors = containerColor == Color.Unspecified && contentColor == Color.Unspecified
    val resolvedBg = when {
        usingDefaultColors && isGlass && isDark -> Color.White.copy(alpha = 0.14f)
        usingDefaultColors && isGlass && !isDark -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
        usingDefaultColors -> MaterialTheme.colorScheme.secondaryContainer
        com.aether.player.core.designsystem.theme.isRefractiveGlass && containerColor != Color.Unspecified -> containerColor
        isGlass -> containerColor.copy(alpha = if (isDark) 0.24f else 0.18f)
        else -> containerColor
    }
    val resolvedContent = when {
        usingDefaultColors && isGlass && isDark -> Color.White.copy(alpha = 0.90f)
        usingDefaultColors && isGlass && !isDark -> MaterialTheme.colorScheme.onSurface
        usingDefaultColors -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> contentColor
    }
    val border = if (isGlass) {
        BorderStroke(
            0.75.dp,
            if (isDark) resolvedContent.copy(alpha = 0.28f) else resolvedContent.copy(alpha = 0.22f),
        )
    } else {
        null
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = resolvedBg,
        border = border,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = resolvedContent,
            modifier = Modifier.padding(horizontal = if (isGlass) 7.dp else 6.dp, vertical = 2.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Crisp high-contrast audiophile micro-badge (`HR` / `SQ` / `HQ`) tailored for dense song rows
 * and MiniPlayer bars across Light, Dark, and AMOLED themes.
 */
@Composable
fun AudioQualityMicroBadge(
    text: String,
    isHiRes: Boolean,
    isLossless: Boolean,
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    val isDark = LocalIsDarkTheme.current
    val accent = when {
        isHiRes -> if (isDark) AetherHiResGold else AetherHiResGoldLight
        isLossless -> if (isDark) AetherLosslessCyanDark else AetherLosslessCyanLight
        else -> if (isDark) AetherHqAmberDark else AetherHqAmberLight
    }
    val bgAlpha = if (isDark) 0.20f else 0.14f
    val borderAlpha = if (isDark) 0.42f else 0.30f

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = accent.copy(alpha = bgAlpha),
        border = BorderStroke(0.75.dp, accent.copy(alpha = borderAlpha)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
            ),
            color = accent,
            modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Refined slim audiophile scrubber slider replacing Material 3's bulky 16dp expressive track
 * with a clean 4dp rounded bar and crisp 14dp circular thumb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AetherSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
    thumbColor: Color = MaterialTheme.colorScheme.primary,
) {
    val active = if (enabled) activeTrackColor else activeTrackColor.copy(alpha = 0.38f)
    val inactive = if (enabled) inactiveTrackColor else inactiveTrackColor.copy(alpha = 0.45f)
    val thumb = if (enabled) thumbColor else thumbColor.copy(alpha = 0.45f)

    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        enabled = enabled,
        modifier = modifier,
        thumb = {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .shadow(elevation = if (enabled) 2.dp else 0.dp, shape = CircleShape)
                    .background(thumb, CircleShape),
            )
        },
        track = { sliderState ->
            val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(1e-6f)
            val fraction = ((sliderState.value - sliderState.valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
            ) {
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(
                    color = inactive,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = radius,
                )
                val activeWidth = (size.width * fraction).coerceAtLeast(0f)
                if (activeWidth > 0f) {
                    drawRoundRect(
                        color = active,
                        topLeft = Offset.Zero,
                        size = Size(activeWidth, size.height),
                        cornerRadius = radius,
                    )
                }
            }
        },
    )
}

@Composable
fun MiniPlayerBar(
    title: String,
    subtitle: String,
    badge: String?,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    isHiResBadge: Boolean = false,
    isLosslessBadge: Boolean = false,
    artworkContent: (@Composable () -> Unit)? = null,
) {
    if (isLiquidGlassStyle) {
        LiquidGlassMiniPlayerBar(
            title = title,
            subtitle = subtitle,
            badge = badge,
            isHiResBadge = isHiResBadge,
            isLosslessBadge = isLosslessBadge,
            isPlaying = isPlaying,
            progress = progress,
            onTogglePlayPause = onTogglePlayPause,
            onSkipNext = onSkipNext,
            onOpenPlayer = onOpenPlayer,
            artworkContent = artworkContent,
            modifier = modifier,
        )
        return
    }

    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 18.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .then(launchModifier),
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 4.dp,
        shadowElevation = 2.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        onClick = {
                            captureLaunchOrigin()
                            onOpenPlayer()
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    artworkContent?.invoke()
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!badge.isNullOrBlank()) {
                            if (isHiResBadge || isLosslessBadge || badge.length <= 3) {
                                AudioQualityMicroBadge(
                                    text = badge,
                                    isHiRes = isHiResBadge,
                                    isLossless = isLosslessBadge,
                                )
                            } else {
                                QualityBadge(text = badge)
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(onClick = onSkipNext, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 5.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(50)),
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            )
        }
    }
}

@Composable
private fun LiquidGlassMiniPlayerBar(
    title: String,
    subtitle: String,
    badge: String?,
    isHiResBadge: Boolean,
    isLosslessBadge: Boolean,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    artworkContent: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val liquid = com.aether.player.core.designsystem.theme.isRefractiveGlass
    val pressPoint = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(interactionSource, liquid) {
        if (liquid) interactionSource.interactions.collect { event ->
            if (event is PressInteraction.Press) pressPoint.value = event.pressPosition
        }
    }
    val pressScale by animateFloatAsState(
        targetValue = if (!isPressed) 1f else if (liquid) 1.016f else 0.993f,
        animationSpec = spring(
            dampingRatio = if (liquid) 0.72f else Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "miniPlayerLiquidScale",
    )
    val touchGlow by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "miniPlayerLiquidGlow",
    )

    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 32.dp)

    AppleLiquidGlassBox(
        shape = RoundedCornerShape(32.dp),
        cornerRadius = 32.dp,
        intensity = AetherGlassIntensity.PROMINENT,
        useDynamicBackdrop = true,
        touchPos = if (liquid) pressPoint.value else Offset(220f, 80f),
        touchGlow = touchGlow,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .then(launchModifier)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            captureLaunchOrigin()
                            onOpenPlayer()
                        },
                    )
                    .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Crisp rounded-square real album cover thumbnail inside optical Liquid Glass pill
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.62f),
                                ),
                            ),
                        )
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = if (isDark) 0.36f else 0.80f),
                            shape = RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                    artworkContent?.invoke()
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!badge.isNullOrBlank()) {
                            if (isHiResBadge || isLosslessBadge || badge.length <= 3) {
                                AudioQualityMicroBadge(
                                    text = badge,
                                    isHiRes = isHiResBadge,
                                    isLossless = isLosslessBadge,
                                )
                            } else {
                                QualityBadge(text = badge)
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDark) Color.White.copy(alpha = 0.76f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }

                IconButton(onClick = onSkipNext, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = if (isDark) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 5.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (isDark) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.primary,
                trackColor = if (isDark) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            )
        }
    }
}

@Composable
fun EmptyLibraryState(
    icon: ImageVector,
    title: String,
    description: String,
    badgeText: String? = null,
    modifier: Modifier = Modifier,
) {
    val isGlass = isLiquidGlassStyle
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = if (isGlass) 32.dp else 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (isGlass) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .liquidGlassSurface(
                            shape = CircleShape,
                            intensity = AetherGlassIntensity.PROMINENT,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(34.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                QualityBadge(text = badgeText)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    if (isGlass) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(28.dp),
                    intensity = AetherGlassIntensity.REGULAR,
                ),
        ) {
            content()
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
    }
}
