package com.aether.player.core.common

import com.aether.player.core.common.text.SubtitleTimeShifter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SubtitleTimeShifterTest {

    @Test
    fun `decodes GB18030 Chinese SRT and shifts timestamps with zero floor clamping`() {
        val rawSrt = """
            1
            00:00:01,000 --> 00:00:03,500
            你好，无损影音世界！
        """.trimIndent()

        val gbkBytes = rawSrt.toByteArray(Charset.forName("GB18030"))
        val shiftedForward = SubtitleTimeShifter.normalizeAndShift(
            rawBytes = gbkBytes,
            mimeType = "application/x-subrip",
            offsetMs = 1_500L,
        )
        assertTrue(shiftedForward.contains("00:00:02,500 --> 00:00:05,000"))
        assertTrue(shiftedForward.contains("你好，无损影音世界！"))

        val shiftedBackwardClamped = SubtitleTimeShifter.normalizeAndShift(
            rawBytes = gbkBytes,
            mimeType = "application/x-subrip",
            offsetMs = -2_000L,
        )
        assertTrue(shiftedBackwardClamped.contains("00:00:00,000 --> 00:00:01,500"))
    }

    @Test
    fun `shifts ASS dialogue lines while preserving override styling tags`() {
        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:10.50,0:00:14.25,Default,,0,0,0,,{\fad(200,200)}特效字幕测试
        """.trimIndent()

        val shifted = SubtitleTimeShifter.shiftText(ass, "text/x-ssa", offsetMs = 500L)
        assertTrue(shifted.contains("Dialogue: 0,0:00:11.00,0:00:14.75,Default,,0,0,0,,{\\fad(200,200)}特效字幕测试"))
    }

    @Test
    fun `guesses MIME types for all supported external subtitle formats`() {
        assertEquals("text/x-ssa", SubtitleTimeShifter.guessMimeType("anime.chs.ass"))
        assertEquals("text/x-ssa", SubtitleTimeShifter.guessMimeType("movie.ssa"))
        assertEquals("text/vtt", SubtitleTimeShifter.guessMimeType("lecture.vtt"))
        assertEquals("application/x-subrip", SubtitleTimeShifter.guessMimeType("film.srt"))
    }
}
