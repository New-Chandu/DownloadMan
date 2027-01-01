package com.chandyou.downloadman.core.utils

import android.webkit.MimeTypeMap
import com.chandyou.downloadman.core.system.DownloadFileStorage
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.IDN
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.regex.Pattern

enum class MimeCategory {
    OTHER,
    ARCHIVE,
    VIDEO,
    AUDIO,
    IMAGE,
    DOCUMENT,
    APK
}

class NormalizeUrlException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class NormalizeUrlOptions(
    val normalizeProtocol: Boolean = true,
    val defaultProtocol: String = "http",
    val removeWWW: Boolean = false,
    val removeTrailingSlash: Boolean = true,
    val decodeIDN: Boolean = true
)

object DownloadUtils {
    const val DEFAULT_DOWNLOAD_FILENAME = "downloadfile"
    val CONTENT_DISPOSITION_TYPES = arrayOf("attachment", "inline")

    private val DEFAULT_PORTS = mapOf("http" to 80, "https" to 443, "ftp" to 21)
    private val PROTOCOL_PREFIX_REGEX = Regex("^(?!(?:\\w+:)?//)|^//")
    private val WWW_HOST_REGEX = Regex("^www\\.([a-z\\-\\d]{2,63})\\.([a-z.]{2,5})$")
    private val MD5_REGEX = Regex("^[A-Fa-f0-9]{32}$")
    private val SHA256_REGEX = Regex("^[A-Fa-f0-9]{64}$")

    private const val CONTENT_DISPOSITION_TYPE = "(inline|attachment)\\s*;(?:[^;]*;)*?"
    private const val CONTENT_DISPOSITION_FILENAME_ASTERISK =
        "\\s*filename\\*\\s*=\\s*(utf-8|iso-8859-1|windows-1251)'[^']*'([^;\\s]*)"

    private val contentDispositionPattern = Pattern.compile(
        CONTENT_DISPOSITION_TYPE +
            "\\s*filename\\s*=\\s*(\"((?:\\\\.|[^\"\\\\])*)\"|[^;]*)\\s*" +
            "(?:;" + CONTENT_DISPOSITION_FILENAME_ASTERISK + ")?",
        Pattern.CASE_INSENSITIVE
    )
    private val fileNameAsteriskPattern = Pattern.compile(
        CONTENT_DISPOSITION_TYPE + CONTENT_DISPOSITION_FILENAME_ASTERISK,
        Pattern.CASE_INSENSITIVE
    )
    private val encodedSymbolPattern = Pattern.compile("%[0-9a-f]{2}|[\\S|\\s*]", Pattern.CASE_INSENSITIVE)
    private val extensionWithDotPattern = Pattern.compile("(\\.\\w+)+", Pattern.CASE_INSENSITIVE)

    fun normalizeUrl(url: String, options: NormalizeUrlOptions = NormalizeUrlOptions()): String {
        if (url.isEmpty()) return url
        return try {
            doNormalizeUrl(url, options)
        } catch (e: Exception) {
            throw NormalizeUrlException("Cannot normalize URL: $url", e)
        }
    }

    private fun doNormalizeUrl(rawUrl: String, options: NormalizeUrlOptions): String {
        var url = rawUrl.trim()
        if (url.isEmpty()) return url

        val hasRelativeProtocol = url.startsWith("//")
        val isRelativeUrl = !hasRelativeProtocol && url.matches(Regex("^.*/"))
        if (!isRelativeUrl) {
            url = url.replaceFirst(PROTOCOL_PREFIX_REGEX, "${options.defaultProtocol}://")
        }

        val schemeSepIdx = url.indexOf("://")
        if (schemeSepIdx <= 0) {
            throw IllegalArgumentException("Missing scheme in URL: $url")
        }
        val protocol = url.substring(0, schemeSepIdx).lowercase(Locale.ROOT)
        var remainder = url.substring(schemeSepIdx + 3)

        val hashIdx = remainder.indexOf('#')
        val hash = if (hashIdx >= 0) remainder.substring(hashIdx + 1) else null
        if (hashIdx >= 0) remainder = remainder.substring(0, hashIdx)

        val queryIdx = remainder.indexOf('?')
        val query = if (queryIdx >= 0) remainder.substring(queryIdx + 1) else null
        if (queryIdx >= 0) remainder = remainder.substring(0, queryIdx)

        val pathSlashIdx = remainder.indexOf('/')
        val authority = if (pathSlashIdx >= 0) remainder.substring(0, pathSlashIdx) else remainder
        var path = if (pathSlashIdx >= 0) remainder.substring(pathSlashIdx) else ""

        val atIdx = authority.lastIndexOf('@')
        val userInfo = if (atIdx >= 0) authority.substring(0, atIdx) else null
        var hostPort = if (atIdx >= 0) authority.substring(atIdx + 1) else authority

        val colonIdx = if (hostPort.startsWith("[")) {
            hostPort.indexOf(':', hostPort.indexOf(']').coerceAtLeast(0))
        } else {
            hostPort.lastIndexOf(':')
        }
        var host = if (colonIdx >= 0) hostPort.substring(0, colonIdx) else hostPort
        val port = if (colonIdx >= 0) hostPort.substring(colonIdx + 1) else null

        if (options.decodeIDN && host.isNotEmpty()) {
            host = IDN.toUnicode(host)
        }
        host = host.removeSuffix(".")
        val defaultPort = DEFAULT_PORTS[protocol]
        val finalPort = if (port != null && port.toIntOrNull() == defaultPort) null else port
        if (options.removeWWW && WWW_HOST_REGEX.matches(host)) {
            host = host.removePrefix("www.")
        }
        hostPort = if (finalPort != null) "$host:$finalPort" else host

        if (path.isNotEmpty()) {
            path = resolveDotSegments(path).replace(Regex("(?<!:)/{2,}"), "/")
            if (options.removeTrailingSlash) {
                path = path.removeSuffix("/")
            }
        }

        val out = StringBuilder().apply {
            append(protocol).append("://")
            if (!userInfo.isNullOrEmpty()) append(userInfo).append('@')
            append(hostPort)
            if (path.isNotEmpty()) {
                append(path)
            } else if (!query.isNullOrEmpty() || !hash.isNullOrEmpty()) {
                append('/')
            }
            if (!query.isNullOrEmpty()) append('?').append(query)
            if (!hash.isNullOrEmpty()) append('#').append(hash)
        }.toString()

        return if (hasRelativeProtocol && !options.normalizeProtocol) {
            out.replaceFirst(Regex("^(?:https?:)?//"), "//")
        } else {
            out
        }
    }

    private fun resolveDotSegments(path: String): String {
        val parts = path.split('/')
        val resolved = ArrayList<String>(parts.size)
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (resolved.isNotEmpty()) resolved.removeAt(resolved.lastIndex)
                else -> resolved.add(part)
            }
        }
        if (parts.isNotEmpty() && (parts.last() == "." || parts.last() == "..")) {
            resolved.add("")
        }
        return "/" + resolved.joinToString("/")
    }

    fun getHttpFileName(
        storage: DownloadFileStorage,
        decodedUrl: String,
        contentDisposition: String?,
        contentLocation: String?,
        mimeType: String?
    ): String {
        var workingUrl = decodedUrl
        var filename: String? = null

        if (contentDisposition != null) {
            filename = parseContentDisposition(contentDisposition)
            if (filename != null) {
                val index = filename.lastIndexOf('/') + 1
                if (index > 0) filename = filename.substring(index)
            }
        }

        if (filename == null && contentLocation != null) {
            val decodedLocation = decodePercentUtf8(contentLocation)
            val queryIndex = decodedLocation.indexOf('?')
            if (queryIndex > 0) workingUrl = decodedLocation.substring(0, queryIndex)
            if (!decodedLocation.endsWith("/")) {
                val index = decodedLocation.lastIndexOf('/') + 1
                filename = if (index > 0) decodedLocation.substring(index) else decodedLocation
            }
        }

        if (filename == null) {
            val queryIndex = workingUrl.indexOf('?')
            if (queryIndex > 0) workingUrl = workingUrl.substring(0, queryIndex)
            if (!workingUrl.endsWith("/")) {
                val index = workingUrl.lastIndexOf('/') + 1
                if (index > 0) {
                    val rawFilename = workingUrl.substring(index)
                    filename = decodePercentUtf8(rawFilename)
                }
            }
        }

        if (filename == null) filename = DEFAULT_DOWNLOAD_FILENAME

        val m = extensionWithDotPattern.matcher(filename)
        var originExtension: String? = null
        var extensionStart = -1
        while (m.find()) {
            originExtension = m.group()
            extensionStart = m.start()
        }

        var extension: String? = null
        if (originExtension == null) {
            if (mimeType != null) {
                extension = extensionFromMime(mimeType)?.let { ".$it" }
            }
            if (extension == null) {
                extension = if (mimeType != null && mimeType.lowercase(Locale.ROOT).startsWith("text/")) {
                    if (mimeType.equals("text/html", ignoreCase = true)) ".html" else ".txt"
                } else {
                    ".bin"
                }
            }
        } else {
            val cleanExt = originExtension.substring(1)
            val isGenericMime = mimeType == null ||
                mimeType.equals("application/octet-stream", ignoreCase = true) ||
                mimeType.equals("binary/octet-stream", ignoreCase = true)
            if (!isGenericMime) {
                val typeFromExt = mimeFromExtension(cleanExt)
                val candidateExt = extensionFromMime(mimeType)
                if (typeFromExt != null &&
                    !typeFromExt.equals(mimeType, ignoreCase = true) &&
                    candidateExt != null &&
                    !candidateExt.equals("bin", ignoreCase = true)
                ) {
                    extension = candidateExt
                }
            }
            if (extension == null) extension = cleanExt
            filename = filename.substring(0, extensionStart + 1)
        }

        return storage.buildValidFatFilename(filename + extension)
    }

    private fun parseContentDisposition(contentDisposition: String): String? =
        runCatching {
            parseContentDispositionWithFileName(contentDisposition)
                ?: parseContentDispositionWithFileNameAsterisk(contentDisposition)
        }.getOrNull()

    private fun parseContentDispositionWithFileName(contentDisposition: String): String? {
        val m = contentDispositionPattern.matcher(contentDisposition)
        if (!m.find()) return null

        val encodedFileName = m.group(5)
        val encoding = m.group(4)
        return if (encodedFileName != null && encoding != null) {
            decodePercentEncoding(encodedFileName, Charset.forName(encoding))
        } else {
            val quotedFileName = m.group(3)
            val rawFileName = quotedFileName?.replace(Regex("\\\\(.)"), "$1") ?: m.group(2)
            decodePercentUtf8(rawFileName)
        }
    }

    private fun parseContentDispositionWithFileNameAsterisk(contentDisposition: String): String? {
        val m = fileNameAsteriskPattern.matcher(contentDisposition)
        if (!m.find()) return null
        val encoding = m.group(2) ?: return null
        val fileName = m.group(3) ?: return null
        return decodePercentEncoding(fileName, Charset.forName(encoding))
    }

    private fun decodePercentUtf8(field: String): String =
        decodePercentEncoding(field, StandardCharsets.UTF_8)

    private fun decodePercentEncoding(field: String, charset: Charset): String {
        val m = encodedSymbolPattern.matcher(field)
        val stream = ByteArrayOutputStream()
        while (m.find()) {
            val symbol = m.group()
            if (symbol.startsWith("%")) {
                stream.write(symbol.substring(1).toInt(16))
            } else {
                stream.write(symbol.toByteArray(StandardCharsets.UTF_8))
            }
        }
        return String(stream.toByteArray(), charset)
    }

    fun parseContentRangeFullSize(contentRange: String?): Long {
        if (contentRange.isNullOrEmpty() || !contentRange.startsWith("bytes ", ignoreCase = true)) {
            return -1L
        }
        val bytesRange = contentRange.substring("bytes ".length)
        val sizeSplit = bytesRange.indexOf('/')
        val rangeSplit = bytesRange.indexOf('-')
        if (sizeSplit > 0) {
            val size = bytesRange.substring(sizeSplit + 1)
            if (size != "*") return size.toLongOrNull() ?: -1L
        }
        if (!bytesRange.startsWith("*") && rangeSplit > 0) {
            val start = bytesRange.substring(0, rangeSplit).toLongOrNull() ?: return -1L
            val endStr = if (sizeSplit > 0) {
                bytesRange.substring(rangeSplit + 1, sizeSplit)
            } else {
                bytesRange.substring(rangeSplit + 1)
            }
            val end = endStr.toLongOrNull() ?: return -1L
            val size = end - start + 1L
            return if (size < 0L) -1L else size
        }
        return -1L
    }

    fun makeSha256Hash(input: InputStream): String? = makeHash("SHA-256", input)
    fun makeMd5Hash(input: InputStream): String? = makeHash("MD5", input)
    fun makeSha256Hash(bytes: ByteArray): String? = makeHash("SHA-256", bytes.inputStream())
    fun makeMd5Hash(bytes: ByteArray): String? = makeHash("MD5", bytes.inputStream())

    fun isMd5Hash(hash: String): Boolean = MD5_REGEX.matches(hash)
    fun isSha256Hash(hash: String): Boolean = SHA256_REGEX.matches(hash)

    fun needsReferer(mimeType: String?, extension: String?): Boolean =
        mimeType == "text/html" || extension == "html" || extension == "htm"

    fun calcEtaSeconds(totalBytes: Long, downloadedBytes: Long, speedBytesPerSec: Long): Long {
        if (totalBytes <= 0L || speedBytesPerSec <= 0L || downloadedBytes >= totalBytes) return -1L
        return (totalBytes - downloadedBytes) / speedBytesPerSec
    }

    fun getHostFromUrl(url: String): String? =
        runCatching { URI(url).host?.takeIf { it.isNotBlank() } }.getOrNull()

    private val EMBEDDED_HTTP_URL_REGEX = Regex(
        "https?://[^\\s<>\"'`\\u00A0\\u1680\\u2000-\\u200F\\u2028-\\u202F\\u205F\\u2060\\u3000\\uFEFF]+",
        RegexOption.IGNORE_CASE
    )
    private val INVISIBLE_URL_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\uFEFF]")
    private val UNICODE_SPACE_REGEX = Regex("[\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000]")
    private val LOCALHOST_OR_IPV4_PORT_REGEX = Regex("^(?:localhost|\\d{1,3}(?:\\.\\d{1,3}){3})(?::\\d{1,5})?(?:/.*)?$", RegexOption.IGNORE_CASE)

    private fun cleanMatchedHttpUrl(rawUrl: String): String {
        var url = rawUrl.trim()
        while (url.isNotEmpty()) {
            val shouldTrim = when (url.last()) {
                '.', ',', ';', '!' -> true
                ']' -> url.count { it == ']' } > url.count { it == '[' }
                ')' -> url.count { it == ')' } > url.count { it == '(' }
                else -> false
            }
            if (!shouldTrim) break
            url = url.dropLast(1)
        }
        return url
    }

    fun extractPastedBrowserTarget(raw: String): String {
        val cleaned = raw
            .replace(INVISIBLE_URL_CHARS_REGEX, "")
            .replace(UNICODE_SPACE_REGEX, " ")
            .trim()
        if (cleaned.isEmpty()) return ""
        val lines = cleaned
            .split('\r', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val exactLineUrl = lines.firstOrNull { line ->
            Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(line)
        }
        if (exactLineUrl != null) return cleanMatchedHttpUrl(exactLineUrl)

        val embeddedUrl = EMBEDDED_HTTP_URL_REGEX.find(cleaned)?.value?.let(::cleanMatchedHttpUrl)
        if (!embeddedUrl.isNullOrBlank()) return embeddedUrl

        val single = if (lines.size > 1) lines.joinToString(" ") else lines.firstOrNull().orEmpty()
        return if ((single.startsWith('<') && single.endsWith('>')) ||
            (single.startsWith('"') && single.endsWith('"'))
        ) {
            single.substring(1, single.length - 1).trim()
        } else {
            single
        }
    }

    private val SCHEME_URL_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")

    fun resolveBrowserInput(input: String, searchTemplate: String): String {
        val trimmed = extractPastedBrowserTarget(input)
        if (trimmed.isEmpty()) return trimmed
        val lower = trimmed.lowercase(Locale.ROOT)
        // Refuse unsafe local/script schemes entered directly into the browser bar or external intents.
        if (lower.startsWith("file://") || lower.startsWith("content://") || lower.startsWith("javascript:")) {
            return ""
        }
        val hasScheme = SCHEME_URL_REGEX.matches(trimmed) && !trimmed.any { it.isWhitespace() }
        if (hasScheme) {
            return if (lower.startsWith("http://") || lower.startsWith("https://")) trimmed else ""
        }
        if (!trimmed.any { it.isWhitespace() } && LOCALHOST_OR_IPV4_PORT_REGEX.matches(trimmed)) {
            return "http://$trimmed"
        }
        val looksLikeHost = !trimmed.any { it.isWhitespace() } && trimmed.contains('.')
        if (looksLikeHost) {
            return runCatching {
                normalizeUrl(trimmed, NormalizeUrlOptions(defaultProtocol = "https"))
            }.getOrElse { "https://$trimmed" }
        }
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return searchTemplate.replace("{searchTerms}", encoded)
    }

    fun isStartOrSearchPage(url: String, startPageUrl: String, searchTemplate: String): Boolean {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || cleanUrl.equals("about:blank", ignoreCase = true)) return true
        val normUrl = cleanUrl.trimEnd('/').lowercase(Locale.ROOT)
        val normStart = startPageUrl.trim().trimEnd('/').lowercase(Locale.ROOT)
        if (normStart.isNotEmpty() && normUrl == normStart) return true

        val parsed = runCatching { URI(cleanUrl) }.getOrNull() ?: return false
        val parsedHost = parsed.host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
        if (parsedHost.isEmpty()) return false
        val parsedPath = parsed.path.orEmpty().trimEnd('/').lowercase(Locale.ROOT)

        if (normStart.isNotEmpty()) {
            val startUri = runCatching { URI(normStart) }.getOrNull()
            val startHost = startUri?.host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
            val startPath = startUri?.path.orEmpty().trimEnd('/').lowercase(Locale.ROOT)
            if (startHost.isNotEmpty() && parsedHost == startHost && parsedPath == startPath && parsed.query.isNullOrEmpty()) {
                return true
            }
        }

        val tplBase = searchTemplate.replace("{searchTerms}", "q")
        val tplUri = runCatching { URI(tplBase) }.getOrNull() ?: return false
        val tplHost = tplUri.host?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()
        val tplPath = tplUri.path.orEmpty().trimEnd('/').lowercase(Locale.ROOT)
        return tplHost.isNotEmpty() && parsedHost == tplHost && parsedPath == tplPath
    }

    fun isApkFile(fileName: String?, mimeType: String?): Boolean =
        getMimeCategory(mimeType) == MimeCategory.APK ||
            fileName?.trim()?.endsWith(".apk", ignoreCase = true) == true

    fun getMimeCategory(mimeType: String?): MimeCategory {
        if (mimeType.isNullOrBlank()) return MimeCategory.OTHER
        val lower = mimeType.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("video/") -> MimeCategory.VIDEO
            lower.startsWith("audio/") -> MimeCategory.AUDIO
            lower.startsWith("image/") -> MimeCategory.IMAGE
            lower.startsWith("text/") -> MimeCategory.DOCUMENT
            else -> MIME_TO_CATEGORY[lower] ?: MimeCategory.OTHER
        }
    }

    fun extensionFromMime(mimeType: String): String? =
        runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) }
            .getOrNull()
            ?: FALLBACK_MIME_TO_EXT[mimeType.lowercase(Locale.ROOT)]

    fun mimeFromExtension(extension: String): String? =
        runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase(Locale.ROOT)) }
            .getOrNull()
            ?: FALLBACK_EXT_TO_MIME[extension.lowercase(Locale.ROOT)]

    private fun makeHash(algorithm: String, input: InputStream): String? =
        runCatching {
            val digest = MessageDigest.getInstance(algorithm)
            val buffer = ByteArray(4096)
            input.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= -1) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()

    private val FALLBACK_MIME_TO_EXT = mapOf(
        "text/plain" to "txt",
        "text/html" to "html",
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/x-7z-compressed" to "7z",
        "application/vnd.rar" to "rar",
        "application/x-tar" to "tar",
        "application/gzip" to "gz",
        "application/vnd.android.package-archive" to "apk",
        "video/mp4" to "mp4",
        "video/x-matroska" to "mkv",
        "video/webm" to "webm",
        "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a",
        "image/jpeg" to "jpg",
        "image/png" to "png"
    )
    private val FALLBACK_EXT_TO_MIME = FALLBACK_MIME_TO_EXT.entries.associate { (k, v) -> v to k }
    private val MIME_TO_CATEGORY = mapOf(
        "application/pdf" to MimeCategory.DOCUMENT,
        "application/msword" to MimeCategory.DOCUMENT,
        "application/json" to MimeCategory.DOCUMENT,
        "application/rtf" to MimeCategory.DOCUMENT,
        "application/epub+zip" to MimeCategory.DOCUMENT,
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to MimeCategory.DOCUMENT,
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to MimeCategory.DOCUMENT,
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to MimeCategory.DOCUMENT,
        "application/zip" to MimeCategory.ARCHIVE,
        "application/x-7z-compressed" to MimeCategory.ARCHIVE,
        "application/x-rar-compressed" to MimeCategory.ARCHIVE,
        "application/x-tar" to MimeCategory.ARCHIVE,
        "application/gzip" to MimeCategory.ARCHIVE,
        "application/x-xz" to MimeCategory.ARCHIVE,
        "application/java-archive" to MimeCategory.ARCHIVE,
        "application/vnd.android.package-archive" to MimeCategory.APK,
        "application/ogg" to MimeCategory.VIDEO,
        "application/x-mpegurl" to MimeCategory.VIDEO,
        "application/vnd.apple.mpegurl" to MimeCategory.VIDEO
    )
}
