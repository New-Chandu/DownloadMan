package com.chandyou.downloadman.core.browser

import android.util.Log
import com.chandyou.downloadman.core.model.AdblockSource
import com.chandyou.downloadman.core.storage.DownloadRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object AdblockListSyncer {
    data class FilterListPreset(val name: String, val url: String)
    data class SyncSummary(
        val totalRules: Int,
        val syncedSources: Int,
        val failures: List<String>
    )

    const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L

    val DEFAULT_PRESETS: List<FilterListPreset> = listOf(
        FilterListPreset("uBlock Filters", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt"),
        FilterListPreset("uBlock Cookies", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances-cookies.txt"),
        FilterListPreset("uBlock Annoyances", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances.txt"),
        FilterListPreset("HaGeZi Light", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/light.txt"),
        FilterListPreset("HaGeZi Pro", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/pro.txt"),
        FilterListPreset("StevenBlack Hosts", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"),
        FilterListPreset("EasyList", "https://easylist.to/easylist/easylist.txt"),
        FilterListPreset("EasyPrivacy", "https://easylist.to/easylist/easyprivacy.txt"),
        FilterListPreset("Peter Lowe's Ads", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext")
    )

    fun shouldAutoUpdate(lastUpdatedMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        lastUpdatedMs <= 0L || (nowMs - lastUpdatedMs) >= AUTO_UPDATE_INTERVAL_MS

    suspend fun syncEnabledSources(repo: DownloadRepository): SyncSummary = withContext(Dispatchers.IO) {
        val enabled = repo.observeAdblockSources().first().filter { it.enabled }
        var total = 0
        var synced = 0
        val failures = ArrayList<String>()
        for (source in enabled) {
            syncSource(repo, source)
                .onSuccess { count ->
                    total += count
                    synced++
                }
                .onFailure { err ->
                    val reason = "${source.name}: ${err.message ?: err.javaClass.simpleName}"
                    failures.add(reason)
                    Log.w("ADBLOCK", "Filter sync failed for $reason")
                }
        }
        SyncSummary(totalRules = total, syncedSources = synced, failures = failures)
    }

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_BYTES = 15L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5

    suspend fun syncSource(repo: DownloadRepository, source: AdblockSource): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                var currentUrl = source.url.trim()
                var redirects = 0
                while (true) {
                    val url = URL(currentUrl)
                    val protocol = url.protocol.lowercase()
                    require(protocol == "https") { "Only HTTPS filter lists are supported" }
                    require(!VideoExtractor.isBlockedLocalHost(url.host)) { "Refused local/private host" }

                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        instanceFollowRedirects = false
                        setRequestProperty("User-Agent", "DownloadMan/0.1.0")
                    }
                    try {
                        val code = conn.responseCode
                        if (code in listOf(301, 302, 303, 307, 308)) {
                            val loc = conn.getHeaderField("Location").orEmpty().trim()
                            if (loc.isEmpty() || ++redirects > MAX_REDIRECTS) {
                                throw IllegalStateException("Too many redirects")
                            }
                            currentUrl = URL(url, loc).toString()
                            continue
                        }
                        if (code !in 200..299) {
                            throw IllegalStateException("HTTP $code")
                        }
                        val parsed = conn.inputStream.use { input ->
                            val bounded = CountingInputStream(input, MAX_BYTES)
                            BufferedReader(InputStreamReader(bounded, Charsets.UTF_8), 16 * 1024).use { reader ->
                                AdblockEngine.parseFilterLines(reader.lineSequence(), sourceId = source.id)
                            }
                        }
                        repo.replaceRulesForSource(source, parsed)
                        return@runCatching parsed.size
                    } finally {
                        conn.disconnect()
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                0
            }
        }

    private class CountingInputStream(
        private val delegate: java.io.InputStream,
        private val maxBytes: Long
    ) : java.io.InputStream() {
        private var total = 0L

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0 && ++total > maxBytes) {
                throw IllegalStateException("Filter list exceeds 15 MB limit")
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) {
                total += n
                if (total > maxBytes) {
                    throw IllegalStateException("Filter list exceeds 15 MB limit")
                }
            }
            return n
        }
    }
}
