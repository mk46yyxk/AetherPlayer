package com.aether.player.core.domain.util

import com.aether.player.core.model.AudioTrack

/**
 * Pure Kotlin M3U / M3U8 playlist encoder & decoder for cross-player playlist portability.
 */
object M3uPlaylistCodec {

    fun encode(tracks: List<AudioTrack>): String = buildString {
        appendLine("#EXTM3U")
        tracks.forEach { track ->
            val durationSec = (track.durationMs / 1000L).coerceAtLeast(-1L)
            val display = if (track.artist.isNotBlank()) {
                "${track.artist} - ${track.title}"
            } else {
                track.title
            }
            appendLine("#EXTINF:$durationSec,$display")
            appendLine(track.filePath.ifBlank { track.uri })
        }
    }

    fun decodePaths(content: String): List<String> = content
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .toList()
}
