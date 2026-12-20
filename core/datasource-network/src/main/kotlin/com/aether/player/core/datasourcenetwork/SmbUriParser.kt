package com.aether.player.core.datasourcenetwork

import java.net.URI
import java.net.URLDecoder

data class ParsedSmbTarget(
    val host: String,
    val port: Int,
    val shareName: String,
    val relativePath: String,
    val username: String,
    val password: String,
    val domain: String,
) {
    fun childUri(childName: String, isDir: Boolean): String {
        val creds = if (username.isNotBlank()) {
            val encodedPass = if (password.isNotBlank()) ":$password" else ""
            "$username$encodedPass@"
        } else {
            ""
        }
        val portPart = if (port != 445) ":$port" else ""
        val cleanRel = listOf(relativePath.trim('/'), childName.trim('/'))
            .filter { it.isNotBlank() }
            .joinToString("/")
        val suffix = if (isDir) "/" else ""
        return "smb://$creds$host$portPart/$shareName/$cleanRel$suffix"
    }
}

/**
 * Pure Kotlin SMB URI parser supporting smb://[domain;][user[:pass]@]host[:port]/share[/sub/path]
 */
object SmbUriParser {

    fun parse(uriString: String): ParsedSmbTarget? {
        if (!uriString.startsWith("smb://", ignoreCase = true)) return null
        val uri = runCatching { URI(uriString.replace(" ", "%20")) }.getOrNull() ?: return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port > 0) uri.port else 445

        val userInfo = uri.rawUserInfo.orEmpty()
        var domain = ""
        var username = ""
        var password = ""
        if (userInfo.isNotBlank()) {
            val credPair = userInfo.split(":", limit = 2)
            val userPart = runCatching { URLDecoder.decode(credPair[0], "UTF-8") }.getOrDefault(credPair[0])
            password = credPair.getOrNull(1)
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                .orEmpty()
            if (userPart.contains(";")) {
                domain = userPart.substringBefore(";")
                username = userPart.substringAfter(";")
            } else {
                username = userPart
            }
        }

        val decodedPath = runCatching { URLDecoder.decode(uri.rawPath.orEmpty(), "UTF-8") }
            .getOrDefault(uri.path.orEmpty())
            .trim('/')
        val shareName = decodedPath.substringBefore('/').trim()
        if (shareName.isBlank()) return null
        val relativePath = if (decodedPath.contains('/')) {
            decodedPath.substringAfter('/').trim('/')
        } else {
            ""
        }

        return ParsedSmbTarget(
            host = host,
            port = port,
            shareName = shareName,
            relativePath = relativePath,
            username = username,
            password = password,
            domain = domain,
        )
    }
}
