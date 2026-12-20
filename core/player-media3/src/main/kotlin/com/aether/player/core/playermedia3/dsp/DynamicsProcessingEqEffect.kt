package com.aether.player.core.playermedia3.dsp

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import com.aether.player.core.model.AudioDspConfig
import com.aether.player.core.playerapi.AudioDspEffect
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SPI #4 implementation: 10-band ISO Graphic Equalizer + Pre-amp + Soft Limiter
 * powered by Android native [DynamicsProcessing] (API 28+) with API 26-27 [Equalizer]/[BassBoost] fallback.
 * Immediately bypasses when Pure Direct mode is active.
 */
@Singleton
class DynamicsProcessingEqEffect @Inject constructor() : AudioDspEffect {

    override val effectId: String = "aether_10band_eq"
    override val displayName: String = "10-Band EQ & Limiter"
    override val priority: Int = 10

    private var _isActive: Boolean = false
    override val isActive: Boolean get() = _isActive

    private var currentSessionId: Int = 0
    private var currentConfig: AudioDspConfig = AudioDspConfig()
    private var currentBandGainsDb: List<Float> = List(BAND_FREQUENCIES_HZ.size) { 0f }
    private var currentPreampDb: Float = 0f

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var legacyBassBoost: BassBoost? = null

    override fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        releaseNativeEffects()
        currentSessionId = audioSessionId
        applyCurrentParameters()
    }

    override fun applyConfig(config: AudioDspConfig) {
        currentConfig = config
        if (config.pureDirectEnabled) {
            bypass()
        } else {
            applyCurrentParameters()
        }
    }

    fun updateBandGains(bandGainsDb: List<Float>, preampDb: Float = 0f) {
        currentBandGainsDb = List(BAND_FREQUENCIES_HZ.size) { idx ->
            bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        currentPreampDb = preampDb.coerceIn(-12f, 12f)
        if (!currentConfig.pureDirectEnabled) {
            applyCurrentParameters()
        }
    }

    override fun bypass() {
        _isActive = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dynamicsProcessing?.enabled = false
            }
            legacyEqualizer?.enabled = false
            legacyBassBoost?.enabled = false
        }
    }

    override fun release() {
        _isActive = false
        currentSessionId = 0
        releaseNativeEffects()
    }

    private fun applyCurrentParameters() {
        val shouldEnable = !currentConfig.pureDirectEnabled &&
            (currentConfig.eqEnabled || currentConfig.bassBoostStrength > 0.01f)
        if (!shouldEnable || currentSessionId <= 0) {
            bypass()
            return
        }

        val bassExtraDb = currentConfig.bassBoostStrength.coerceIn(0f, 1f) * 6f
        val effectiveGains = currentBandGainsDb.mapIndexed { idx, gain ->
            val eqGain = if (currentConfig.eqEnabled) gain else 0f
            val bassWeight = when (idx) {
                0 -> 1.0f
                1 -> 0.85f
                2 -> 0.45f
                else -> 0f
            }
            (eqGain + bassExtraDb * bassWeight).coerceIn(-12f, 12f)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            applyDynamicsProcessingApi28(effectiveGains, if (currentConfig.eqEnabled) currentPreampDb else 0f)
        } else {
            applyLegacyEq(effectiveGains)
        }
    }

    private fun applyDynamicsProcessingApi28(gainsDb: List<Float>, preampDb: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching {
            val dp = dynamicsProcessing ?: createDynamicsProcessing(currentSessionId).also {
                dynamicsProcessing = it
            }
            dp.setInputGainAllChannelsTo(preampDb)
            gainsDb.forEachIndexed { bandIndex, gainDb ->
                val band = DynamicsProcessing.EqBand(
                    true,
                    BAND_FREQUENCIES_HZ[bandIndex],
                    gainDb,
                )
                dp.setPreEqBandAllChannelsTo(bandIndex, band)
            }
            dp.enabled = true
            _isActive = true
        }.onFailure {
            _isActive = false
        }
    }

    private fun createDynamicsProcessing(sessionId: Int): DynamicsProcessing {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            error("DynamicsProcessing requires API 28+")
        }
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            /* channelCount = */ 2,
            /* preEqInUse = */ true,
            /* preEqBandCount = */ BAND_FREQUENCIES_HZ.size,
            /* mbcInUse = */ false,
            /* mbcBandCount = */ 0,
            /* postEqInUse = */ false,
            /* postEqBandCount = */ 0,
            /* limiterInUse = */ true,
        ).build()
        return DynamicsProcessing(0, sessionId, config).apply {
            val limiter = DynamicsProcessing.Limiter(
                /* inUse = */ true,
                /* enabled = */ true,
                /* linkGroup = */ 0,
                /* attackTime = */ 2f,
                /* releaseTime = */ 60f,
                /* ratio = */ 10f,
                /* threshold = */ -0.5f,
                /* postGain = */ 0f,
            )
            setLimiterAllChannelsTo(limiter)
        }
    }

    private fun applyLegacyEq(gainsDb: List<Float>) {
        runCatching {
            val eq = legacyEqualizer ?: Equalizer(0, currentSessionId).also { legacyEqualizer = it }
            val numBands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            for (b in 0 until numBands) {
                val mappedIndex = ((b.toFloat() / numBands.coerceAtLeast(1)) * gainsDb.size)
                    .toInt().coerceIn(0, gainsDb.lastIndex)
                val levelMb = (gainsDb[mappedIndex] * 100f).toInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(b.toShort(), levelMb.toShort())
            }
            eq.enabled = currentConfig.eqEnabled

            val bb = legacyBassBoost ?: BassBoost(0, currentSessionId).also { legacyBassBoost = it }
            val strength = (currentConfig.bassBoostStrength * 1000f).toInt().coerceIn(0, 1000).toShort()
            bb.setStrength(strength)
            bb.enabled = currentConfig.bassBoostStrength > 0.01f
            _isActive = eq.enabled || bb.enabled
        }.onFailure {
            _isActive = false
        }
    }

    private fun releaseNativeEffects() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dynamicsProcessing?.release()
            }
            legacyEqualizer?.release()
            legacyBassBoost?.release()
        }
        dynamicsProcessing = null
        legacyEqualizer = null
        legacyBassBoost = null
    }

    companion object {
        val BAND_FREQUENCIES_HZ = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f,
        )
        val BAND_LABELS = listOf(
            "31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k",
        )
    }
}
