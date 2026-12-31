package com.chandyou.downloadman.core.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches first-party site favicons (<origin>/favicon.ico) and stores user-picked custom logos locally.
 * No third-party favicon proxy is contacted.
 */
object SiteIconFetcher {
    private const val ICON_DIR = "site_icons"
    private const val MAX_FETCH_BYTES = 256 * 1024
    private const val MAX_ICON_PX = 128
    private const val TIMEOUT_MS = 4_000
    private val failedHosts = ConcurrentHashMap.newKeySet<String>()

    fun loadLocalBitmap(path: String?): Bitmap? {
        val clean = path?.trim().orEmpty()
        if (clean.isEmpty()) return null
        val file = File(clean)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    suspend fun getOrFetchFavicon(context: Context, pageUrl: String): String? = withContext(Dispatchers.IO) {
        val origin = extractOrigin(pageUrl) ?: return@withContext null
        val dir = iconDir(context)
        val outFile = File(dir, "fav_${sha256Short(origin)}.png")
        if (outFile.exists() && outFile.length() > 0L) return@withContext outFile.absolutePath
        if (origin in failedHosts) return@withContext null

        val bytes = fetchBytes("$origin/favicon.ico") ?: run {
            failedHosts.add(origin)
            return@withContext null
        }
        val decoded = decodeDownscaled(bytes) ?: run {
            failedHosts.add(origin)
            return@withContext null
        }
        savePng(decoded, outFile)?.also {
            decoded.recycle()
        } ?: run {
            decoded.recycle()
            failedHosts.add(origin)
            null
        }
    }

    suspend fun saveCustomIcon(context: Context, sourceUri: Uri, key: String): String? = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (total < 4 * 1024 * 1024) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.toByteArray()
            }
        }.getOrNull() ?: return@withContext null
        val decoded = decodeDownscaled(bytes) ?: return@withContext null
        val outFile = File(iconDir(context), "custom_${sha256Short(key)}.png")
        savePng(decoded, outFile).also { decoded.recycle() }
    }

    private fun fetchBytes(targetUrl: String): ByteArray? = runCatching {
        val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (total < MAX_FETCH_BYTES) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.toByteArray().takeIf { it.isNotEmpty() }
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun decodeDownscaled(bytes: ByteArray): Bitmap? = runCatching {
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
        if (raw.width <= MAX_ICON_PX && raw.height <= MAX_ICON_PX) return@runCatching raw
        val scale = MAX_ICON_PX.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1)
        val w = (raw.width * scale).toInt().coerceAtLeast(1)
        val h = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
        if (scaled !== raw) raw.recycle()
        scaled
    }.getOrNull()

    private fun savePng(bitmap: Bitmap, outFile: File): String? = runCatching {
        outFile.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        outFile.absolutePath
    }.getOrNull()

    private fun iconDir(context: Context): File =
        File(context.applicationContext.filesDir, ICON_DIR).apply { if (!exists()) mkdirs() }

    private fun extractOrigin(rawUrl: String): String? = runCatching {
        val uri = URI(rawUrl.trim())
        val scheme = uri.scheme?.lowercase() ?: return@runCatching null
        if (scheme != "http" && scheme != "https") return@runCatching null
        val host = uri.host ?: return@runCatching null
        val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
        "$scheme://$host$port"
    }.getOrNull()

    fun extractBrandName(rawUrl: String): String {
        val host = runCatching {
            val trimmed = rawUrl.trim()
            val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            URI(candidate).host.orEmpty()
        }.getOrDefault("").lowercase()
        val cleaned = host
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
            .trim('.')
        val core = cleaned.substringBefore('.').trim()
        if (core.isEmpty()) return rawUrl.trim().take(24)
        return core.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    suspend fun fetchPageTitle(pageUrl: String): String? = withContext(Dispatchers.IO) {
        val clean = pageUrl.trim()
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext null
        }
        runCatching {
            val conn = (URL(clean).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 3_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "text/html")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val contentType = conn.contentType.orEmpty()
                if (contentType.isNotEmpty() && !contentType.contains("html", ignoreCase = true)) {
                    return@runCatching null
                }
                val html = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4 * 1024)
                    var total = 0
                    while (total < 64 * 1024) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                    out.toString(Charsets.UTF_8.name())
                }
                val match = TITLE_REGEX.find(html) ?: return@runCatching null
                decodeHtmlEntities(match.groupValues[1])
                    .replace(WHITESPACE_REGEX, " ")
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.take(60)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun decodeHtmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")

    private val TITLE_REGEX = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val WHITESPACE_REGEX = Regex("\\s+")

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
