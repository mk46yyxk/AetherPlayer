package com.aether.player.core.datasourcenetwork

import com.aether.player.core.common.dispatchers.IoDispatcher
import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.playerapi.MediaDataSourcePlugin
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local loopback HTTP/1.1 Range proxy bridging SMB2/SMB3 NAS shares to Media3 & libmpv
 * with full HTTP 206 Partial Content seeking for 4K MKV & Hi-Res FLAC playback.
 */
@Singleton
class LocalSmbStreamProxy @Inject constructor() {

    private val registeredTargets = ConcurrentHashMap<String, ParsedSmbTarget>()
    private val workerPool by lazy { Executors.newCachedThreadPool() }
    private val smbClient: SMBClient by lazy { SMBClient() }

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Synchronized
    private fun ensureStarted(): Int {
        serverSocket?.let { if (!it.isClosed) return it.localPort }
        val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        workerPool.execute {
            while (!socket.isClosed) {
                runCatching {
                    val client = socket.accept()
                    workerPool.execute { handleHttpClient(client) }
                }
            }
        }
        return socket.localPort
    }

    fun registerStream(target: ParsedSmbTarget): String {
        val port = ensureStarted()
        val token = UUID.randomUUID().toString()
        registeredTargets[token] = target
        val fileName = URLEncoder.encode(
            target.relativePath.substringAfterLast('/').ifBlank { "stream" },
            "UTF-8",
        )
        return "http://127.0.0.1:$port/smb/$token/$fileName"
    }

    private fun handleHttpClient(clientSocket: Socket) {
        clientSocket.use { socket ->
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1]

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }

            val segments = path.trimStart('/').split('/')
            val token = if (segments.size >= 2 && segments[0] == "smb") segments[1] else null
            val target = token?.let { registeredTargets[it] }
            val out = socket.getOutputStream()

            if (target == null) {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray())
                out.flush()
                return
            }

            runCatching {
                smbClient.connect(target.host, target.port).use { connection ->
                    val auth = if (target.username.isBlank()) {
                        AuthenticationContext.anonymous()
                    } else {
                        AuthenticationContext(target.username, target.password.toCharArray(), target.domain)
                    }
                    connection.authenticate(auth).use { session ->
                        (session.connectShare(target.shareName) as DiskShare).use { share ->
                            val smbPath = target.relativePath.replace('/', '\\')
                            share.openFile(
                                smbPath,
                                EnumSet.of(AccessMask.GENERIC_READ),
                                null,
                                SMB2ShareAccess.ALL,
                                SMB2CreateDisposition.FILE_OPEN,
                                null,
                            ).use { file ->
                                val totalLen = file.fileInformation.standardInformation.endOfFile
                                val (start, end, isPartial) = parseRange(rangeHeader, totalLen)
                                val contentLen = (end - start + 1L).coerceAtLeast(0L)

                                val status = if (isPartial) "206 Partial Content" else "200 OK"
                                val headers = buildString {
                                    append("HTTP/1.1 $status\r\n")
                                    append("Accept-Ranges: bytes\r\n")
                                    append("Content-Type: application/octet-stream\r\n")
                                    append("Content-Length: $contentLen\r\n")
                                    if (isPartial) {
                                        append("Content-Range: bytes $start-$end/$totalLen\r\n")
                                    }
                                    append("Connection: close\r\n\r\n")
                                }
                                out.write(headers.toByteArray(Charsets.US_ASCII))
                                out.flush()

                                if (method == "HEAD") return@use

                                val buf = ByteArray(64 * 1024)
                                var offset = start
                                var remaining = contentLen
                                while (remaining > 0L) {
                                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                    val read = file.read(buf, offset, 0, toRead)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    offset += read
                                    remaining -= read
                                }
                                out.flush()
                            }
                        }
                    }
                }
            }.onFailure {
                runCatching {
                    out.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n".toByteArray())
                    out.flush()
                }
            }
        }
    }

    private fun parseRange(rangeHeader: String?, totalLength: Long): Triple<Long, Long, Boolean> {
        if (rangeHeader.isNullOrBlank() || !rangeHeader.startsWith("bytes=", ignoreCase = true)) {
            return Triple(0L, (totalLength - 1L).coerceAtLeast(0L), false)
        }
        val spec = rangeHeader.substringAfter('=').substringBefore(',').trim()
        val bounds = spec.split('-', limit = 2)
        val start = bounds[0].toLongOrNull()?.coerceIn(0L, (totalLength - 1L).coerceAtLeast(0L)) ?: 0L
        val end = bounds.getOrNull(1)?.toLongOrNull()
            ?.coerceIn(start, (totalLength - 1L).coerceAtLeast(start))
            ?: (totalLength - 1L).coerceAtLeast(start)
        return Triple(start, end, true)
    }
}

/**
 * SPI #2 Plugin: SMB2/SMB3 LAN NAS browsing & streaming via SMBJ + LocalSmbStreamProxy.
 */
@Singleton
class SmbDataSourcePlugin @Inject constructor(
    private val proxy: LocalSmbStreamProxy,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MediaDataSourcePlugin {

    override val sourceType: MediaSourceType = MediaSourceType.SMB
    override val displayName: String = "SMB 局域网共享"

    private val smbClient: SMBClient by lazy { SMBClient() }

    override fun canHandle(uri: String): Boolean = uri.startsWith("smb://", ignoreCase = true)

    override suspend fun listDirectory(uri: String): List<BrowseEntry> = withContext(ioDispatcher) {
        val target = SmbUriParser.parse(uri) ?: return@withContext emptyList()
        runCatching {
            smbClient.connect(target.host, target.port).use { connection ->
                val auth = if (target.username.isBlank()) {
                    AuthenticationContext.anonymous()
                } else {
                    AuthenticationContext(target.username, target.password.toCharArray(), target.domain)
                }
                connection.authenticate(auth).use { session ->
                    (session.connectShare(target.shareName) as DiskShare).use { share ->
                        val smbDir = target.relativePath.replace('/', '\\')
                        share.list(smbDir)
                            .filter { it.fileName != "." && it.fileName != ".." }
                            .map { info ->
                                val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                                BrowseEntry(
                                    uri = target.childUri(info.fileName, isDir),
                                    name = info.fileName,
                                    isDirectory = isDir,
                                    sizeBytes = if (isDir) 0L else info.endOfFile,
                                    mediaType = if (isDir) null else NetworkMediaClassifier.classify(info.fileName),
                                )
                            }
                            .sortedWith(compareBy<BrowseEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    override suspend fun resolvePlayableUri(uri: String): String {
        val target = SmbUriParser.parse(uri) ?: return uri
        return proxy.registerStream(target)
    }
}
