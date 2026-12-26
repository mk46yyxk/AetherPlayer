package com.aether.player.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM,
}

@Serializable
data class EqualizerPreset(
    val id: Long = 0L,
    val name: String,
    val bandGainsDb: List<Float>,
    val preampDb: Float = 0f,
    val isBuiltIn: Boolean = false,
)

@Serializable
data class AudioDspConfig(
    val pureDirectEnabled: Boolean = false,
    val eqEnabled: Boolean = false,
    val activePresetId: Long? = null,
    val customBandGainsDb: List<Float> = emptyList(),
    val customPreampDb: Float = 0f,
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val bassBoostStrength: Float = 0f,
    val channelBalance: Float = 0f,
    val monoDownmix: Boolean = false,
    val skipSilence: Boolean = false,
    val crossfadeMs: Int = 0,
)

@Serializable
data class LyricsWord(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String,
)

@Serializable
data class LyricsLine(
    val startTimeMs: Long,
    val endTimeMs: Long? = null,
    val text: String,
    val translation: String? = null,
    val words: List<LyricsWord> = emptyList(),
)

@Serializable
data class LyricsDocument(
    val lines: List<LyricsLine>,
    val source: String,
    val offsetMs: Long = 0L,
    val isSynced: Boolean = true,
) {
    // Providers supply lines in timestamp order. Use the same offset in both directions.
    fun activeLineIndex(positionMs: Long, userOffsetMs: Long = 0L): Int {
        if (!isSynced || lines.isEmpty()) return -1
        val adjustedPos = positionMs + offsetMs + userOffsetMs
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startTimeMs <= adjustedPos) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun seekPositionMs(line: LyricsLine, userOffsetMs: Long = 0L): Long =
        (line.startTimeMs - offsetMs - userOffsetMs).coerceAtLeast(0L)
}

@Serializable
data class SubtitleStyle(
    val fontSizeSp: Float = 18f,
    val textColorArgb: Long = 0xFFFFFFFF,
    val strokeColorArgb: Long = 0xCC000000,
    val backgroundColorArgb: Long = 0x44000000,
    val bottomPaddingFraction: Float = 0.08f,
    val bold: Boolean = false,
)

@Serializable
data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val stopAtEndOfTrack: Boolean = false,
)

@Serializable
data class AudioTagEditRequest(
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
)

@Serializable
enum class MusicSortOption(val label: String) {
    TITLE("按歌名"),
    DATE_ADDED("按添加时间"),
    QUALITY("按音质 / 采样率"),
    DURATION("按时长"),
}

@Serializable
data class MusicGroupSummary(
    val key: String,
    val title: String,
    val subtitle: String,
    val trackCount: Int,
    val representativeAlbumId: Long? = null,
    val totalDurationMs: Long = 0L,
)
