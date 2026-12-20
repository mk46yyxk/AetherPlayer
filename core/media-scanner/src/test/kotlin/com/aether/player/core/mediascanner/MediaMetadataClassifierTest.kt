package com.aether.player.core.mediascanner

import com.aether.player.core.model.HdrType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaMetadataClassifierTest {

    @Test
    fun `classifies lossless and Hi-Res audio accurately`() {
        val flacCodec = MediaMetadataClassifier.normalizeAudioCodec(null, "audio/flac", "/music/a.flac")
        assertEquals("FLAC", flacCodec)
        assertTrue(MediaMetadataClassifier.isLosslessAudio(flacCodec, "/music/a.flac"))
        assertTrue(MediaMetadataClassifier.isHiResAudio(isLossless = true, sampleRateHz = 96_000, bitDepth = 24))
        assertFalse(MediaMetadataClassifier.isHiResAudio(isLossless = true, sampleRateHz = 44_100, bitDepth = 16))

        val mp3Codec = MediaMetadataClassifier.normalizeAudioCodec("audio/mpeg", "audio/mpeg", "/music/b.mp3")
        assertEquals("MP3", mp3Codec)
        assertFalse(MediaMetadataClassifier.isLosslessAudio(mp3Codec, "/music/b.mp3"))
        assertFalse(MediaMetadataClassifier.isHiResAudio(isLossless = false, sampleRateHz = 96_000, bitDepth = 24))
    }

    @Test
    fun `parses ReplayGain tags and HDR transfer profiles`() {
        assertEquals(-5.42f, MediaMetadataClassifier.parseReplayGainDb("-5.42 dB")!!, 0.001f)
        assertEquals(1.2f, MediaMetadataClassifier.parseReplayGainDb("+1.2dB")!!, 0.001f)
        assertEquals(null, MediaMetadataClassifier.parseReplayGainDb(""))

        assertEquals(HdrType.DOLBY_VISION, MediaMetadataClassifier.detectHdrType("video/dolby-vision", null))
        assertEquals(HdrType.HDR10, MediaMetadataClassifier.detectHdrType("video/hevc", 6))
        assertEquals(HdrType.HLG, MediaMetadataClassifier.detectHdrType("video/hevc", 7))
        assertEquals(HdrType.SDR, MediaMetadataClassifier.detectHdrType("video/avc", 3))
        assertEquals("HEVC", MediaMetadataClassifier.normalizeVideoCodec("video/hevc"))
        assertEquals("AV1", MediaMetadataClassifier.normalizeVideoCodec("video/av01"))
    }
}
