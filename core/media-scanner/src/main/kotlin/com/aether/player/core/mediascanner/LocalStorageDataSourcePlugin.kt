package com.aether.player.core.mediascanner

import android.webkit.MimeTypeMap
import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.model.MediaType
import com.aether.player.core.playerapi.MediaDataSourcePlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Built-in SPI #2 plugin for browsing local device folders.
 */
@Singleton
class LocalStorageDataSourcePlugin @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MediaDataSourcePlugin {

    override val sourceType: MediaSourceType = MediaSourceType.LOCAL_STORAGE
    override val displayName: String = "本地存储"

    override fun canHandle(uri: String): Boolean =
        uri.startsWith("file://") || uri.startsWith("/")

    override suspend fun listDirectory(uri: String): List<BrowseEntry> = withContext(ioDispatcher) {
        val path = uri.removePrefix("file://")
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()

        dir.listFiles()
            ?.filter { !it.name.startsWith(".") }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?.map { file ->
                val ext = file.extension.lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                val mediaType = when {
                    file.isDirectory -> null
                    mime?.startsWith("audio/") == true -> MediaType.AUDIO
                    mime?.startsWith("video/") == true -> MediaType.VIDEO
                    else -> null
                }
                BrowseEntry(
                    uri = file.toURI().toString(),
                    name = file.name,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    lastModifiedMs = file.lastModified(),
                    mediaType = mediaType,
                    mimeType = mime,
                )
            }.orEmpty()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MediaScannerBindingsModule {

    @Binds
    @IntoSet
    abstract fun bindLocalStoragePlugin(plugin: LocalStorageDataSourcePlugin): MediaDataSourcePlugin
}
