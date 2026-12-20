package com.aether.player.core.datasourcenetwork

import com.aether.player.core.model.BrowseEntry
import java.net.URI
import java.net.URLDecoder

/**
 * Pure Kotlin WebDAV PROPFIND (207 Multi-Status) XML response parser.
 * Tolerates arbitrary XML namespace prefixes (D:, d:, dav:, or default namespace).
 */
object WebDavXmlParser {

    private val responseBlockRegex = Regex(
        """<(?:[a-zA-Z0-9_-]+:)?response\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?response>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val hrefRegex = Regex(
        """<(?:[a-zA-Z0-9_-]+:)?href\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?href>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val displayNameRegex = Regex(
        """<(?:[a-zA-Z0-9_-]+:)?displayname\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?displayname>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val contentLengthRegex = Regex(
        """<(?:[a-zA-Z0-9_-]+:)?getcontentlength\b[^>]*>(\d+)</(?:[a-zA-Z0-9_-]+:)?getcontentlength>""",
        RegexOption.IGNORE_CASE,
    )

    private val contentTypeRegex = Regex(
        """<(?:[a-zA-Z0-9_-]+:)?getcontenttype\b[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?getcontenttype>""",
        RegexOption.IGNORE_CASE,
    )

    private val collectionRegex = Regex(
        """<(?:[a-zA-Z0-9_-]+:)?collection\b""",
        RegexOption.IGNORE_CASE,
    )

    fun parsePropfindResponse(
        baseDirectoryUrl: String,
        xmlBody: String,
    ): List<BrowseEntry> {
        val baseUri = runCatching { URI(baseDirectoryUrl) }.getOrNull() ?: return emptyList()
        val normalizedBasePath = (baseUri.rawPath ?: "/").trimEnd('/')

        val entries = mutableListOf<BrowseEntry>()
        for (match in responseBlockRegex.findAll(xmlBody)) {
            val block = match.groupValues[1]
            val rawHref = hrefRegex.find(block)?.groupValues?.getOrNull(1)?.trim() ?: continue
            val resolvedUri = runCatching { baseUri.resolve(rawHref) }.getOrNull() ?: continue
            val resolvedPath = (resolvedUri.rawPath ?: "/").trimEnd('/')

            // Skip self directory row returned by WebDAV Depth: 1
            if (resolvedPath == normalizedBasePath) continue

            val isDirectory = collectionRegex.containsMatchIn(block) || rawHref.endsWith("/")
            val rawDisplayName = displayNameRegex.find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val fallbackName = resolvedPath.substringAfterLast('/')
                .let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            val name = rawDisplayName.ifBlank { fallbackName }
            if (name.isBlank()) continue

            val sizeBytes = contentLengthRegex.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            val contentType = contentTypeRegex.find(block)?.groupValues?.getOrNull(1)?.trim()

            entries += BrowseEntry(
                uri = resolvedUri.toString(),
                name = name,
                isDirectory = isDirectory,
                sizeBytes = if (isDirectory) 0L else sizeBytes,
                mediaType = if (isDirectory) null else NetworkMediaClassifier.classify(name, contentType),
                mimeType = contentType,
            )
        }

        return entries.sortedWith(compareBy<BrowseEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }
}
