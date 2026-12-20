package com.aether.player.core.common.text

import java.util.Locale

/**
 * Pure Kotlin subtitle charset normalizer & timestamp shifter for SRT, WebVTT, and ASS/SSA.
 * Ensures CJK (GBK / GB18030 / Big5 / UTF-16) external subtitles decode cleanly into UTF-8
 * and supports exact +/-ms subtitle sync adjustments without ever producing negative times.
 */
object SubtitleTimeShifter {

    private val srtRangeRegex = Regex(
        """(\d{2}):(\d{2}):(\d{2}),(\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2}),(\d{3})""",
    )

    private val vttRangeRegex = Regex(
        """(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(?:(\d{2}):)?(\d{2}):(\d{2})\.(\d{3})""",
    )

    private val assDialogueRegex = Regex(
        """^(Dialogue:\s*[^,]+,)(\d+):(\d{2}):(\d{2})\.(\d{2}),(\d+):(\d{2}):(\d{2})\.(\d{2})(,.*)$""",
        setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE),
    )

    fun guessMimeType(fileNameOrUri: String): String {
        val ext = fileNameOrUri.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "ass", "ssa" -> "text/x-ssa"
            "vtt" -> "text/vtt"
            "ttml", "xml" -> "application/ttml+xml"
            "srt", "sub" -> "application/x-subrip"
            else -> "application/x-subrip"
        }
    }

    fun normalizeAndShift(
        rawBytes: ByteArray,
        mimeType: String,
        offsetMs: Long = 0L,
    ): String {
        val utf8Text = TextCharsetDecoder.decode(rawBytes)
        return shiftText(utf8Text, mimeType, offsetMs)
    }

    fun shiftText(
        content: String,
        mimeType: String,
        offsetMs: Long,
    ): String {
        if (offsetMs == 0L) return content
        return when {
            mimeType.contains("ssa", ignoreCase = true) || content.contains("[Events]", ignoreCase = true) -> {
                assDialogueRegex.replace(content) { m ->
                    val prefix = m.groupValues[1]
                    val startMs = assToMs(m.groupValues[2], m.groupValues[3], m.groupValues[4], m.groupValues[5])
                    val endMs = assToMs(m.groupValues[6], m.groupValues[7], m.groupValues[8], m.groupValues[9])
                    val suffix = m.groupValues[10]
                    val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
                    val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart)
                    "$prefix${msToAss(shiftedStart)},${msToAss(shiftedEnd)}$suffix"
                }
            }

            mimeType.contains("vtt", ignoreCase = true) || content.trimStart().startsWith("WEBVTT") -> {
                vttRangeRegex.replace(content) { m ->
                    val h1 = m.groupValues[1].ifBlank { "0" }
                    val h2 = m.groupValues[5].ifBlank { "0" }
                    val startMs = hmsToMs(h1, m.groupValues[2], m.groupValues[3], m.groupValues[4])
                    val endMs = hmsToMs(h2, m.groupValues[6], m.groupValues[7], m.groupValues[8])
                    val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
                    val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart)
                    "${msToVtt(shiftedStart)} --> ${msToVtt(shiftedEnd)}"
                }
            }

            else -> {
                srtRangeRegex.replace(content) { m ->
                    val startMs = hmsToMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
                    val endMs = hmsToMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
                    val shiftedStart = (startMs + offsetMs).coerceAtLeast(0L)
                    val shiftedEnd = (endMs + offsetMs).coerceAtLeast(shiftedStart)
                    "${msToSrt(shiftedStart)} --> ${msToSrt(shiftedEnd)}"
                }
            }
        }
    }

    private fun hmsToMs(h: String, m: String, s: String, ms: String): Long =
        ((h.toLong() * 3600L) + (m.toLong() * 60L) + s.toLong()) * 1000L + ms.toLong()

    private fun assToMs(h: String, m: String, s: String, cs: String): Long =
        ((h.toLong() * 3600L) + (m.toLong() * 60L) + s.toLong()) * 1000L + (cs.toLong() * 10L)

    private fun msToSrt(totalMs: Long): String {
        val ms = totalMs % 1000L
        val totalSec = totalMs / 1000L
        val sec = totalSec % 60L
        val min = (totalSec / 60L) % 60L
        val hr = totalSec / 3600L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hr, min, sec, ms)
    }

    private fun msToVtt(totalMs: Long): String {
        val ms = totalMs % 1000L
        val totalSec = totalMs / 1000L
        val sec = totalSec % 60L
        val min = (totalSec / 60L) % 60L
        val hr = totalSec / 3600L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hr, min, sec, ms)
    }

    private fun msToAss(totalMs: Long): String {
        val cs = (totalMs % 1000L) / 10L
        val totalSec = totalMs / 1000L
        val sec = totalSec % 60L
        val min = (totalSec / 60L) % 60L
        val hr = totalSec / 3600L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", hr, min, sec, cs)
    }
}
