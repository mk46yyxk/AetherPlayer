package com.aether.player.core.playermpv

import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.playerapi.EnginePriority

/**
 * Pure Kotlin routing policy deciding when libmpv claims PREFERRED priority automatically
 * (long-tail lossless audio & legacy video containers) vs FALLBACK (user-selected MPV mode).
 */
object MpvFormatPolicy {

    private val preferredExtensions = setOf(
        // Audiophile long-tail lossless formats
        "dsf", "dff", "ape", "wv", "tak", "tta", "mpc", "mka",
        // Legacy & specialized video containers
        "rmvb", "rm", "wmv", "asf", "divx", "vob", "iso", "m2ts",
    )

    fun evaluatePriority(media: PlayableMedia): EnginePriority {
        val candidatePath = when (media) {
            is PlayableMedia.Audio -> media.track.filePath.ifBlank { media.uri }
            is PlayableMedia.Video -> media.item.filePath.ifBlank { media.uri }
            is PlayableMedia.External -> media.title.ifBlank { media.uri }
        }
        val ext = candidatePath.substringBefore('?').substringAfterLast('.', "").lowercase()
        val uriExt = media.uri.substringBefore('?').substringAfterLast('.', "").lowercase()

        return if (ext in preferredExtensions || uriExt in preferredExtensions) {
            EnginePriority.PREFERRED
        } else {
            EnginePriority.FALLBACK
        }
    }
}
