package com.aether.player.core.domain

import com.aether.player.core.domain.util.ExternalMediaParser
import com.aether.player.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalMediaParserTest {

    @Test
    fun `parses audio and video external intents by mime type and file extension`() {
        val flac = ExternalMediaParser.parse(
            uri = "content://downloads/42",
            mimeType = "audio/flac",
            displayName = "Track01.flac",
        )
        assertEquals(MediaType.AUDIO, flac.mediaType)
        assertEquals("Track01.flac", flac.title)

        val mkv = ExternalMediaParser.parse(
            uri = "file:///storage/emulated/0/Movies/Anime_4K_HDR.mkv",
            mimeType = null,
            displayName = null,
        )
        assertEquals(MediaType.VIDEO, mkv.mediaType)
        assertEquals("Anime_4K_HDR.mkv", mkv.title)

        val dsd = ExternalMediaParser.parse(
            uri = "file:///music/symphony.dsf",
            mimeType = "application/octet-stream",
            displayName = "symphony.dsf",
        )
        assertEquals(MediaType.AUDIO, dsd.mediaType)
    }
}
