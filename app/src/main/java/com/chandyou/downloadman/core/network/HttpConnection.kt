package com.chandyou.downloadman.core.network

import com.chandyou.downloadman.core.system.DownloadFileStorage
import com.chandyou.downloadman.core.utils.DownloadUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext

class TooManyRedirectsException(message: String = "Too many redirects") : IOException(message)

class HttpStatusException(val code: Int, message: String) : IOException(message)

data class ProbedMetadata(
    val finalUrl: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val partialSupport: Boolean,
    val eTag: String?,
    val referer: String?
)

object HttpClient {
    private const val MAX_REDIRECTS = 5
    private const val HTTP_TEMP_REDIRECT = 307
    private const val HTTP_PERM_REDIRECT = 308

    private val sslSocketFactory by lazy {
        SSLContext.getInstance("TLS").apply { init(null, null, null) }.socketFactory
    }

    suspend fun probeMetadata(
        initialUrl: String,
        storage: DownloadFileStorage,
        timeoutMs: Int = 20_000,
        userAgent: String? = null,
        initialReferer: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        cookieProvider: (String) -> String? = { null }
    ): ProbedMetadata {
        var resolvedUrl = initialUrl
        var currentReferer = initialReferer
        var useAutoReferer = false

        while (true) {
            var retryWithReferer = false
            var probed: ProbedMetadata? = null

            execute(
                initialUrl = resolvedUrl,
                timeoutMs = timeoutMs,
                referer = if (useAutoReferer && currentReferer.isNullOrEmpty()) resolvedUrl else currentReferer,
                probeContentRangeIfChunked = true,
                cookieProvider = cookieProvider,
                configureConnection = { conn ->
                    if (!userAgent.isNullOrEmpty()) {
                        conn.setRequestProperty("User-Agent", userAgent)
                    }
                    extraHeaders.forEach { (k, v) ->
                        val key = k.trim()
                        if (key.isNotEmpty() && v.isNotBlank() &&
                            !key.equals("User-Agent", ignoreCase = true) &&
                            !key.equals("Referer", ignoreCase = true) &&
                            !key.equals("Cookie", ignoreCase = true)
                        ) {
                            conn.setRequestProperty(key, v)
                        }
                    }
                },
                onRedirect = { newUrl -> resolvedUrl = newUrl },
                onResponse = { conn, code, message ->
                    if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                        throw HttpStatusException(code, "HTTP $code $message".trim())
                    }

                    var mimeType = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
                    if (mimeType == "application/octet-stream") mimeType = null

                    val fileName = DownloadUtils.getHttpFileName(
                        storage = storage,
                        decodedUrl = conn.url.toString(),
                        contentDisposition = conn.getHeaderField("Content-Disposition"),
                        contentLocation = conn.getHeaderField("Content-Location"),
                        mimeType = mimeType
                    )
                    if (mimeType == null) {
                        val ext = storage.getExtension(fileName)
                        if (ext.isNotEmpty()) {
                            mimeType = DownloadUtils.mimeFromExtension(ext)
                        }
                    }

                    val responseRefererEmpty = conn.getHeaderField("Referer").isNullOrEmpty()
                    val needsReferer = currentReferer.isNullOrEmpty() && responseRefererEmpty &&
                        DownloadUtils.needsReferer(mimeType, storage.getExtension(fileName))
                    if (needsReferer && !useAutoReferer) {
                        retryWithReferer = true
                        return@execute
                    }
                    if (!needsReferer && useAutoReferer && currentReferer.isNullOrEmpty()) {
                        currentReferer = resolvedUrl
                    }

                    var totalBytes = if (conn.getHeaderField("Transfer-Encoding") == null) {
                        conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
                    } else {
                        -1L
                    }
                    if (totalBytes == -1L) {
                        totalBytes = DownloadUtils.parseContentRangeFullSize(conn.getHeaderField("Content-Range"))
                    }
                    val partialSupport = conn.getHeaderField("Accept-Ranges").equals("bytes", ignoreCase = true) ||
                        conn.getHeaderField("Content-Range") != null

                    probed = ProbedMetadata(
                        finalUrl = resolvedUrl,
                        fileName = fileName,
                        mimeType = mimeType ?: "application/octet-stream",
                        totalBytes = totalBytes,
                        partialSupport = partialSupport,
                        eTag = conn.getHeaderField("ETag"),
                        referer = currentReferer
                    )
                }
            )

            if (retryWithReferer && !useAutoReferer) {
                useAutoReferer = true
                continue
            }
            return probed!!
        }
    }

    suspend fun <T> execute(
        initialUrl: String,
        timeoutMs: Int,
        referer: String? = null,
        probeContentRangeIfChunked: Boolean = false,
        cookieProvider: (String) -> String? = { null },
        configureConnection: (HttpURLConnection) -> Unit = {},
        onRedirect: (String) -> Unit = {},
        onResponse: suspend (conn: HttpURLConnection, code: Int, message: String) -> T
    ): T = withContext(Dispatchers.IO) {
        var currentUrl = URL(initialUrl)
        var redirects = 0
        var requestContentRange = false

        while (redirects++ < MAX_REDIRECTS) {
            val conn = (currentUrl.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Connection", "close")
                cookieProvider(currentUrl.toString())?.let { setRequestProperty("Cookie", it) }
                if (!referer.isNullOrEmpty()) setRequestProperty("Referer", referer)
                if (requestContentRange) setRequestProperty("Range", "bytes=0-")
                if (this is HttpsURLConnection) {
                    sslSocketFactory = this@HttpClient.sslSocketFactory
                }
                configureConnection(this)
            }

            try {
                when (val code = conn.responseCode) {
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    HTTP_TEMP_REDIRECT,
                    HTTP_PERM_REDIRECT -> {
                        val location = conn.getHeaderField("Location")
                            ?: throw IOException("Redirect without Location header")
                        currentUrl = URL(currentUrl, location)
                        onRedirect(currentUrl.toString())
                        continue
                    }
                    else -> {
                        if (requestContentRange &&
                            code != HttpURLConnection.HTTP_OK &&
                            code != HttpURLConnection.HTTP_PARTIAL
                        ) {
                            requestContentRange = false
                            continue
                        } else if (!requestContentRange && probeContentRangeIfChunked) {
                            val noContentLength = conn.getHeaderField("Content-Length") == null
                            val chunked = conn.getHeaderField("Transfer-Encoding")
                                .equals("chunked", ignoreCase = true)
                            if (chunked && noContentLength) {
                                requestContentRange = true
                                continue
                            }
                        }
                        return@withContext onResponse(conn, code, conn.responseMessage.orEmpty())
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
        throw TooManyRedirectsException()
    }
}
