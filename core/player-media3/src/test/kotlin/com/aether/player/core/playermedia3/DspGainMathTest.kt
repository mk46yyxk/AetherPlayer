package com.aether.player.core.playermedia3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aether.player.core.playermedia3.dsp.DspGainMath
import com.aether.player.core.playermedia3.dsp.ReplayGainAndBalanceAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class DspGainMathTest {

    @Test
    fun `converts ReplayGain dB to accurate linear scale`() {
        assertEquals(1.0f, DspGainMath.dbToLinearGain(0f), 0.001f)
        assertEquals(0.5012f, DspGainMath.dbToLinearGain(-6f), 0.01f)
        assertEquals(1.9953f, DspGainMath.dbToLinearGain(6f), 0.01f)
        assertEquals(0f, DspGainMath.volumeBoostPercentToDb(100), 0.001f)
        assertEquals(6.02f, DspGainMath.volumeBoostPercentToDb(200), 0.02f)
    }

    @Test
    fun `soft limiter prevents digital clipping above full scale`() {
        assertEquals(0.5f, DspGainMath.softLimit(0.5f), 0.0001f)
        assertEquals(-0.8f, DspGainMath.softLimit(-0.8f), 0.0001f)

        val limitedPos = DspGainMath.softLimit(2.5f)
        val limitedNeg = DspGainMath.softLimit(-2.5f)
        assertTrue(limitedPos in 0.95f..1.0f)
        assertTrue(limitedNeg in -1.0f..-0.95f)
    }

    @Test
    fun `computes stereo channel balance multipliers`() {
        assertEquals(1.0f to 1.0f, DspGainMath.computeChannelMultipliers(0f))
        assertEquals(1.0f to 0.0f, DspGainMath.computeChannelMultipliers(-1f))
        assertEquals(0.0f to 1.0f, DspGainMath.computeChannelMultipliers(1f))
        val (l, r) = DspGainMath.computeChannelMultipliers(0.4f)
        assertEquals(0.6f, l, 0.001f)
        assertEquals(1.0f, r, 0.001f)
    }

    @Test
    fun `ReplayGain processor bypasses cleanly when Pure Direct is enabled`() {
        val processor = ReplayGainAndBalanceAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(96_000, 2, C.ENCODING_PCM_FLOAT))

        processor.updateParameters(
            pureDirect = false,
            replayGainDb = -4.5f,
            channelBalance = 0f,
            monoDownmix = false,
        )
        assertTrue(processor.isActive)

        processor.updateParameters(
            pureDirect = true,
            replayGainDb = -4.5f,
            channelBalance = 0.5f,
            monoDownmix = true,
        )
        assertFalse(processor.isActive)
    }

    @Test
    fun `ReplayGain processor drains full input buffer including unaligned tail bytes`() {
        val processor = ReplayGainAndBalanceAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        processor.flush()
        processor.updateParameters(
            pureDirect = false,
            replayGainDb = 3.0f,
            channelBalance = 0.2f,
            monoDownmix = false,
        )

        val input = ByteBuffer.allocateDirect(10).order(ByteOrder.nativeOrder()).apply {
            putFloat(0.4f)
            putFloat(-0.4f)
            put(0x11)
            put(0x22)
            flip()
        }
        processor.queueInput(input)

        assertEquals(0, input.remaining())
        val output = processor.output
        assertEquals(10, output.remaining())
    }
}
