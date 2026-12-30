package com.aether.player.feature.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import java.text.Bidi

@Composable
internal fun Modifier.wordHighlight(
    ranges: List<WordRange>,
    positionMs: () -> Long,
    playing: Boolean,
    speed: Float,
    ink: Color,
    layout: () -> TextLayoutResult?,
): Modifier {
    val time = remember(positionMs, ranges, playing, speed) { mutableFloatStateOf(positionMs().toFloat()) }
    LaunchedEffect(positionMs, ranges, playing, speed) {
        if (!playing) return@LaunchedEffect
        val clock = LyricFrameClock(speed)
        val wakeAt = ranges.first().startMs - speed * LyricFrameClock.MAX_LEAD_MS
        val end = ranges.last().endMs
        while (isActive) {
            val sample = withFrameNanos { frame ->
                positionMs().also { time.floatValue = clock.position(frame, it) }
            }
            // Stop requesting frames on buffering, after the last word, and
            // before the timed line starts. A seek also wakes this observer.
            when {
                sample >= end -> {
                    time.floatValue = end.toFloat()
                    snapshotFlow(positionMs).first { it < end }
                }
                sample < wakeAt -> snapshotFlow(positionMs).first { it >= wakeAt }
                clock.stalled -> snapshotFlow(positionMs).first { it != sample }
            }
        }
    }
    // Isolate the moving fill from the translation and the rest of the list.
    return graphicsLayer().drawWithCache {
        val reveal = layout()?.let { WordReveal(it, ink) }
        onDrawWithContent {
            drawContent()
            val now = if (playing) time.floatValue.toLong() else positionMs()
            val word = ranges.firstOrNull { it.endMs > now }
            reveal?.draw(this, word, now)
        }
    }
}

// Geometry belongs to a particular text layout, not to a playback timestamp.
// Recompute only when crossing a timed segment or a visual line boundary.
private class WordReveal(private val text: TextLayoutResult, private val ink: Color) {
    private val bidi = text.layoutInput.text.text.let { Bidi.requiresBidi(it.toCharArray(), 0, it.length) }
    private var word: WordRange? = null
    private var start = 0
    private var end = 0
    private var top = 0f
    private var bottom = 0f
    private var bounds = Rect.Zero
    private var prefix: Path? = null
    private var segment: Path? = null
    private var rtl = false

    fun draw(scope: DrawScope, current: WordRange?, now: Long) = with(scope) {
        if (current == null) {
            drawText(text, color = ink)
            return@with
        }
        val cursor = current.start + (current.end - current.start) * current.progressAt(now)
        if (current !== word || cursor < start || cursor >= end) {
            val row = text.getLineForOffset(cursor.toInt().coerceAtMost(current.end - 1))
            start = maxOf(current.start, text.getLineStart(row))
            end = minOf(current.end, text.getLineEnd(row))
            top = text.getLineTop(row)
            bottom = text.getLineBottom(row)
            val path = text.getPathForRange(start, end)
            bounds = path.getBounds()
            if (bidi) {
                // A bidirectional prefix can be visually disjoint.
                prefix = if (start > 0) text.getPathForRange(0, start) else null
                segment = path
                rtl = text.getBidiRunDirection(start) == ResolvedTextDirection.Rtl
            }
            word = current
        }
        if (start >= end) return@with
        val width = bounds.width * ((cursor - start) / (end - start)).coerceIn(0f, 1f)
        if (!bidi) {
            // The common case needs only a rectangular clip, including the
            // already sung portion of this visual line.
            if (top > 0f) clipRect(bottom = top) { drawText(text, color = ink) }
            clipRect(top = top, right = bounds.left + width, bottom = bottom) { drawText(text, color = ink) }
        } else {
            prefix?.let { clipPath(it) { drawText(text, color = ink) } }
            segment?.let { path ->
                clipPath(path) {
                    clipRect(
                        left = if (rtl) bounds.right - width else bounds.left,
                        right = if (rtl) bounds.right else bounds.left + width,
                    ) { drawText(text, color = ink) }
                }
            }
        }
    }
}
