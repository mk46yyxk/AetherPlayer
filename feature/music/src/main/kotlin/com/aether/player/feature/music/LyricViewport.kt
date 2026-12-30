package com.aether.player.feature.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.LyricsLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun LyricViewport(
    document: LyricsDocument,
    positionMs: () -> Long,
    playing: Boolean,
    playbackSpeed: Float,
    userOffsetMs: Long,
    fontSizeSp: Float,
    ink: Color,
    centered: Boolean,
    onClose: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    // Playback ticks only invalidate this list when the active line changes.
    // The active word reads the live position separately in its frame loop.
    val active by remember(document, positionMs, userOffsetMs) {
        derivedStateOf { document.activeLineIndex(positionMs(), userOffsetMs) }
    }
    val adjustedTime = remember(document.offsetMs, userOffsetMs, positionMs) {
        { positionMs() + document.offsetMs + userOffsetMs }
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = active.coerceAtLeast(0))
    val subpixel = remember(list) { mutableFloatStateOf(0f) }
    var browsing by remember(document) { mutableStateOf(false) }
    val dragging by list.interactionSource.collectIsDraggedAsState()

    // A playback tick must never take the list away from a finger or a fling.
    // Pausing leaves the user free to read until they explicitly resume.
    LaunchedEffect(dragging, playing, document) {
        if (document.isSynced && dragging) {
            browsing = true
        } else if (playing && browsing) {
            snapshotFlow { list.isScrollInProgress }.first { !it }
            delay(4000)
            browsing = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight
        val width = constraints.maxWidth
        val density = LocalDensity.current
        val inset = maxHeight * 0.11f
        var initial by remember(document, height, width, fontSizeSp, density) { mutableStateOf(true) }
        LaunchedEffect(active, browsing, height, width, fontSizeSp, density) {
            if (!document.isSynced || browsing || height == 0) return@LaunchedEffect
            val target = active.coerceAtLeast(0)
            snapshotFlow { list.layoutInfo }.first { it.totalItemsCount > target && it.viewportSize.height > 0 }
            // For a long seek, materialize only the destination neighbourhood.
            // Fine positioning then uses the actual height, not the font size.
            val outside = list.layoutInfo.visibleItemsInfo.none { it.index == target }
            if (outside) list.scrollToItem(target, -(height * 0.20f).roundToInt())
            val info = list.layoutInfo
            val row = info.visibleItemsInfo.firstOrNull { it.index == target } ?: return@LaunchedEffect
            val distance = lyricScrollDelta(height, row.offset + info.beforeContentPadding, row.size)
            val snap = initial || outside
            initial = false
            if (abs(distance) <= 1f || (distance < 0 && !list.canScrollBackward) ||
                (distance > 0 && !list.canScrollForward)
            ) return@LaunchedEffect
            if (snap) {
                list.scrollBy(distance)
            } else {
                val duration = (480f / playbackSpeed.coerceIn(1f, 2f)).roundToInt()
                list.followLyric(distance, duration, subpixel)
            }
        }

        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    translationY = subpixel.floatValue
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithCache {
                    val mask = Brush.verticalGradient(
                        0f to Color.Transparent, 0.095f to Color.Black,
                        0.88f to Color.Black, 1f to Color.Transparent,
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    }
                },
            contentPadding = PaddingValues(
                top = inset,
                bottom = if (document.isSynced) maxHeight * 0.60f else inset,
                start = 22.dp, end = 22.dp,
            ),
        ) {
            itemsIndexed(document.lines) { index, line ->
                val timed = index == active && line.words.isNotEmpty()
                LyricRow(
                    line = line,
                    focused = !document.isSynced || active == index,
                    timeMs = if (timed) adjustedTime else null,
                    playing = playing,
                    speed = playbackSpeed,
                    centered = centered,
                    ink = ink,
                    sizeSp = fontSizeSp,
                    onClose = onClose,
                    onJump = if (document.isSynced) {
                        {
                            browsing = false
                            onSeek(document.seekPositionMs(line, userOffsetMs))
                        }
                    } else null,
                )
            }
        }
        AnimatedVisibility(
            visible = browsing && !dragging, modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(160)), exit = fadeOut(tween(110)),
        ) {
            FilledTonalButton(onClick = { browsing = false }) { Text("回到当前") }
        }
    }
}

// LazyList places rows on integer coordinates. Keep the fractional part
// in a single layer, especially during the slow end of an automatic scroll.
// Manual scrolling cancels this mutation and immediately owns the list.
private suspend fun LazyListState.followLyric(distance: Float, duration: Int, subpixel: MutableFloatState) {
    scroll {
        var moved = 0
        try {
            AnimationState(initialValue = 0f).animateTo(
                distance.roundToInt().toFloat(),
                tween(duration, easing = CubicBezierEasing(0.22f, 0.74f, 0.26f, 1f)),
            ) {
                val next = value.roundToInt()
                val delta = (next - moved).toFloat()
                if (delta != 0f && abs(scrollBy(delta) - delta) > 0.5f) {
                    cancelAnimation()
                    return@animateTo
                }
                moved = next
                subpixel.floatValue = next - value
            }
        } finally {
            subpixel.floatValue = 0f
        }
    }
}

@Composable
private fun LyricRow(
    line: LyricsLine,
    focused: Boolean,
    timeMs: (() -> Long)?,
    playing: Boolean,
    speed: Float,
    centered: Boolean,
    ink: Color,
    sizeSp: Float,
    onClose: () -> Unit,
    onJump: (() -> Unit)?,
) {
    val focus by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.94f, stiffness = 295f),
        label = "lineFocus",
    )
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        modifier = Modifier.fillMaxWidth()
            .combinedClickable(
                onClickLabel = "返回封面", onClick = onClose,
                onLongClickLabel = if (onJump != null) "跳转到此句" else null, onLongClick = onJump,
            )
            .graphicsLayer {
                // Focus only changes drawing, so neighbouring verses never reflow.
                transformOrigin = TransformOrigin(if (centered) 0.5f else 0f, 0.5f)
                scaleX = 0.925f + focus * 0.075f
                scaleY = scaleX
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = 0.58f + 0.42f * focus
            }
            .padding(horizontal = 2.dp, vertical = 12.dp),
    ) {
        val ranges = remember(line, timeMs != null) { if (timeMs != null) line.timedRanges() else emptyList() }
        var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
        val reveal = timeMs != null && ranges.isNotEmpty()
        val wordInk = if (reveal) {
            Modifier.wordHighlight(ranges, timeMs, playing, speed, ink) { layout }
        } else Modifier
        Text(
            line.text,
            modifier = Modifier.fillMaxWidth().then(wordInk),
            color = if (reveal) ink.copy(alpha = 0.49f) else ink,
            onTextLayout = if (reveal) ({ layout = it }) else null,
            textAlign = align,
            fontWeight = FontWeight.Bold,
            fontSize = sizeSp.sp,
            lineHeight = (sizeSp * 1.4f).sp,
        )
        line.translation?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                it, modifier = Modifier.fillMaxWidth(), textAlign = align,
                color = ink.copy(alpha = 0.88f), fontWeight = FontWeight.Medium,
                fontSize = (sizeSp * 0.74f).sp, lineHeight = (sizeSp * 1.06f).sp,
            )
        }
    }
}
