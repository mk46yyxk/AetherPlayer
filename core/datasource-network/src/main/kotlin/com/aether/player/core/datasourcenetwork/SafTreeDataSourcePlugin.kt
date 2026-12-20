package com.aether.player.core.datasourcenetwork

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.playerapi.MediaDataSourcePlugin
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SPI #2 Plugin: Android Storage Access Framework (SAF) directory tree browser
 * for SD cards, external USB drives, and scoped directories.
 */
@Singleton
class SafTreeDataSourcePlugin @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MediaDataSourcePlugin {

    override val sourceType: MediaSourceType = MediaSourceType.SAF_TREE
    override val displayName: String = "外置目录 (SAF)"

    override fun canHandle(uri: String): Boolean = uri.startsWith("content://", ignoreCase = true)

    override suspend fun listDirectory(uri: String): List<BrowseEntry> = withContext(ioDispatcher) {
        runCatching {
            val parsed = Uri.parse(uri)
            val root = DocumentFile.fromTreeUri(context, parsed)
                ?: DocumentFile.fromSingleUri(context, parsed)
                ?: return@runCatching emptyList()

            root.listFiles()
                .filter { !it.name.orEmpty().startsWith(".") }
                .map { doc ->
                    val name = doc.name.orEmpty().ifBlank { "未命名" }
                    val isDir = doc.isDirectory
                    BrowseEntry(
                        uri = doc.uri.toString(),
                        name = name,
                        isDirectory = isDir,
                        sizeBytes = if (isDir) 0L else doc.length(),
                        lastModifiedMs = doc.lastModified(),
                        mediaType = if (isDir) null else NetworkMediaClassifier.classify(name, doc.type),
                        mimeType = doc.type,
                    )
                }
                .sortedWith(compareBy<BrowseEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
        }.getOrDefault(emptyList())
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkDataSourceModule {

    @Binds
    @IntoSet
    abstract fun bindWebDavPlugin(plugin: WebDavDataSourcePlugin): MediaDataSourcePlugin

    @Binds
    @IntoSet
    abstract fun bindSmbPlugin(plugin: SmbDataSourcePlugin): MediaDataSourcePlugin

    @Binds
    @IntoSet
    abstract fun bindSafTreePlugin(plugin: SafTreeDataSourcePlugin): MediaDataSourcePlugin
}
