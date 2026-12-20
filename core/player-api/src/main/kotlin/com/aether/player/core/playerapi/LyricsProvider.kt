package com.aether.player.core.playerapi

import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.LyricsDocument
import javax.inject.Inject

/**
 * SPI #5: Chain-of-responsibility lyrics provider (Local .lrc -> Embedded Tag -> Online plugins).
 * Lower [priority] value runs earlier.
 */
interface LyricsProvider {
    val providerId: String
    val priority: Int

    suspend fun loadLyrics(track: AudioTrack): LyricsDocument?
}

class LyricsResolver @Inject constructor(
    private val providers: Set<@JvmSuppressWildcards LyricsProvider>,
) {
    suspend fun resolve(track: AudioTrack): LyricsDocument? {
        val ordered = providers.sortedBy { it.priority }
        for (provider in ordered) {
            val result = provider.loadLyrics(track)
            if (result != null && result.lines.isNotEmpty()) {
                return result
            }
        }
        return null
    }
}
