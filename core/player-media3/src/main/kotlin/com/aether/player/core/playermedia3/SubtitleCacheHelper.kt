package com.aether.player.core.playermedia3

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.common.text.SubtitleTimeShifter
import com.aether.player.core.model.ExternalSubtitleAttachment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Normalizes external subtitle files (GBK / GB18030 / UTF-16 / UTF-8) into cached UTF-8
 * and applies any user-requested +/-ms timestamp shift before feeding Media3 + NextLib libass.
 */
@Singleton
class SubtitleCacheHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun buildSubtitleConfiguration(
        attachment: ExternalSubtitleAttachment,
        offsetMs: Long,
        selectByDefault: Boolean = false,
    ): MediaItem.SubtitleConfiguration = withContext(ioDispatcher) {
        val mime = attachment.mimeType.ifBlank { SubtitleTimeShifter.guessMimeType(attachment.label.ifBlank { attachment.uri }) }
        val resolvedUri = runCatching {
            val sourceUri = Uri.parse(attachment.uri)
            val rawBytes = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                File(sourceUri.path.orEmpty()).readBytes()
            } else {
                context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            }
            if (rawBytes == null || rawBytes.isEmpty()) {
                sourceUri
            } else {
                val utf8Shifted = SubtitleTimeShifter.normalizeAndShift(
                    rawBytes = rawBytes,
                    mimeType = mime,
                    offsetMs = offsetMs,
                )
                val cacheDir = File(context.cacheDir, "aether_subtitles").apply { mkdirs() }
                val ext = when {
                    mime.contains("ssa", ignoreCase = true) -> "ass"
                    mime.contains("vtt", ignoreCase = true) -> "vtt"
                    else -> "srt"
                }
                val fileName = "sub_${attachment.uri.hashCode()}_${offsetMs}.$ext"
                val outFile = File(cacheDir, fileName)
                outFile.writeText(utf8Shifted, Charsets.UTF_8)
                Uri.fromFile(outFile)
            }
        }.getOrElse { Uri.parse(attachment.uri) }

        val flags = if (selectByDefault) C.SELECTION_FLAG_DEFAULT else 0
        MediaItem.SubtitleConfiguration.Builder(resolvedUri)
            .setMimeType(mime)
            .setLabel(attachment.label.ifBlank { "外挂字幕" })
            .setLanguage(attachment.language.ifBlank { null })
            .setSelectionFlags(flags)
            .build()
    }
}
