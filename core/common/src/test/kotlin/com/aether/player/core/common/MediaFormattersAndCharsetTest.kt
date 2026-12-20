package com.aether.player.core.common

import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.common.text.TextCharsetDecoder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.Charset

class MediaFormattersAndCharsetTest {

    @Test
    fun `formatDuration renders minutes and hours cleanly`() {
        assertEquals("00:00", MediaFormatters.formatDuration(0L))
        assertEquals("04:05", MediaFormatters.formatDuration(245_000L))
        assertEquals("1:02:03", MediaFormatters.formatDuration(3_723_000L))
    }

    @Test
    fun `formatSampleRate and formatFileSize output readable strings`() {
        assertEquals("44.1 kHz", MediaFormatters.formatSampleRate(44100))
        assertEquals("192 kHz", MediaFormatters.formatSampleRate(192000))
        assertEquals("1.50 MB", MediaFormatters.formatFileSize(1_572_864L))
    }

    @Test
    fun `TextCharsetDecoder decodes UTF-8 BOM and GBK Chinese text without mojibake`() {
        val sample = "[00:12.34]无损音乐测试歌词"
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            sample.toByteArray(Charsets.UTF_8)
        assertEquals(sample, TextCharsetDecoder.decode(utf8BomBytes))

        val gbkBytes = sample.toByteArray(Charset.forName("GB18030"))
        assertEquals(sample, TextCharsetDecoder.decode(gbkBytes))
    }
}
