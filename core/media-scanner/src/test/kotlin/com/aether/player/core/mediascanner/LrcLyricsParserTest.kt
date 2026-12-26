package com.aether.player.core.mediascanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class LrcLyricsParserTest {

    @Test
    fun `parses synced multi-timestamp bilingual LRC with offset and finds active line`() {
        val raw = """
            [ti:Hi-Res Song]
            [offset:250]
            [00:10.00][01:00.50]Hello World
            [00:10.00]你好世界
            [00:25.500]<00:25.50>Second <00:26.20>Line
        """.trimIndent()

        val doc = LrcLyricsParser.parse(raw, source = "test")
        assertTrue(doc.isSynced)
        assertEquals(250L, doc.offsetMs)
        assertEquals(3, doc.lines.size)

        assertEquals(10_000L, doc.lines[0].startTimeMs)
        assertEquals("Hello World", doc.lines[0].text)
        assertEquals("你好世界", doc.lines[0].translation)

        assertEquals(25_500L, doc.lines[1].startTimeMs)
        assertEquals("Second Line", doc.lines[1].text)
        assertEquals(2, doc.lines[1].words.size)

        assertEquals(60_500L, doc.lines[2].startTimeMs)
        assertEquals("Hello World", doc.lines[2].text)

        // With +250ms offset, playback position 9800ms -> adjusted 10050ms -> line 0
        assertEquals(0, LrcLyricsParser.findActiveLineIndex(doc, 9_800L))
        assertEquals(1, LrcLyricsParser.findActiveLineIndex(doc, 30_000L))
        assertEquals(2, LrcLyricsParser.findActiveLineIndex(doc, 65_000L))
    }

    @Test
    fun `manual offset and line seeking stay in sync at start and exact boundaries`() {
        val doc = LrcLyricsParser.parse("[offset:250]\n[00:00.20]A\n[00:04.00]B", source = "test")
        assertEquals(0L, doc.seekPositionMs(doc.lines.first(), 500L))
        val time = doc.seekPositionMs(doc.lines.last(), -500L)
        assertEquals(4_250L, time)
        assertEquals(0, doc.activeLineIndex(time - 1, -500L))
        assertEquals(1, doc.activeLineIndex(time, -500L))
        assertEquals(-1, doc.activeLineIndex(0, -500L))
        assertEquals(-1, doc.copy(isSynced = false).activeLineIndex(time))
        assertEquals(-1, doc.copy(lines = emptyList()).activeLineIndex(time))
    }

    @Test
    fun `decodes GB18030 Chinese LRC bytes cleanly`() {
        val sample = "[00:05.20]月光洒在无损音轨上"
        val gbkBytes = sample.toByteArray(Charset.forName("GB18030"))
        val doc = LrcLyricsParser.parseBytes(gbkBytes, source = "gbk.lrc")
        assertEquals(1, doc.lines.size)
        assertEquals("月光洒在无损音轨上", doc.lines[0].text)
        assertEquals(5_200L, doc.lines[0].startTimeMs)
    }
}
