package com.aether.player.core.playerapi

import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceType
import javax.inject.Inject

/**
 * SPI #2: Pluggable data source contract for local storage, SAF, SMB, WebDAV, and cloud/media servers.
 */
interface MediaDataSourcePlugin {
    val sourceType: MediaSourceType
    val displayName: String

    fun canHandle(uri: String): Boolean

    suspend fun listDirectory(uri: String): List<BrowseEntry>

    suspend fun resolvePlayableUri(uri: String): String = uri
}

class MediaDataSourceRegistry @Inject constructor(
    private val plugins: Set<@JvmSuppressWildcards MediaDataSourcePlugin>,
) {
    fun allPlugins(): List<MediaDataSourcePlugin> = plugins.sortedBy { it.sourceType.ordinal }

    fun findPluginForUri(uri: String): MediaDataSourcePlugin? =
        plugins.firstOrNull { it.canHandle(uri) }
}
