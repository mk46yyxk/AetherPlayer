package com.aether.player.core.playerapi

import com.aether.player.core.model.VideoItem
import javax.inject.Inject

data class SubtitleCandidate(
    val uri: String,
    val label: String,
    val language: String = "",
    val mimeType: String = "",
    val sourceProviderId: String,
    val isEmbedded: Boolean = false,
)

/**
 * SPI #6: Pluggable subtitle discovery contract (Embedded -> Sibling local files -> Online subtitle plugins).
 */
interface SubtitleProvider {
    val providerId: String
    val priority: Int

    suspend fun findSubtitles(video: VideoItem): List<SubtitleCandidate>
}

class SubtitleAggregator @Inject constructor(
    private val providers: Set<@JvmSuppressWildcards SubtitleProvider>,
) {
    suspend fun discoverAll(video: VideoItem): List<SubtitleCandidate> =
        providers
            .sortedBy { it.priority }
            .flatMap { it.findSubtitles(video) }
            .distinctBy { it.uri }
}
