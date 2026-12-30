package com.aether.player.feature.music

import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.LyricsLine
import com.aether.player.core.model.LyricsWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricMotionTest {
    @Test
    fun previewFollowsOffsetsAndPrefersTheTranslation() {
        val document = LyricsDocument(
            listOf(
                LyricsLine(500, text = "前奏"),
                LyricsLine(1500, text = "海风", translation = "Sea breeze"),
                LyricsLine(3000, text = "尾声"),
            ),
            source = "LRC",
            offsetMs = 250,
        )
        assertEquals(LyricPreview("前奏", "海风"), document.previewAt(document.activeLineIndex(0)))
        assertEquals(LyricPreview("海风", "Sea breeze"), document.previewAt(document.activeLineIndex(750, 500)))
        assertEquals(LyricPreview("尾声", null), document.previewAt(2))
        assertNull(document.copy(lines = emptyList()).previewAt(-1))
    }

    @Test
    fun scrollingUsesMeasuredHeightAndKeepsVeryLongLinesReadable() {
        assertEquals(100f, lyricScrollDelta(1000, 450, 100), 0.01f)
        assertEquals(0f, lyricScrollDelta(1000, 250, 300), 0.01f)
        assertEquals(-50f, lyricScrollDelta(1000, 300, 100), 0.01f)
        assertEquals(0f, lyricScrollDelta(1000, 90, 1100), 0.01f)
    }

    @Test
    fun enhancedLyricsAccountForTrimmingSpacesAndSurrogatePairs() {
        val line = LyricsLine(
            100, text = "风 🌊来",
            words = listOf(
                LyricsWord(100, 200, "  风 "),
                LyricsWord(200, 500, "🌊"),
                LyricsWord(500, 800, "来 "),
            ),
        )
        val ranges = line.timedRanges()
        assertEquals(listOf("风 ", "🌊", "来"), ranges.map { line.text.substring(it.start, it.end) })
        assertEquals(0f, ranges[1].progressAt(100), 0f)
        assertEquals(0.5f, ranges[1].progressAt(350), 0f)
        assertEquals(1f, ranges[1].progressAt(900), 0f)
    }

    @Test
    fun missingOrMalformedWordTimingFallsBackToLineHighlight() {
        val line = LyricsLine(0, text = "光")
        assertTrue(line.timedRanges().isEmpty())
        assertTrue(line.copy(words = listOf(LyricsWord(0, 0, "光"))).timedRanges().isEmpty())
        assertTrue(line.copy(words = listOf(LyricsWord(0, 50, "其他"))).timedRanges().isEmpty())
        assertTrue(line.copy(text = "星光", words = listOf(
            LyricsWord(200, 300, "星"), LyricsWord(100, 200, "光"),
        )).timedRanges().isEmpty())
    }

    @Test
    fun horizontalSwipesRequireIntentAndWorkBothWays() {
        assertFalse(shouldSkipTrack(0f, 0))
        assertFalse(shouldSkipTrack(65f, 300))
        assertTrue(shouldSkipTrack(66f, 300))
        assertTrue(shouldSkipTrack(-66f, 300))
    }

    @Test
    fun wordClockDoesNotLoseAFrameWhenThePositionSampleChanges() {
        val clock = LyricFrameClock(1f)
        val start = 33_000_000_000L
        assertEquals(1000f, clock.position(start, 1000), 0f)
        var previous = 1000f
        for (frame in 1..120) {
            val ns = start + frame * 16_666_667L
            val sample = 1000L + (frame / 12) * 200L
            val now = clock.position(ns, sample)
            assertEquals(16.667f, now - previous, 0.01f)
            previous = now
        }
        assertFalse(clock.stalled)
    }

    @Test
    fun wordClockBoundsDriftAndTracksSeeksAtDifferentSpeeds() {
        val clock = LyricFrameClock(1.5f)
        assertEquals(100f, clock.position(0L, 100), 0f)
        assertEquals(250f, clock.position(100_000_000L, 100), 0f)
        // A 3 ms real-time correction moves a 1.5x playhead by 4.5 media ms.
        assertEquals(400f - 3f * 1.5f, clock.position(200_000_000L, 380), 0f)
        assertEquals(8000f, clock.position(220_000_000L, 8000), 0f)
        assertEquals(7975f, clock.position(240_000_000L, 7975), 0f)
        assertEquals(8365f, clock.position(900_000_000L, 7975), 0f)
        assertTrue(clock.stalled)
        assertEquals(8400f, clock.position(1_300_000_000L, 8400), 0f)
        assertFalse(clock.stalled)
        val slow = LyricFrameClock(0.5f)
        slow.position(0L, 100)
        assertEquals(150f, slow.position(100_000_000L, 100), 0f)
    }

    @Test
    fun highRefreshClockStaysSmoothAcrossJitterySamples() {
        val clock = LyricFrameClock(1f)
        var before = clock.position(0L, 0)
        for (frame in 1..480) {
            val tick = frame / 24
            val jitter = when {
                tick == 0 -> 0L
                tick % 2 == 0 -> -14L
                else -> 14L
            }
            val now = clock.position(frame * 1_000_000_000L / 120, tick * 200L + jitter)
            assertEquals(1000f / 120, now - before, 3.01f)
            assertEquals(frame * 1000f / 120, now, 15f)
            assertFalse(clock.stalled)
            before = now
        }
    }

    @Test
    fun timelineAvoidsRepaintingTheSamePixelAndHandlesUnknownDurations() {
        assertEquals(0f, timelineFraction(10, 0, 500), 0f)
        assertEquals(0f, timelineFraction(-1, 240_000, 500), 0f)
        assertEquals(1f, timelineFraction(240_001, 240_000, 500), 0f)
        assertEquals(0.25f, timelineFraction(60_000, 240_000, 0), 0f)
        assertEquals(0.25f, timelineFraction(60_000, 240_000, 500), 0f)
        assertEquals(0.25f, timelineFraction(60_200, 240_000, 500), 0f)
        assertEquals(0.252f, timelineFraction(60_400, 240_000, 500), 0.00001f)
    }
}
