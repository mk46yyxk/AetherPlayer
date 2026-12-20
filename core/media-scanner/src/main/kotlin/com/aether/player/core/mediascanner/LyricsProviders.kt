package com.aether.player.core.mediascanner

import android.content.Context
import android.net.Uri
import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.model.AudioTrack
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.playerapi.LyricsProvider
import com.kyant.taglib.TagLib
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SPI #5 Plugin (priority = 10): Reads sibling .lrc file next to the audio file with automatic UTF-8 / GB18030 detection.
 */
@Singleton
class LocalLrcFileLyricsProvider @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LyricsProvider {

    override val providerId: String = "local_lrc_file"
    override val priority: Int = 10

    override suspend fun loadLyrics(track: AudioTrack): LyricsDocument? = withContext(ioDispatcher) {
        if (track.filePath.isBlank()) return@withContext null
        val audioFile = File(track.filePath)
        val baseName = audioFile.nameWithoutExtension
        val parent = audioFile.parentFile ?: return@withContext null
        val candidates = listOf(
            File(parent, "$baseName.lrc"),
            File(parent, "$baseName.LRC"),
            File(parent, "${track.title}.lrc"),
        )
        val match = candidates.firstOrNull { it.exists() && it.isFile && it.canRead() }
            ?: return@withContext null

        runCatching {
            val doc = LrcLyricsParser.parseBytes(match.readBytes(), source = "本地 LRC (${match.name})")
            doc.takeIf { it.lines.isNotEmpty() }
        }.getOrNull()
    }
}

/**
 * SPI #5 Plugin (priority = 20): Reads embedded LYRICS / UNSYNCEDLYRICS / USLT tags via native TagLib.
 */
@Singleton
class EmbeddedTagLyricsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LyricsProvider {

    override val providerId: String = "embedded_taglib_lyrics"
    override val priority: Int = 20

    override suspend fun loadLyrics(track: AudioTrack): LyricsDocument? = withContext(ioDispatcher) {
        runCatching {
            val uri = Uri.parse(track.uri)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val meta = TagLib.getMetadata(pfd.detachFd(), readPictures = false) ?: return@use null
                val map = meta.propertyMap
                val raw = map["LYRICS"]?.firstOrNull()
                    ?: map["UNSYNCEDLYRICS"]?.firstOrNull()
                    ?: map["USLT"]?.firstOrNull()
                    ?: map["SYNCHRONIZEDLYRICS"]?.firstOrNull()
                    ?: return@use null
                val doc = LrcLyricsParser.parse(raw, source = "内嵌音频标签")
                doc.takeIf { it.lines.isNotEmpty() }
            }
        }.getOrNull()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class LyricsProvidersModule {

    @Binds
    @IntoSet
    abstract fun bindLocalLrcProvider(provider: LocalLrcFileLyricsProvider): LyricsProvider

    @Binds
    @IntoSet
    abstract fun bindEmbeddedLyricsProvider(provider: EmbeddedTagLyricsProvider): LyricsProvider
}
