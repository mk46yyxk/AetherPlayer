package com.aether.player.core.common.text

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Decodes subtitle (.srt/.ass) and lyrics (.lrc) byte payloads without CJK mojibake.
 * Checks BOMs first, validates strict UTF-8, and falls back to GB18030 (superset of GBK).
 */
object TextCharsetDecoder {

    private val gb18030: Charset = Charset.forName("GB18030")

    fun detectCharset(bytes: ByteArray): Charset {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return Charsets.UTF_8
        }
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return Charsets.UTF_16LE
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return Charsets.UTF_16BE
        }
        if (isValidUtf8(bytes)) {
            return Charsets.UTF_8
        }
        return gb18030
    }

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val charset = detectCharset(bytes)
        val decoded = String(bytes, charset)
        return decoded.removePrefix("\uFEFF")
    }

    private fun isValidUtf8(bytes: ByteArray): Boolean =
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes))
            true
        } catch (_: Exception) {
            false
        }
}
