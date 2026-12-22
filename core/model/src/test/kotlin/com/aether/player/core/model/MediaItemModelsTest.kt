package com.aether.player.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaItemModelsTest {

    @Test
    fun `audio track builds accurate hi-res quality badge`() {
        val track = AudioTrack(
            id = "1",
            uri = "content://media/1",
            filePath = "/music/song.flac",
            folderPath = "/music",
            title = "Hotel California",
            codec = "flac",
            sampleRateHz = 96000,
            bitDepth = 24,
            isLossless = true,
            isHiRes = true,
        )

        assertEquals("FLAC 24bit/96kHz", track.qualityBadge)
    }

    @Test
    fun `audio track formats fractional sample rate like 44_1 kHz`() {
        val track = AudioTrack(
            id = "2",
            uri = "content://media/2",
            filePath = "/music/cd.wav",
            folderPath = "/music",
            title = "CD Rip",
            codec = "wav",
            sampleRateHz = 44100,
            bitDepth = 16,
            isLossless = true,
        )

        assertEquals("WAV 16bit/44.1kHz", track.qualityBadge)
        assertEquals("SQ", track.compactQualityBadge)
    }

    @Test
    fun `audio track builds compact tier badges cleanly`() {
        val hiRes = AudioTrack(
            id = "hr",
            uri = "content://media/hr",
            filePath = "/music/hr.flac",
            folderPath = "/music",
            title = "Hi-Res",
            codec = "flac",
            sampleRateHz = 96000,
            bitDepth = 24,
            isLossless = true,
            isHiRes = true,
        )
        val hq = hiRes.copy(id = "hq", codec = "mp3", isLossless = false, isHiRes = false, bitrateKbps = 320)
        val std = hq.copy(id = "std", bitrateKbps = 128)

        assertEquals("HR", hiRes.compactQualityBadge)
        assertEquals("HQ", hq.compactQualityBadge)
        assertEquals("MP3", std.compactQualityBadge)
    }

    @Test
    fun `video item computes resolution badge and watched fraction safely`() {
        val video4k = VideoItem(
            id = "v1",
            uri = "content://video/1",
            filePath = "/movies/demo.mkv",
            folderPath = "/movies",
            title = "Demo",
            durationMs = 100_000L,
            width = 3840,
            height = 2160,
            lastPositionMs = 25_000L,
            hdrType = HdrType.HDR10,
        )

        assertEquals("4K", video4k.resolutionBadge)
        assertEquals(0.25f, video4k.watchedFraction, 0.001f)

        val emptyVideo = video4k.copy(durationMs = 0L, width = 1920, height = 1080)
        assertEquals("1080p", emptyVideo.resolutionBadge)
        assertEquals(0f, emptyVideo.watchedFraction, 0.001f)
    }

    @Test
    fun `playback state helper flags reflect status`() {
        val idle = PlaybackState()
        assertFalse(idle.isPlaying)
        assertFalse(idle.hasMedia)

        val playing = idle.copy(
            currentMedia = PlayableMedia.External("e1", "file:///a.flac", "a.flac", MediaType.AUDIO),
            status = PlaybackStatus.PLAYING,
        )
        assertTrue(playing.isPlaying)
        assertTrue(playing.hasMedia)
    }
}
