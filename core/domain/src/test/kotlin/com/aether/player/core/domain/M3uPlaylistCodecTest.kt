package com.aether.player.core.domain

import com.aether.player.core.domain.util.M3uPlaylistCodec
import com.aether.player.core.model.AudioTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistCodecTest {

    @Test
    fun `exports and parses M3U8 playlists accurately`() {
        val tracks = listOf(
            AudioTrack(
                id = "a1",
                uri = "content://audio/1",
                filePath = "/storage/emulated/0/Music/01_Master.flac",
                folderPath = "/storage/emulated/0/Music",
                title = "Master Track",
                artist = "Studio Band",
                durationMs = 245_000L,
            ),
            AudioTrack(
                id = "a2",
                uri = "content://audio/2",
                filePath = "/storage/emulated/0/Music/02_Acoustic.wav",
                folderPath = "/storage/emulated/0/Music",
                title = "Acoustic",
                artist = "",
                durationMs = 180_000L,
            ),
        )

        val m3u = M3uPlaylistCodec.encode(tracks)
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#EXTINF:245,Studio Band - Master Track"))

        val paths = M3uPlaylistCodec.decodePaths(m3u)
        assertEquals(
            listOf(
                "/storage/emulated/0/Music/01_Master.flac",
                "/storage/emulated/0/Music/02_Acoustic.wav",
            ),
            paths,
        )
    }
}
