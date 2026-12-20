package com.aether.player.core.playermedia3.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tanh

object DspGainMath {

    fun dbToLinearGain(gainDb: Float): Float {
        if (abs(gainDb) < 0.001f) return 1.0f
        return 10.0.pow(gainDb / 20.0).toFloat().coerceIn(0.05f, 4.0f)
    }

    /**
     * Converts a 100%-200% software volume boost percentage into dB (+0 dB to +6.02 dB).
     */
    fun volumeBoostPercentToDb(percent: Int): Float {
        val clamped = percent.coerceIn(100, 200)
        if (clamped <= 100) return 0f
        return (20.0 * log10(clamped / 100.0)).toFloat()
    }

    /**
     * Smooth soft-knee limiter above 0.95 full-scale to prevent harsh digital clipping
     * when positive ReplayGain or 200% software boost is applied.
     */
    fun softLimit(sample: Float): Float {
        val absVal = abs(sample)
        if (absVal <= 0.95f) return sample
        val sign = if (sample >= 0f) 1f else -1f
        val excess = (absVal - 0.95f) / 0.05f
        val compressed = 0.95f + 0.05f * tanh(excess.toDouble()).toFloat()
        return sign * compressed.coerceAtMost(1.0f)
    }

    fun computeChannelMultipliers(balance: Float): Pair<Float, Float> {
        val clamped = balance.coerceIn(-1f, 1f)
        val left = if (clamped > 0f) (1f - clamped) else 1f
        val right = if (clamped < 0f) (1f + clamped) else 1f
        return left to right
    }
}

/**
 * Lossless-aware Media3 AudioProcessor performing ReplayGain staging, 100%-200% video volume boost,
 * soft peak limiting, stereo channel balance, and mono downmix on 32-bit Float & 16-bit PCM streams.
 *
 * When Pure Direct mode is active (and volume boost is neutral 100%), [isActive] returns false
 * for zero-copy bit-transparent passthrough.
 */
@OptIn(UnstableApi::class)
class ReplayGainAndBalanceAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var pureDirectEnabled: Boolean = false

    @Volatile
    private var replayGainDb: Float = 0f

    @Volatile
    private var volumeBoostPercent: Int = 100

    @Volatile
    private var channelBalance: Float = 0f

    @Volatile
    private var monoDownmix: Boolean = false

    fun updateParameters(
        pureDirect: Boolean,
        replayGainDb: Float,
        channelBalance: Float,
        monoDownmix: Boolean,
        volumeBoostPercent: Int = this.volumeBoostPercent,
    ) {
        this.pureDirectEnabled = pureDirect
        this.replayGainDb = replayGainDb.coerceIn(-18f, 18f)
        this.channelBalance = channelBalance.coerceIn(-1f, 1f)
        this.monoDownmix = monoDownmix
        this.volumeBoostPercent = volumeBoostPercent.coerceIn(100, 200)
    }

    fun setVolumeBoostPercent(percent: Int) {
        this.volumeBoostPercent = percent.coerceIn(100, 200)
    }

    private fun hasActiveProcessing(): Boolean {
        val boostActive = volumeBoostPercent > 100
        if (pureDirectEnabled && !boostActive) return false
        return boostActive || abs(replayGainDb) >= 0.05f || abs(channelBalance) >= 0.01f || monoDownmix
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        if (!supported) return AudioProcessor.AudioFormat.NOT_SET
        return inputAudioFormat
    }

    override fun isActive(): Boolean = super.isActive() && hasActiveProcessing()

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!hasActiveProcessing()) {
            val remaining = inputBuffer.remaining()
            if (remaining == 0) return
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val totalGainDb = (if (pureDirectEnabled) 0f else replayGainDb) +
            DspGainMath.volumeBoostPercentToDb(volumeBoostPercent)
        val gain = DspGainMath.dbToLinearGain(totalGainDb)
        val effectiveBalance = if (pureDirectEnabled) 0f else channelBalance
        val (leftMul, rightMul) = DspGainMath.computeChannelMultipliers(effectiveBalance)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val mono = !pureDirectEnabled && monoDownmix && channels == 2

        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_FLOAT -> {
                if (channels == 2) {
                    while (inputBuffer.remaining() >= 8) {
                        var l = inputBuffer.float
                        var r = inputBuffer.float
                        if (mono) {
                            val m = (l + r) * 0.5f
                            l = m
                            r = m
                        }
                        out.putFloat(DspGainMath.softLimit(l * gain * leftMul))
                        out.putFloat(DspGainMath.softLimit(r * gain * rightMul))
                    }
                } else {
                    while (inputBuffer.remaining() >= 4) {
                        val s = inputBuffer.float
                        out.putFloat(DspGainMath.softLimit(s * gain))
                    }
                }
            }

            C.ENCODING_PCM_16BIT -> {
                if (channels == 2) {
                    while (inputBuffer.remaining() >= 4) {
                        var l = inputBuffer.short / 32768f
                        var r = inputBuffer.short / 32768f
                        if (mono) {
                            val m = (l + r) * 0.5f
                            l = m
                            r = m
                        }
                        val outL = (DspGainMath.softLimit(l * gain * leftMul) * 32767f).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        val outR = (DspGainMath.softLimit(r * gain * rightMul) * 32767f).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        out.putShort(outL)
                        out.putShort(outR)
                    }
                } else {
                    while (inputBuffer.remaining() >= 2) {
                        val s = inputBuffer.short / 32768f
                        val outS = (DspGainMath.softLimit(s * gain) * 32767f).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        out.putShort(outS)
                    }
                }
            }
        }

        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }

        out.flip()
    }
}
