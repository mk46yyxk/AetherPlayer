package com.aether.player.core.mediascanner

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.Charset

class CueSheetParserTest {

    @Test
    fun `parses Red Book CUE sheet with accurate frame-to-ms timestamps and end boundaries`() {
        val cue = """
            REM GENRE Jazz
            REM DATE 1994
            PERFORMER "Eagles"
            TITLE "Hell Freezes Over"
            FILE "Hell Freezes Over.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Get Over It"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Hotel California"
                PERFORMER "Eagles Live"
                INDEX 01 03:31:38
              TRACK 03 AUDIO
                TITLE "Tequila Sunrise"
                INDEX 01 10:43:00
        """.trimIndent()

        val tracks = CueSheetParser.parse(cue, totalImageDurationMs = 900_000L)
        assertEquals(3, tracks.size)

        assertEquals("Get Over It", tracks[0].title)
        assertEquals("Eagles", tracks[0].performer)
        assertEquals("Jazz", tracks[0].genre)
        assertEquals(1994, tracks[0].year)
        assertEquals(0L, tracks[0].startMs)
        // 3m31s + 38/75s = 211000 + 506 = 211506ms
        assertEquals(211_506L, tracks[0].endMs)

        assertEquals("Hotel California", tracks[1].title)
        assertEquals("Eagles Live", tracks[1].performer)
        assertEquals(211_506L, tracks[1].startMs)
        assertEquals(643_000L, tracks[1].endMs)

        assertEquals(643_000L, tracks[2].startMs)
        assertEquals(900_000L, tracks[2].endMs)
    }

    @Test
    fun `decodes GBK encoded Chinese CUE sheets`() {
        val cue = """
            PERFORMER "陈奕迅"
            TITLE "黑白灰"
            FILE "黑白灰.flac" WAVE
              TRACK 01 AUDIO
                TITLE "十年"
                INDEX 01 00:00:00
        """.trimIndent()

        val tracks = CueSheetParser.parseBytes(cue.toByteArray(Charset.forName("GB18030")))
        assertEquals(1, tracks.size)
        assertEquals("十年", tracks[0].title)
        assertEquals("陈奕迅", tracks[0].performer)
        assertEquals("黑白灰", tracks[0].albumTitle)
    }
}
