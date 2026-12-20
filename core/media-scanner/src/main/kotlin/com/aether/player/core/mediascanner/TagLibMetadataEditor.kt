package com.aether.player.core.mediascanner

import android.content.Context
import android.net.Uri
import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.model.AudioTagEditRequest
import com.kyant.taglib.TagLib
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes updated audio metadata tags directly back to FLAC/MP3/M4A/WAV/OGG/OPUS files via native TagLib.
 */
@Singleton
class TagLibMetadataEditor @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun writeTags(uriString: String, edit: AudioTagEditRequest): Boolean = withContext(ioDispatcher) {
        runCatching {
            val uri = Uri.parse(uriString)
            val existingMap = context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                TagLib.getMetadata(pfd.detachFd(), readPictures = false)?.propertyMap
            } ?: emptyMap()

            val updated = HashMap<String, Array<String>>().apply {
                existingMap.forEach { (k, v) -> put(k, v) }
                put("TITLE", arrayOf(edit.title))
                put("ARTIST", arrayOf(edit.artist))
                put("ALBUM", arrayOf(edit.album))
                if (edit.genre.isNotBlank()) put("GENRE", arrayOf(edit.genre)) else remove("GENRE")
                if (edit.year > 0) put("DATE", arrayOf(edit.year.toString())) else remove("DATE")
                if (edit.trackNumber > 0) {
                    put("TRACKNUMBER", arrayOf(edit.trackNumber.toString()))
                } else {
                    remove("TRACKNUMBER")
                }
            }

            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                TagLib.savePropertyMap(pfd.detachFd(), updated)
            } ?: false
        }.getOrDefault(false)
    }
}
