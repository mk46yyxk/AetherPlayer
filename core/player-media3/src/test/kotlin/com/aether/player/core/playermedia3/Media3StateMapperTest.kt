package com.aether.player.core.playermedia3

import androidx.media3.common.C
import androidx.media3.common.Player
import com.aether.player.core.model.AudioOutputMode
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.model.PlaybackStatus
import com.aether.player.core.model.RepeatMode
import com.aether.player.core.playerapi.AudioOutputDeviceInfo
import com.aether.player.core.playerapi.AudioOutputState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Media3StateMapperTest {

    @Test
    fun `maps ExoPlayer playback states and repeat modes accurately`() {
        assertEquals(PlaybackStatus.IDLE, Media3StateMapper.mapPlaybackStatus(Player.STATE_IDLE, false, false))
        assertEquals(PlaybackStatus.BUFFERING, Media3StateMapper.mapPlaybackStatus(Player.STATE_BUFFERING, true, false))
        assertEquals(PlaybackStatus.PLAYING, Media3StateMapper.mapPlaybackStatus(Player.STATE_READY, true, false))
        assertEquals(PlaybackStatus.PAUSED, Media3StateMapper.mapPlaybackStatus(Player.STATE_READY, false, false))
        assertEquals(PlaybackStatus.ENDED, Media3StateMapper.mapPlaybackStatus(Player.STATE_ENDED, true, false))
        assertEquals(PlaybackStatus.ERROR, Media3StateMapper.mapPlaybackStatus(Player.STATE_READY, true, true))

        RepeatMode.entries.forEach { mode ->
            assertEquals(mode, Media3StateMapper.fromExoRepeatMode(Media3StateMapper.toExoRepeatMode(mode)))
        }
    }

    @Test
    fun `maps PCM encodings and constructs transparent AudioSignalPath`() {
        assertEquals(24, Media3StateMapper.pcmEncodingToBitDepth(C.ENCODING_PCM_24BIT))
        assertEquals(32, Media3StateMapper.pcmEncodingToBitDepth(C.ENCODING_PCM_FLOAT))

        val hiResTrack = AudioTrack(
            id = "a1",
            uri = "content://audio/1",
            filePath = "/music/master.flac",
            folderPath = "/music",
            title = "Master Recording",
            codec = "FLAC",
            sampleRateHz = 192_000,
            bitDepth = 24,
            bitrateKbps = 5200,
            channels = 2,
            isLossless = true,
            isHiRes = true,
        )
        val dacOutput = AudioOutputState(
            activeDevice = AudioOutputDeviceInfo(
                id = 10,
                name = "FiiO KA17 USB DAC",
                isUsbDac = true,
                supportsBitPerfect = true,
            ),
            activeMode = AudioOutputMode.BIT_PERFECT_USB,
            negotiatedSampleRateHz = 192_000,
            negotiatedBitDepth = 24,
        )

        val signalPath = Media3StateMapper.buildSignalPath(
            currentMedia = PlayableMedia.Audio(hiResTrack),
            audioFormat = null,
            decoderMode = DecoderMode.AUTO,
            pureDirect = true,
            enableFloatOutput = true,
            outputState = dacOutput,
        )

        assertNotNull(signalPath)
        assertEquals("FLAC", signalPath!!.sourceCodec)
        assertEquals(192_000, signalPath.sourceSampleRateHz)
        assertEquals(24, signalPath.sourceBitDepth)
        assertTrue(signalPath.pureDirectActive)
        assertTrue(signalPath.activeDspStages.isEmpty())
        assertEquals(AudioOutputMode.BIT_PERFECT_USB, signalPath.outputMode)
        assertEquals("FiiO KA17 USB DAC", signalPath.outputDeviceName)
    }

    @Test
    fun `disables float PCM output for non-unity speed and video so SonicAudioProcessor applies speed`() {
        assertTrue(Media3StateMapper.shouldUseFloatOutputForPlayback(true, 1.0f, MediaType.AUDIO))
        assertFalse(Media3StateMapper.shouldUseFloatOutputForPlayback(true, 1.5f, MediaType.AUDIO))
        assertFalse(Media3StateMapper.shouldUseFloatOutputForPlayback(true, 0.75f, MediaType.AUDIO))
        assertFalse(Media3StateMapper.shouldUseFloatOutputForPlayback(true, 2.0f, MediaType.AUDIO))
        assertFalse(Media3StateMapper.shouldUseFloatOutputForPlayback(true, 1.0f, MediaType.VIDEO))
        assertFalse(Media3StateMapper.shouldUseFloatOutputForPlayback(false, 1.0f, MediaType.AUDIO))
    }
}
