package com.aether.player.core.mediascanner

import com.aether.player.core.common.text.TextCharsetDecoder
import com.aether.player.core.model.LyricsDocument
import com.aether.player.core.model.LyricsLine
import com.aether.player.core.model.LyricsWord

/**
 * Parses standard synced LRC, multi-timestamp LRC, bilingual lyrics (duplicate timestamp lines),
 * [offset:ms] tags, enhanced word-level timestamps (<mm:ss.xx>), and plain unsynced lyrics.
 */
object LrcLyricsParser {

    private val timeTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val wordTagRegex = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")
    private val offsetRegex = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    fun parseBytes(bytes: ByteArray, source: String): LyricsDocument =
        parse(TextCharsetDecoder.decode(bytes), source)

    fun parse(rawText: String, source: String): LyricsDocument {
        if (rawText.isBlank()) {
            return LyricsDocument(lines = emptyList(), source = source, isSynced = false)
        }

        var globalOffsetMs = 0L
        val timedEntries = mutableListOf<Pair<Long, LyricsLine>>()

        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            offsetRegex.find(trimmed)?.let { match ->
                globalOffsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            val matches = timeTagRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val bodyRaw = trimmed.replace(timeTagRegex, "").trim()
            if (bodyRaw.isEmpty()) return@forEach

            val parsedWords = parseEnhancedWords(bodyRaw)
            val cleanText = if (parsedWords.isNotEmpty()) {
                parsedWords.joinToString("") { it.text }.trim()
            } else {
                bodyRaw
            }

            for (m in matches) {
                val ts = parseTimestampMs(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                timedEntries += ts to LyricsLine(
                    startTimeMs = ts,
                    text = cleanText,
                    words = parsedWords,
                )
            }
        }

        if (timedEntries.isEmpty()) {
            val plainLines = rawText.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("[") }
                .mapIndexed { idx, text -> LyricsLine(startTimeMs = idx * 1000L, text = text) }
                .toList()
            return LyricsDocument(lines = plainLines, source = source, isSynced = false)
        }

        // Merge consecutive entries sharing the exact same timestamp into bilingual (text + translation)
        val sorted = timedEntries.sortedBy { it.first }
        val merged = mutableListOf<LyricsLine>()
        for ((ts, entry) in sorted) {
            val last = merged.lastOrNull()
            if (last != null && last.startTimeMs == ts && last.translation == null && last.text != entry.text) {
                merged[merged.lastIndex] = last.copy(translation = entry.text)
            } else {
                merged += entry
            }
        }

        // Populate endTimeMs from following line
        val finalized = merged.mapIndexed { idx, line ->
            val nextStart = merged.getOrNull(idx + 1)?.startTimeMs
            line.copy(endTimeMs = nextStart)
        }

        return LyricsDocument(
            lines = finalized,
            source = source,
            offsetMs = globalOffsetMs,
            isSynced = true,
        )
    }

    fun findActiveLineIndex(document: LyricsDocument, positionMs: Long): Int {
        if (!document.isSynced || document.lines.isEmpty()) return -1
        val adjustedPos = positionMs + document.offsetMs
        var low = 0
        var high = document.lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (document.lines[mid].startTimeMs <= adjustedPos) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    private fun parseEnhancedWords(body: String): List<LyricsWord> {
        val matches = wordTagRegex.findAll(body).toList()
        if (matches.isEmpty()) return emptyList()
        val starts = matches.map { m ->
            parseTimestampMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) to m.groupValues[4]
        }
        return starts.mapIndexed { idx, (start, wordText) ->
            val end = starts.getOrNull(idx + 1)?.first ?: (start + 400L)
            LyricsWord(startTimeMs = start, endTimeMs = end, text = wordText)
        }
    }

    private fun parseTimestampMs(minStr: String, secStr: String, fracStr: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val ms = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return (min * 60L + sec) * 1000L + ms
    }
}
