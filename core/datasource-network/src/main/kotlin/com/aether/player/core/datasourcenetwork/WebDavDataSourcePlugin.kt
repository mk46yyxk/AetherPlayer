package com.aether.player.core.datasourcenetwork

import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.playerapi.MediaDataSourcePlugin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SPI #2 Plugin: WebDAV & HTTP/HTTPS streaming data source plugin.
 * Lists directories via RFC 4918 PROPFIND (Depth: 1) and supports Basic Auth credentials.
 */
@Singleton
class WebDavDataSourcePlugin @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MediaDataSourcePlugin {

    override val sourceType: MediaSourceType = MediaSourceType.WEBDAV
    override val displayName: String = "WebDAV / HTTP"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    override fun canHandle(uri: String): Boolean =
        uri.startsWith("webdav://", ignoreCase = true) ||
            uri.startsWith("webdavs://", ignoreCase = true) ||
            uri.startsWith("http://", ignoreCase = true) ||
            uri.startsWith("https://", ignoreCase = true)

    override suspend fun listDirectory(uri: String): List<BrowseEntry> = withContext(ioDispatcher) {
        val httpUrl = normalizeToHttp(uri)
        val parsed = runCatching { URI(httpUrl) }.getOrNull() ?: return@withContext emptyList()
        val authHeader = extractBasicAuth(parsed)
        val cleanUrl = stripUserInfo(parsed)

        val propfindBody = """
            <?xml version="1.0" encoding="utf-8" ?>
            <D:propfind xmlns:D="DAV:">
              <D:prop>
                <D:displayname/>
                <D:getcontentlength/>
                <D:getcontenttype/>
                <D:resourcetype/>
              </D:prop>
            </D:propfind>
        """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

        val reqBuilder = Request.Builder()
            .url(cleanUrl)
            .method("PROPFIND", propfindBody)
            .header("Depth", "1")
        if (authHeader != null) {
            reqBuilder.header("Authorization", authHeader)
        }

        runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 207) return@use emptyList()
                val xml = resp.body?.string().orEmpty()
                val rawEntries = WebDavXmlParser.parsePropfindResponse(cleanUrl, xml)
                val userInfo = parsed.rawUserInfo
                if (userInfo.isNullOrBlank()) {
                    rawEntries
                } else {
                    rawEntries.map { entry ->
                        entry.copy(uri = injectUserInfo(entry.uri, userInfo))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    override suspend fun resolvePlayableUri(uri: String): String = normalizeToHttp(uri)

    private fun normalizeToHttp(uri: String): String = when {
        uri.startsWith("webdavs://", ignoreCase = true) -> "https://" + uri.substring("webdavs://".length)
        uri.startsWith("webdav://", ignoreCase = true) -> "http://" + uri.substring("webdav://".length)
        else -> uri
    }

    private fun extractBasicAuth(uri: URI): String? {
        val info = uri.userInfo ?: return null
        val parts = info.split(":", limit = 2)
        return Credentials.basic(parts[0], parts.getOrElse(1) { "" })
    }

    private fun stripUserInfo(uri: URI): String = URI(
        uri.scheme,
        null,
        uri.host,
        uri.port,
        uri.rawPath,
        uri.rawQuery,
        uri.rawFragment,
    ).toString()

    private fun injectUserInfo(targetUrl: String, rawUserInfo: String): String = runCatching {
        val u = URI(targetUrl)
        val port = if (u.port > 0) ":${u.port}" else ""
        "${u.scheme}://$rawUserInfo@${u.host}$port${u.rawPath ?: ""}"
    }.getOrDefault(targetUrl)
}
