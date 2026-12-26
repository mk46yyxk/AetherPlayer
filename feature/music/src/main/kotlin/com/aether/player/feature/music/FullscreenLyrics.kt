package com.aether.player.feature.music

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AppleLiquidGlassBox
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.LyricsDocument

@Composable
internal fun FullscreenLyrics(
    accent: Color?,
    title: String,
    artist: String,
    document: LyricsDocument?,
    positionMs: Long,
    userOffsetMs: Long,
    fontSizeSp: Float,
    onClose: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onCycleFontSize: () -> Unit,
) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousBehavior = controller?.systemBarsBehavior
        val insets = ViewCompat.getRootWindowInsets(view)
        val status = WindowInsetsCompat.Type.statusBars()
        val navigation = WindowInsetsCompat.Type.navigationBars()
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(status or navigation)
        onDispose {
            if (insets?.isVisible(status) != false) controller?.show(status)
            if (insets?.isVisible(navigation) != false) controller?.show(navigation)
            if (previousBehavior != null) controller.systemBarsBehavior = previousBehavior
        }
    }

    val colors = MaterialTheme.colorScheme
    val highlight = lyricHighlight(accent ?: colors.primary, LocalIsDarkTheme.current)
    Column(
        Modifier.fillMaxSize()
            .clickable(interactionSource = null, indication = null, onClickLabel = "返回封面", onClick = onClose)
            .safeDrawingPadding()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            AetherGlassIconButton(
                onClick = onClose,
                useDynamicBackdrop = true,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "返回封面")
            }
            Column(Modifier.padding(horizontal = 52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (artist.isNotBlank()) {
                    Text(artist, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (document == null || document.lines.isEmpty()) {
            Column(
                Modifier.weight(1f).padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("暂无歌词", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Text("支持同名 .lrc 文件和内嵌歌词", color = colors.onSurfaceVariant)
                Spacer(Modifier.height(28.dp))
                Text("轻点返回封面", style = MaterialTheme.typography.labelLarge, color = highlight)
            }
            return@Column
        }

        val activeIndex = document.activeLineIndex(positionMs, userOffsetMs)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // A proportional leading inset keeps the active line in the same reading band
            // for the first and last lines, translations and multi-line verses alike.
            val top = if (document.isSynced) maxHeight * 0.40f else maxHeight * 0.09f
            val bottom = if (document.isSynced) maxHeight - top else top
            key(document) {
                val list = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex.coerceAtLeast(0))
                LaunchedEffect(activeIndex) {
                    if (document.isSynced) list.animateScrollToItem(activeIndex.coerceAtLeast(0))
                }
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val mask = Brush.verticalGradient(
                                0f to Color.Transparent, 0.09f to Color.Black,
                                0.91f to Color.Black, 1f to Color.Transparent,
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(mask, blendMode = BlendMode.DstIn)
                            }
                        },
                    contentPadding = PaddingValues(top = top, bottom = bottom, start = 20.dp, end = 20.dp),
                ) {
                    itemsIndexed(document.lines) { index, line ->
                        val active = index == activeIndex
                        val ink by animateColorAsState(
                            targetValue = when {
                                active -> highlight
                                document.isSynced -> colors.onSurface.copy(alpha = 0.68f)
                                else -> colors.onSurface
                            },
                            animationSpec = tween(210),
                            label = "lyricInk",
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (!document.isSynced || active) 1f else 0.92f,
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 400f),
                            label = "lyricFocus",
                        )
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClickLabel = "返回封面",
                                    onClick = onClose,
                                    onLongClickLabel = if (document.isSynced) "跳转到此句" else null,
                                    onLongClick = if (document.isSynced) {
                                        { onSeekToMs(document.seekPositionMs(line, userOffsetMs)) }
                                    } else null,
                                )
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                line.text,
                                fontSize = (fontSizeSp + 2f).sp,
                                lineHeight = (fontSizeSp * 1.45f).sp,
                                fontWeight = when {
                                    active -> FontWeight.Bold
                                    document.isSynced -> FontWeight.SemiBold
                                    else -> FontWeight.Medium
                                },
                                color = ink,
                                textAlign = TextAlign.Center,
                            )
                            line.translation?.takeIf { it.isNotBlank() }?.let { translation ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    translation, color = ink, textAlign = TextAlign.Center,
                                    fontSize = (fontSizeSp - 4f).sp, lineHeight = (fontSizeSp * 1.2f).sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            if (document.isSynced) "轻点返回封面 · 长按歌词跳转" else "轻点返回封面",
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        val controls: @Composable () -> Unit = {
            LyricsControls(document, userOffsetMs, onAdjustOffset, onResetOffset, onCycleFontSize)
        }
        if (isLiquidGlassStyle) {
            AppleLiquidGlassBox(
                shape = RoundedCornerShape(28.dp),
                cornerRadius = 28.dp,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { controls() }
        } else {
            controls()
        }
    }
}

@Composable
private fun LyricsControls(
    document: LyricsDocument,
    userOffsetMs: Long,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onCycleFontSize: () -> Unit,
) {
    val conciseSource = remember(document.source) {
        document.source.substringBefore(" (").ifBlank { "歌词" }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (document.isSynced) {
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
        }
        TextButton(
            onClick = onCycleFontSize,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text("字号", maxLines = 1, softWrap = false)
        }
    }
}
