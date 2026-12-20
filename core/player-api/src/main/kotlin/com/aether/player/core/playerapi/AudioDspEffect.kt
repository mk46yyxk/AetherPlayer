package com.aether.player.core.playerapi

import com.aether.player.core.model.AudioDspConfig

/**
 * SPI #4: Pluggable audio DSP stage (EQ, ReplayGain, BassBoost, Channel Balance, Mono, Crossfade).
 * Automatically bypassed when Pure Direct mode is active.
 */
interface AudioDspEffect {
    val effectId: String
    val displayName: String
    val priority: Int
    val isActive: Boolean

    fun attachToAudioSession(audioSessionId: Int)
    fun applyConfig(config: AudioDspConfig)
    fun bypass()
    fun release()
}
