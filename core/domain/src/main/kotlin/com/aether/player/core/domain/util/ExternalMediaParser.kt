package com.aether.player.core.domain.util

import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia

object ExternalMediaParser {

    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "flv", "ts", "m2ts", "m4v", "3gp", "ogv", "rmvb", "wmv", "m3u8", "mpd",
    )

    private val audioExtensions = setOf(
        "flac", "alac", "wav", "aiff", "aif", "pcm", "mp3", "m4a", "aac", "ogg", "opus", "wma", "ape", "wv", "dsf", "dff", "amr",
    )

    fun parse(
        uri: String,
        mimeType: String? = null,
        displayName: String? = null,
    ): PlayableMedia.External {
        val resolvedTitle = displayName?.takeIf { it.isNotBlank() }
            ?: uri.substringAfterLast('/').substringBefore('?').ifBlank { "外部媒体" }
        val ext = resolvedTitle.substringAfterLast('.', "").lowercase()
            .ifBlank { uri.substringAfterLast('.', "").substringBefore('?').lowercase() }

        val type = when {
            mimeType?.startsWith("video/", ignoreCase = true) == true -> MediaType.VIDEO
            mimeType?.startsWith("audio/", ignoreCase = true) == true -> MediaType.AUDIO
            ext in videoExtensions -> MediaType.VIDEO
            ext in audioExtensions -> MediaType.AUDIO
            else -> MediaType.VIDEO
        }

        return PlayableMedia.External(
            id = "external:${uri.hashCode()}",
            uri = uri,
            title = resolvedTitle,
            mediaType = type,
            mimeType = mimeType,
        )
    }
}
