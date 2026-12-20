package com.aether.player.core.mediascanner

import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.common.text.SubtitleTimeShifter
import com.aether.player.core.model.VideoItem
import com.aether.player.core.playerapi.SubtitleCandidate
import com.aether.player.core.playerapi.SubtitleProvider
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
 * SPI #6 Plugin (priority = 20): Automatically discovers sibling external subtitle files
 * (.srt / .ass / .ssa / .vtt / .sub) matching the video file name in the same directory.
 */
@Singleton
class LocalExternalSubtitleProvider @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SubtitleProvider {

    override val providerId: String = "local_external_subtitles"
    override val priority: Int = 20

    private val subtitleExtensions = setOf("srt", "ass", "ssa", "vtt", "sub", "ttml")

    override suspend fun findSubtitles(video: VideoItem): List<SubtitleCandidate> = withContext(ioDispatcher) {
        if (video.filePath.isBlank()) return@withContext emptyList()
        val videoFile = File(video.filePath)
        val parent = videoFile.parentFile ?: return@withContext emptyList()
        val baseName = videoFile.nameWithoutExtension
        val files = parent.listFiles() ?: return@withContext emptyList()

        files
            .filter { file ->
                file.isFile &&
                    file.canRead() &&
                    file.extension.lowercase() in subtitleExtensions &&
                    file.nameWithoutExtension.startsWith(baseName, ignoreCase = true)
            }
            .sortedBy { it.name.lowercase() }
            .map { subFile ->
                val langHint = subFile.nameWithoutExtension
                    .removePrefix(baseName)
                    .trim('.', '_', '-', ' ')
                SubtitleCandidate(
                    uri = subFile.toURI().toString(),
                    label = subFile.name,
                    language = langHint,
                    mimeType = SubtitleTimeShifter.guessMimeType(subFile.name),
                    sourceProviderId = providerId,
                    isEmbedded = false,
                )
            }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SubtitleProvidersModule {

    @Binds
    @IntoSet
    abstract fun bindLocalExternalSubtitleProvider(
        provider: LocalExternalSubtitleProvider,
    ): SubtitleProvider
}
