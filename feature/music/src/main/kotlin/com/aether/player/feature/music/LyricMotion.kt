package com.aether.player.feature.music

import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.LyricsLine
import kotlin.math.abs

/** Measured rows include translations and wrapped lines. Keep their centre in
 * the reading band, unless that would put the first line above the viewport. */
internal fun lyricScrollDelta(
    viewportPx: Int,
    rowTopPx: Int,
    rowHeightPx: Int,
): Float {
    val anchor = (viewportPx * 0.40f - rowHeightPx * 0.5f).coerceAtLeast(viewportPx * 0.09f)
    return rowTopPx - anchor
}

internal data class LyricPreview(val main: String, val secondary: String?)

internal fun LyricsDocument.previewAt(index: Int): LyricPreview? {
    val first = index.coerceAtLeast(0)
    val line = lines.getOrNull(first) ?: return null
    val secondary = line.translation?.takeIf { it.isNotBlank() } ?: lines.getOrNull(first + 1)?.text
    return LyricPreview(line.text, secondary)
}

// Enhanced LRC tags refer to text segments, not necessarily single glyphs.
// Offsets are UTF-16 indices in the displayed string, including spaces. Ignore
// malformed timing data rather than highlighting a different part of the line.
internal data class WordRange(
    val start: Int,
    val end: Int,
    val startMs: Long,
    val endMs: Long,
) {
    fun progressAt(timeMs: Long): Float = when {
        timeMs <= startMs -> 0f
        timeMs >= endMs -> 1f
        else -> (timeMs - startMs).toFloat() / (endMs - startMs)
    }
}

internal fun LyricsLine.timedRanges(): List<WordRange> {
    if (words.isEmpty() || text.isBlank()) return emptyList()
    val joined = words.joinToString("") { it.text }
    val leading = joined.length - joined.trimStart().length
    if (joined.trim() != text) return emptyList()
    var cursor = -leading
    var previousStart = Long.MIN_VALUE
    return buildList {
        for (word in words) {
            if (word.startTimeMs < previousStart || word.endTimeMs <= word.startTimeMs) return emptyList()
            previousStart = word.startTimeMs
            val start = cursor.coerceAtLeast(0)
            cursor += word.text.length
            val end = cursor.coerceAtMost(text.length)
            if (end > start) add(WordRange(start, end, word.startTimeMs, word.endTimeMs))
        }
    }
}

internal fun shouldSkipTrack(dragPx: Float, widthPx: Int): Boolean =
    widthPx > 0 && abs(dragPx) >= widthPx * 0.22f

// Player updates arrive about every 200 ms. Keep a single frame clock for a
// timed line. Normal sample jitter adjusts its phase gently, seeks snap, and
// missing samples cannot let the highlight run ahead indefinitely.
internal class LyricFrameClock(private val speed: Float) {
    companion object {
        const val MAX_LEAD_MS = 260f
    }

    private var originNs = 0L
    private var originMs = 0f
    private var sample = Long.MIN_VALUE
    var stalled = false
        private set

    fun position(frameNs: Long, sampleMs: Long): Float {
        val elapsed = (frameNs - originNs) / 1_000_000f
        val predicted = originMs + elapsed * speed
        if (sample != sampleMs) {
            val error = sampleMs - predicted
            originMs = when {
                sample == Long.MIN_VALUE || sampleMs < sample || abs(error) > 80f * speed -> sampleMs.toFloat()
                else -> predicted + (error * 0.25f).coerceIn(-3f * speed, 3f * speed)
            }
            sample = sampleMs
            originNs = frameNs
            stalled = false
            return originMs
        }
        stalled = elapsed >= MAX_LEAD_MS
        return if (stalled) originMs + MAX_LEAD_MS * speed else predicted
    }
}
