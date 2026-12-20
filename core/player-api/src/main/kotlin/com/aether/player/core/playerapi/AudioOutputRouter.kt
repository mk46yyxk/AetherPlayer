package com.aether.player.core.playerapi

import com.aether.player.core.model.AudioOutputMode
import kotlinx.coroutines.flow.Flow

data class AudioOutputDeviceInfo(
    val id: Int,
    val name: String,
    val isUsbDac: Boolean,
    val supportsBitPerfect: Boolean,
    val supportedSampleRatesHz: List<Int> = emptyList(),
)

data class AudioOutputState(
    val activeDevice: AudioOutputDeviceInfo? = null,
    val activeMode: AudioOutputMode = AudioOutputMode.STANDARD,
    val negotiatedSampleRateHz: Int = 0,
    val negotiatedBitDepth: Int = 0,
)

/**
 * SPI #3: Audio output negotiation contract (Standard / 32-bit Float / Android 14+ Bit-Perfect USB / custom USB DAC).
 */
interface AudioOutputRouter {
    fun observeOutputState(): Flow<AudioOutputState>

    suspend fun negotiateOutput(
        sampleRateHz: Int,
        bitDepth: Int,
        channels: Int,
        pureDirect: Boolean,
        preferBitPerfectUsb: Boolean,
    ): AudioOutputState

    suspend fun clearPreferredOutput()
}
