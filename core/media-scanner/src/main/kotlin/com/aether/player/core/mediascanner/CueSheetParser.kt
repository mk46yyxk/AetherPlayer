package com.aether.player.core.mediascanner

import com.aether.player.core.common.text.TextCharsetDecoder

data class CueTrackEntry(
    val trackNumber: Int,
    val title: String,
    val performer: String,
    val albumTitle: String,
    val albumPerformer: String,
    val genre: String,
    val year: Int,
    val audioFileName: String,
    val startMs: Long,
    val endMs: Long?,
)

/**
 * Pure Kotlin CUE sheet parser supporting single-file lossless images (.flac/.wav/.ape + .cue).
 * Frame timestamps use Red Book CD 75 frames/second precision.
 */
object CueSheetParser {

    private val fileRegex = Regex("""FILE\s+"([^"]+)"\s+\S+""", RegexOption.IGNORE_CASE)
    private val index01Regex = Regex("""INDEX\s+01\s+(\d+):(\d+):(\d+)""", RegexOption.IGNORE_CASE)
    private val trackRegex = Regex("""TRACK\s+(\d+)\s+AUDIO""", RegexOption.IGNORE_CASE)

    fun parseBytes(bytes: ByteArray, totalImageDurationMs: Long? = null): List<CueTrackEntry> =
        parse(TextCharsetDecoder.decode(bytes), totalImageDurationMs)

    fun parse(content: String, totalImageDurationMs: Long? = null): List<CueTrackEntry> {
        var albumTitle = ""
        var albumPerformer = ""
        var genre = ""
        var year = 0
        var currentFile = ""

        data class RawTrack(
            val number: Int,
            var title: String = "",
            var performer: String = "",
            var fileName: String = "",
            var startMs: Long? = null,
        )

        val rawTracks = mutableListOf<RawTrack>()
        var currentTrack: RawTrack? = null

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("REM GENRE", ignoreCase = true) -> {
                    genre = extractCueValue(line.substring("REM GENRE".length))
                }
                line.startsWith("REM DATE", ignoreCase = true) -> {
                    year = extractCueValue(line.substring("REM DATE".length)).take(4).toIntOrNull() ?: year
                }
                line.startsWith("FILE ", ignoreCase = true) -> {
                    fileRegex.find(line)?.groupValues?.getOrNull(1)?.let { currentFile = it }
                }
                line.startsWith("TRACK ", ignoreCase = true) -> {
                    val num = trackRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (num != null) {
                        val t = RawTrack(number = num, fileName = currentFile)
                        rawTracks += t
                        currentTrack = t
                    }
                }
                line.startsWith("TITLE ", ignoreCase = true) -> {
                    val value = extractCueValue(line.substring("TITLE".length))
                    if (currentTrack == null) albumTitle = value else currentTrack!!.title = value
                }
                line.startsWith("PERFORMER ", ignoreCase = true) -> {
                    val value = extractCueValue(line.substring("PERFORMER".length))
                    if (currentTrack == null) albumPerformer = value else currentTrack!!.performer = value
                }
                line.startsWith("INDEX 01", ignoreCase = true) -> {
                    val match = index01Regex.find(line)
                    if (match != null && currentTrack != null) {
                        val min = match.groupValues[1].toLongOrNull() ?: 0L
                        val sec = match.groupValues[2].toLongOrNull() ?: 0L
                        val frames = match.groupValues[3].toLongOrNull() ?: 0L
                        currentTrack!!.startMs = (min * 60L + sec) * 1000L + (frames * 1000L / 75L)
                    }
                }
            }
        }

        val valid = rawTracks.filter { it.startMs != null }
        return valid.mapIndexed { idx, track ->
            val start = track.startMs!!
            val nextTrack = valid.getOrNull(idx + 1)
            val end = if (nextTrack != null && nextTrack.fileName == track.fileName) {
                nextTrack.startMs
            } else {
                totalImageDurationMs?.takeIf { it > start }
            }
            CueTrackEntry(
                trackNumber = track.number,
                title = track.title.ifBlank { "Track ${track.number}" },
                performer = track.performer.ifBlank { albumPerformer },
                albumTitle = albumTitle,
                albumPerformer = albumPerformer,
                genre = genre,
                year = year,
                audioFileName = track.fileName,
                startMs = start,
                endMs = end,
            )
        }
    }

    private fun extractCueValue(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
    }
}
