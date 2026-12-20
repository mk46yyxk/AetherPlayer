package com.aether.player.core.datasourcenetwork

import com.aether.player.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkPluginsParserTest {

    @Test
    fun `WebDavXmlParser extracts folders and media files skipping self directory`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/dav/Music/</D:href>
                <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/Music/HiRes/</D:href>
                <D:propstat><D:prop><D:displayname>HiRes</D:displayname><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/Music/%E6%97%A0%E6%8D%9F.flac</D:href>
                <D:propstat><D:prop><D:getcontentlength>48123456</D:getcontentlength><D:getcontenttype>audio/flac</D:getcontenttype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/Music/demo_4k.mkv</D:href>
                <D:propstat><D:prop><D:getcontentlength>1048576000</D:getcontentlength></D:prop></D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val entries = WebDavXmlParser.parsePropfindResponse("https://nas.local/dav/Music/", xml)
        assertEquals(3, entries.size)

        // Folders sort first
        assertTrue(entries[0].isDirectory)
        assertEquals("HiRes", entries[0].name)

        // Media files decoded & classified accurately
        val mkv = entries.first { it.name == "demo_4k.mkv" }
        assertFalse(mkv.isDirectory)
        assertEquals(MediaType.VIDEO, mkv.mediaType)
        assertEquals(1048576000L, mkv.sizeBytes)

        val flac = entries.first { it.name == "无损.flac" }
        assertEquals(MediaType.AUDIO, flac.mediaType)
        assertEquals("https://nas.local/dav/Music/%E6%97%A0%E6%8D%9F.flac", flac.uri)
    }

    @Test
    fun `SmbUriParser parses authenticated LAN SMB URIs and builds child paths`() {
        val parsed = SmbUriParser.parse("smb://WORKGROUP;alice:secret@192.168.1.88:445/Media/Movies/4K")
        assertNotNull(parsed)
        assertEquals("192.168.1.88", parsed!!.host)
        assertEquals(445, parsed.port)
        assertEquals("Media", parsed.shareName)
        assertEquals("Movies/4K", parsed.relativePath)
        assertEquals("alice", parsed.username)
        assertEquals("secret", parsed.password)
        assertEquals("WORKGROUP", parsed.domain)

        val child = parsed.childUri("Dune.mkv", isDir = false)
        assertEquals("smb://alice:secret@192.168.1.88/Media/Movies/4K/Dune.mkv", child)
    }
}
