package com.aether.player.core.datasourcenetwork

import com.aether.player.core.model.MediaType

object NetworkMediaClassifier {

    private val audioExtensions = setOf(
        "flac", "alac", "wav", "aiff", "aif", "pcm", "mp3", "m4a", "aac",
        "ogg", "opus", "wma", "ape", "wv", "dsf", "dff", "tak", "mka",
    )

    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "flv", "ts", "m2ts", "m4v",
        "3gp", "ogv", "rmvb", "rm", "wmv", "asf", "vob", "iso", "m3u8", "mpd",
    )

    fun classify(fileName: String, contentType: String? = null): MediaType? {
        if (contentType?.startsWith("audio/", ignoreCase = true) == true) return MediaType.AUDIO
        if (contentType?.startsWith("video/", ignoreCase = true) == true) return MediaType.VIDEO
        val ext = fileName.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (ext) {
            in audioExtensions -> MediaType.AUDIO
            in videoExtensions -> MediaType.VIDEO
            else -> null
        }
    }
}
