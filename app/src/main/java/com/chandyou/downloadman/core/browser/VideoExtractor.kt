package com.chandyou.downloadman.core.browser

import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Base64
import java.util.LinkedHashMap
import kotlin.text.RegexOption

data class MediaVariant(
    val label: String,
    val url: String,
    val bandwidth: Long = 0L,
    val resolution: String = "",
    val audioUrl: String = ""
)

data class DetectedMediaItem(
    val url: String,
    val title: String,
    val sourceType: String,
    val pageUrl: String = "",
    val domIndex: Int = -1,
    val mimeType: String = "",
    val resolution: String = "",
    val durationSec: Int = 0,
    val thumbnailUrl: String = "",
    val audioUrl: String = "",
    val qualityLabel: String = "",
    val variants: List<MediaVariant> = emptyList(),
    val capturedHeaders: Map<String, String> = emptyMap(),
    val isPaused: Boolean = false,
    val isPlayableInApp: Boolean = true,
    val statusNote: String = ""
)

/**
 * Pure-Kotlin media classifier, manifest parser, and deep extractor for direct media,
 * HLS/DASH playlists, YouTube (progressive + dual video/audio + HLS), TeraBox/cloud configs,
 * JSON-LD/meta/Base64/escaped strings, and cross-origin iframe embeds.
 */
object VideoExtractor {

    private val EPHEMERAL_MEDIA_PARAMS = setOf(
        "rn", "rb", "t", "_", "cb", "cachebuster", "rand", "timestamp", "nc", "r", "ping", "sq",
        "start", "end", "offset", "range", "bytestart", "byteend", "range_start", "range_end",
        "segment", "segmentindex", "part", "partindex",
        "chunk", "chunkindex", "seq", "sequence", "index", "fragment", "fragmentindex"
    )

    private val IGNORED_URL_FRAGMENTS = listOf(
        "adformat=", "ctier=l", "ump=1", "range=0-", "doubleclick",
        "googlesyndication", "googleadservices", "/pagead/", "/ptracking",
        "/api/stats/", "/gen_204", "/log_event", "analytics", "favicon",
        "/search?", "google.com/search", "bing.com/search", "duckduckgo.com/?q="
    )

    private val STATIC_ASSET_EXTS = setOf(
        "js", "mjs", "css", "png", "jpg", "jpeg", "gif", "webp", "svg",
        "ico", "woff", "woff2", "ttf", "otf", "eot", "html", "htm", "json", "xml", "map", "vtt", "srt"
    )

    private val VIDEO_EXTS = setOf("mp4", "m4v", "webm", "mov", "mkv", "avi", "flv", "3gp")

    private val REPLAYABLE_HEADER_ALLOWLIST = setOf(
        "referer", "origin", "authorization", "cookie", "user-agent", "accept"
    )

    private val SEGMENT_QUERY_PARAMS = setOf(
        "start", "end", "offset", "range", "bytestart", "byteend", "range_start", "range_end",
        "segment", "segmentindex", "part", "partindex",
        "chunk", "chunkindex", "seq", "sequence", "index", "fragment", "fragmentindex"
    )

    private val SEGMENT_PATH_MARKERS = listOf(
        "/segment/", "/segments/", "/chunk/", "/chunks/", "/fragment/", "/fragments/",
        "/part/", "/parts/", "/seg-", "/seg_", "/chunk-", "/chunk_"
    )

    private val SEGMENT_FILE_REGEX = Regex("""/(?:seg|chunk|part|frag)[-_]?\d+\.(?:mp4|m4s|ts|webm)""", RegexOption.IGNORE_CASE)
    private val AUTO_EXTRACT_PATH_REGEX = Regex("""/(watch|video|player|stream)(/|\?|$)""")
    private val AUDIO_GROUP_REGEX = Regex("""GROUP-ID="([^"]+)"""")
    private val HLS_URI_REGEX = Regex("""URI="([^"]+)"""")
    private val HLS_BW_REGEX = Regex("""BANDWIDTH=(\d+)""")
    private val HLS_RES_REGEX = Regex("""RESOLUTION=(\d+x\d+)""")
    private val HLS_AUDIO_ATTR_REGEX = Regex("""AUDIO="([^"]+)"""")
    private val TITLE_REGEX = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val JSON_LD_REGEX = Regex("""<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val CLOUD_URL_REGEX = Regex("""https?://[^\s"'<>\\`]+(?:\.mp4|\.m3u8|\.mpd|/videoplayback|/api/streaming|/share/streaming|/dlink)[^\s"'<>\\`]*""", RegexOption.IGNORE_CASE)
    private val MEDIA_ATTR_REGEX = Regex("""(?:src|data-src|data-hls|data-mp4|data-video-url|data-stream|data-file)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val ATOB_REGEX = Regex("""atob\(\s*["']([A-Za-z0-9+/=]{16,})["']\s*\)""")
    private val IFRAME_SRC_REGEX = Regex("""<iframe[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun isYouTubeDomainHost(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase().removePrefix("www.")
        return h == "youtube.com" || h.endsWith(".youtube.com") ||
            h == "youtu.be" || h.endsWith(".youtu.be") ||
            h == "youtube-nocookie.com" || h.endsWith(".youtube-nocookie.com")
    }

    fun isTeraBoxDomainHost(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase().removePrefix("www.")
        return h == "terabox.com" || h.endsWith(".terabox.com") ||
            h == "teraboxapp.com" || h.endsWith(".teraboxapp.com") ||
            h == "1024tera.com" || h.endsWith(".1024tera.com") ||
            h == "teraboxlink.com" || h.endsWith(".teraboxlink.com") ||
            h == "nephobox.com" || h.endsWith(".nephobox.com") ||
            h == "freeterabox.com" || h.endsWith(".freeterabox.com") ||
            h == "momerybox.com" || h.endsWith(".momerybox.com")
    }

    fun isBlockedLocalHost(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase().trim('[', ']')
        if (h.isEmpty()) return true
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local")) return true
        if (h == "::1" || h == "0:0:0:0:0:0:0:1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true
        val m = IPV4_REGEX.matchEntire(h) ?: return false
        val a = m.groupValues[1].toIntOrNull() ?: return true
        val b = m.groupValues[2].toIntOrNull() ?: return true
        return a == 0 || a == 10 || a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 100 && b in 64..127)
    }

    fun isSameOrigin(urlA: String, urlB: String): Boolean {
        val a = runCatching { URI(urlA.trim()) }.getOrNull() ?: return false
        val b = runCatching { URI(urlB.trim()) }.getOrNull() ?: return false
        val schemeA = a.scheme?.lowercase().orEmpty()
        val schemeB = b.scheme?.lowercase().orEmpty()
        if (schemeA != schemeB || (schemeA != "http" && schemeA != "https")) return false
        val hostA = a.host?.lowercase().orEmpty()
        val hostB = b.host?.lowercase().orEmpty()
        if (hostA.isEmpty() || hostA != hostB) return false
        val portA = if (a.port > 0) a.port else if (schemeA == "https") 443 else 80
        val portB = if (b.port > 0) b.port else if (schemeB == "https") 443 else 80
        return portA == portB
    }

    fun isSameRegistrableDomain(urlA: String, urlB: String): Boolean {
        val hostA = runCatching { URI(urlA.trim()).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()
        val hostB = runCatching { URI(urlB.trim()).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()
        if (hostA.isEmpty() || hostB.isEmpty()) return false
        if (hostA == hostB) return true
        val baseA = AdblockEngine.baseDomainHost(hostA)
        val baseB = AdblockEngine.baseDomainHost(hostB)
        return baseA.isNotEmpty() && baseA == baseB
    }

    fun sanitizeHeadersForOrigin(
        targetUrl: String,
        sourcePageUrl: String,
        headers: Map<String, String>
    ): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val sameSite = isSameRegistrableDomain(targetUrl, sourcePageUrl)
        return if (sameSite) {
            headers
        } else {
            headers.filterKeys { k ->
                !k.equals("cookie", ignoreCase = true) && !k.equals("authorization", ignoreCase = true)
            }
        }
    }

    fun isUsefulMediaUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    /** Rejects blob:, raw Segment chunks, non-HTTP schemes, and items explicitly marked unplayable. */
    fun isValidPlayableMedia(item: DetectedMediaItem): Boolean {
        if (!item.isPlayableInApp) return false
        if (item.sourceType.equals("Segment", ignoreCase = true)) return false
        val trimmed = item.url.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("blob:", ignoreCase = true)) return false
        return isUsefulMediaUrl(trimmed)
    }

    fun filterReplayableHeaders(headers: Map<String, String>?): Map<String, String> {
        if (headers.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for ((k, v) in headers) {
            val cleanKey = k.trim()
            val cleanVal = v.trim()
            if (cleanKey.isEmpty() || cleanVal.isEmpty()) continue
            val lower = cleanKey.lowercase()
            if (lower in REPLAYABLE_HEADER_ALLOWLIST || lower.startsWith("x-")) {
                out[cleanKey] = cleanVal
            }
        }
        return out
    }

    /**
     * Identifies transport fragments rather than a playable media resource.
     * Some cloud players expose each 20–30 second request as a distinct URL.
     */
    fun isLikelyMediaSegmentUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower.contains(".main.ts") || lower.contains(".chunk.ts") || "/static/" in lower) {
            return false
        }
        if (lower.endsWith(".ts") || lower.contains(".ts?") || lower.endsWith(".m4s") || lower.contains(".m4s?")) {
            return true
        }
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val path = parsed.path.orEmpty().lowercase()
        if (SEGMENT_PATH_MARKERS.any { it in path } || SEGMENT_FILE_REGEX.containsMatchIn(path)) return true
        val hostAndPath = "${parsed.host.orEmpty().lowercase()}$path"
        val isKnownSegmentEndpoint = "/api/streaming" in hostAndPath ||
            "/share/streaming" in hostAndPath ||
            "/dlink" in hostAndPath
        val queryPairs = parsed.rawQuery.orEmpty().split('&')
        val hasByteRangeParam = queryPairs.any { pair ->
            pair.substringBefore('=').lowercase() in setOf("bytestart", "byteend", "range_start", "range_end")
        }
        if (hasByteRangeParam) return true
        val segmentParamCount = queryPairs
            .count { pair -> pair.substringBefore('=').lowercase() in SEGMENT_QUERY_PARAMS }
        val extension = path.substringAfterLast('.', "")
        val isDirectMedia = extension in VIDEO_EXTS
        return segmentParamCount > 0 && (isKnownSegmentEndpoint || isDirectMedia)
    }

    /**
     * Returns the stable stream endpoint for a ranged/segmented cloud URL.
     * Null means the URL has no safe parent endpoint to promote (e.g. signed Meta byte-range DASH).
     */
    fun canonicalizeSegmentUrl(url: String): String? {
        if (!isLikelyMediaSegmentUrl(url)) return null
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val path = parsed.path.orEmpty().lowercase()
        val rawQuery = parsed.rawQuery.orEmpty()
        // Signed DASH/byte-range URLs (e.g. Meta CDN oh=/_nc_) fail 403/split-track if stripped blindly.
        if ("oh=" in rawQuery.lowercase() && ("bytestart=" in rawQuery.lowercase() || "byteend=" in rawQuery.lowercase())) {
            return null
        }
        val hostAndPath = "${parsed.host.orEmpty().lowercase()}$path"
        val isKnownSegmentEndpoint = "/api/streaming" in hostAndPath ||
            "/share/streaming" in hostAndPath ||
            "/dlink" in hostAndPath
        val extension = path.substringAfterLast('.', "")
        if (!isKnownSegmentEndpoint && extension !in VIDEO_EXTS) return null

        val keptQuery = rawQuery
            .split('&')
            .filter { it.isNotBlank() && it.substringBefore('=').lowercase() !in SEGMENT_QUERY_PARAMS }
            .joinToString("&")
            .ifBlank { null }
        return URI(parsed.scheme, parsed.authority, parsed.path, keptQuery, null).toString()
    }

    /** Stable key used to collapse fragments belonging to one media session. */
    fun mediaSessionKey(url: String): String {
        extractTeraBoxSessionKey(url)?.let { return it }
        canonicalizeSegmentUrl(url)?.let { return normalizeMediaUrlKey(it) }
        if (isLikelyMediaSegmentUrl(url)) {
            val parsed = runCatching { URI(url.trim()) }.getOrNull()
            val rawQuery = parsed?.rawQuery.orEmpty()
            val rawPath = parsed?.path.orEmpty()
            // Collapse byte-range chunks on the exact same video path into one session key.
            if (parsed?.scheme != null && parsed.authority != null && ("bytestart=" in rawQuery.lowercase() || "byteend=" in rawQuery.lowercase())) {
                return URI(parsed.scheme, parsed.authority, rawPath, null, null).toString()
            }
            val parentPath = rawPath.substringBeforeLast('/', "").ifBlank { "/" }
            if (parsed?.scheme != null && parsed.authority != null && !parentPath.isNullOrBlank()) {
                return URI(parsed.scheme, parsed.authority, parentPath, null, null).toString()
            }
        }
        return normalizeMediaUrlKey(url)
    }

    private fun extractTeraBoxSessionKey(url: String): String? {
        val trimmed = url.trim()
        val lower = trimmed.lowercase()
        if (!("terabox" in lower || "1024tera" in lower)) return null
        if (!("/api/streaming" in lower || "/share/streaming" in lower)) return null
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val params = parsed.rawQuery.orEmpty().split('&').associate { pair ->
            pair.substringBefore('=').lowercase() to pair.substringAfter('=', "")
        }
        val fid = params["fid"]?.takeIf { it.isNotBlank() }
            ?: params["fs_id"]?.takeIf { it.isNotBlank() }
            ?: params["shareid"]?.takeIf { it.isNotBlank() }
            ?: params["uk"]?.takeIf { it.isNotBlank() }
            ?: return null
        val hostBase = parsed.host.orEmpty().lowercase().removePrefix("www.")
        return "terabox://$hostBase/$fid"
    }

    fun extractTeraBoxQualityLabel(url: String): String? {
        val m = Regex("""M3U8_(?:AUTO|FLV)_(\d+)""", RegexOption.IGNORE_CASE).find(url)
            ?: return null
        val res = m.groupValues[1]
        return if (res.isNotEmpty()) "${res}p" else null
    }

    fun classifyMediaUrl(
        url: String,
        pageHost: String = "",
        contentType: String? = null
    ): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("blob:")) return "Playing Video"
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null

        // O(1) slice to bypass static assets before any URI parsing.
        val qIdx = lower.indexOf('?')
        val hIdx = lower.indexOf('#')
        val cutIdx = minOf(if (qIdx >= 0) qIdx else lower.length, if (hIdx >= 0) hIdx else lower.length)
        val slashIdx = lower.lastIndexOf('/', cutIdx - 1)
        val dotIdx = lower.lastIndexOf('.', cutIdx - 1)
        val quickExt = if (dotIdx > slashIdx && dotIdx >= 0) lower.substring(dotIdx + 1, cutIdx) else ""
        if (quickExt in STATIC_ASSET_EXTS) return null

        for (noise in IGNORED_URL_FRAGMENTS) {
            if (noise in lower) return null
        }

        if (isLikelyMediaSegmentUrl(trimmed)) return "Segment"

        val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        when {
            mime == "application/vnd.apple.mpegurl" || mime == "application/x-mpegurl" -> return "Stream"
            mime == "application/dash+xml" -> return "Stream"
            mime == "video/mp2t" -> return "Segment"
            mime.startsWith("video/") -> return "Video"
        }

        val cleanPath = lower.substring(0, cutIdx)
        val lastSeg = if (slashIdx >= 0) cleanPath.substring(slashIdx + 1) else cleanPath
        if (quickExt == "ts" && (lastSeg.endsWith(".main.ts") || lastSeg.endsWith(".chunk.ts") || "static" in cleanPath)) {
            return null
        }

        return when {
            quickExt == "m3u8" || ".m3u8?" in lower || "format=m3u8" in lower -> "Stream"
            quickExt == "mpd" || ".mpd?" in lower || "format=mpd" in lower -> "Stream"
            quickExt in VIDEO_EXTS -> "Video"
            quickExt == "ts" || quickExt == "m4s" -> "Segment"
            "googlevideo.com/videoplayback" in lower &&
                ("mime=video" in lower || "mime%3dvideo" in lower) -> "Video"
            ("/dlink" in lower) && ("m3u8" !in lower) -> "Video"
            isTeraBoxDomainHost(pageHost) || isTeraBoxDomainHost(runCatching { URI(url).host.orEmpty() }.getOrDefault("")) ->
                if ("/api/streaming" in lower || "/share/streaming" in lower) "Stream" else null
            else -> null
        }
    }

    fun normalizeMediaUrlKey(url: String): String {
        val trimmed = url.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed
        val query = parsed.rawQuery ?: return trimmed
        val filtered = query.split('&')
            .filter { pair ->
                val name = pair.substringBefore('=').lowercase()
                name.isNotEmpty() && name !in EPHEMERAL_MEDIA_PARAMS
            }
            .sorted()
        val rebuiltQuery = if (filtered.isEmpty()) null else filtered.joinToString("&")
        return URI(
            parsed.scheme,
            parsed.authority,
            parsed.path,
            rebuiltQuery,
            null
        ).toString()
    }

    fun extractYouTubeVideoId(url: String): String? {
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val host = parsed.host?.lowercase().orEmpty()
        if (!isYouTubeDomainHost(host)) {
            return null
        }
        if (host == "youtu.be" || host.endsWith(".youtu.be")) {
            return parsed.path?.trim('/')?.substringBefore('/')?.takeIf { it.length in 8..16 }
        }
        val query = parsed.rawQuery.orEmpty()
        for (pair in query.split('&')) {
            val k = pair.substringBefore('=')
            val v = pair.substringAfter('=', "")
            if (k == "v" && v.length in 8..16) return v
        }
        val path = parsed.path.orEmpty()
        for (prefix in listOf("/shorts/", "/embed/", "/live/", "/v/")) {
            if (path.startsWith(prefix)) {
                return path.removePrefix(prefix).substringBefore('/').takeIf { it.length in 8..16 }
            }
        }
        return null
    }

    /** Expensive HTML crawling is reserved for pages that look media-related (skipping SPA shells like TeraBox). */
    fun shouldAutoDeepExtract(pageUrl: String): Boolean {
        val lower = pageUrl.lowercase()
        val host = runCatching { URI(pageUrl).host.orEmpty().lowercase() }.getOrDefault("")
        if (isTeraBoxDomainHost(host)) return false
        return isYouTubeDomainHost(host) ||
            AUTO_EXTRACT_PATH_REGEX.containsMatchIn(lower)
    }

    fun parseHlsMasterVariants(baseUrl: String, playlistText: String): List<MediaVariant> {
        if ("#EXTM3U" !in playlistText || "#EXT-X-STREAM-INF:" !in playlistText) return emptyList()
        val audioGroups = LinkedHashMap<String, String>()
        val audioGroupRegex = AUDIO_GROUP_REGEX
        val uriRegex = HLS_URI_REGEX
        val bwRegex = HLS_BW_REGEX
        val resRegex = HLS_RES_REGEX
        val audioAttrRegex = HLS_AUDIO_ATTR_REGEX

        for (raw in playlistText.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-MEDIA:") && "TYPE=AUDIO" in line.uppercase()) {
                val grp = audioGroupRegex.find(line)?.groupValues?.getOrNull(1)
                val uri = uriRegex.find(line)?.groupValues?.getOrNull(1)
                if (!grp.isNullOrBlank() && !uri.isNullOrBlank() && grp !in audioGroups) {
                    audioGroups[grp] = resolveRelativeUrl(baseUrl, uri)
                }
            }
        }

        val variants = ArrayList<MediaVariant>()
        var pendingBw: Long? = null
        var pendingRes = ""
        var pendingAudio = ""
        for (raw in playlistText.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                pendingBw = bwRegex.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                pendingRes = resRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                val audioGroup = audioAttrRegex.find(line)?.groupValues?.getOrNull(1)
                pendingAudio = if (audioGroup != null) audioGroups[audioGroup].orEmpty() else ""
            } else if (pendingBw != null && line.isNotEmpty() && !line.startsWith("#")) {
                val height = pendingRes.substringAfter('x', "").toIntOrNull()
                val label = when {
                    height != null -> "${height}p"
                    pendingBw > 0L -> "${(pendingBw / 1000L).coerceAtLeast(1)}k"
                    else -> "Stream"
                }
                variants.add(
                    MediaVariant(
                        label = label,
                        url = resolveRelativeUrl(baseUrl, line),
                        bandwidth = pendingBw,
                        resolution = pendingRes,
                        audioUrl = pendingAudio
                    )
                )
                pendingBw = null
                pendingRes = ""
                pendingAudio = ""
            }
        }
        return variants
            .distinctBy { it.url }
            .sortedByDescending { it.bandwidth }
    }

    fun parseYouTubePlayerJson(jsonText: String, pageUrl: String = ""): List<DetectedMediaItem> {
        val root = JsonLite.parseObjectOrNull(jsonText) ?: return emptyList()
        val videoDetails = root.obj("videoDetails")
        val microTitle = videoDetails?.str("title").orEmpty().ifBlank { "YouTube Video" }
        val durationSec = videoDetails?.str("lengthSeconds")?.toIntOrNull()
            ?: videoDetails?.longOrNull("lengthSeconds")?.toInt()
            ?: 0
        val thumbs = videoDetails?.obj("thumbnail")?.arr("thumbnails")
        val thumbUrl = thumbs?.lastOrNull()?.objOrNull()?.str("url").orEmpty()

        val sd = root.obj("streamingData") ?: return emptyList()
        val out = ArrayList<DetectedMediaItem>()

        val hlsUrl = sd.str("hlsManifestUrl").orEmpty().trim()
        if (hlsUrl.startsWith("http")) {
            out.add(
                DetectedMediaItem(
                    url = hlsUrl,
                    title = microTitle,
                    sourceType = "Stream",
                    pageUrl = pageUrl,
                    mimeType = "application/x-mpegurl",
                    qualityLabel = "HLS Auto",
                    durationSec = durationSec,
                    thumbnailUrl = thumbUrl,
                    isPlayableInApp = true
                )
            )
        }

        val muxedVariants = ArrayList<MediaVariant>()
        sd.arr("formats")?.forEach { elem ->
            val fmt = elem as? Map<*, *> ?: return@forEach
            val u = fmt.str("url").orEmpty().trim()
            if (!u.startsWith("http")) return@forEach
            val w = fmt.intOrNull("width") ?: 0
            val h = fmt.intOrNull("height") ?: 0
            val quality = fmt.str("qualityLabel").orEmpty().ifBlank { if (h > 0) "${h}p" else "MP4" }
            val res = if (w > 0 && h > 0) "${w}x${h}" else ""
            val bw = fmt.longOrNull("bitrate") ?: 0L
            muxedVariants.add(MediaVariant(label = quality, url = u, bandwidth = bw, resolution = res))
        }

        val adaptiveList = sd.arr("adaptiveFormats").orEmpty().mapNotNull { it as? Map<*, *> }
        val bestAudio = adaptiveList
            .filter { fmt ->
                val mime = fmt.str("mimeType").orEmpty().lowercase()
                val u = fmt.str("url").orEmpty()
                u.startsWith("http") && mime.startsWith("audio/mp4")
            }
            .maxByOrNull { it.longOrNull("bitrate") ?: 0L }
            ?: adaptiveList
                .filter { fmt ->
                    val mime = fmt.str("mimeType").orEmpty().lowercase()
                    val u = fmt.str("url").orEmpty()
                    u.startsWith("http") && mime.startsWith("audio/")
                }
                .maxByOrNull { it.longOrNull("bitrate") ?: 0L }
        val bestAudioUrl = bestAudio?.str("url").orEmpty()

        val dualVariants = ArrayList<MediaVariant>()
        if (bestAudioUrl.isNotBlank()) {
            adaptiveList
                .filter { fmt ->
                    val mime = fmt.str("mimeType").orEmpty().lowercase()
                    val u = fmt.str("url").orEmpty()
                    u.startsWith("http") && mime.startsWith("video/mp4")
                }
                .sortedByDescending { (it.intOrNull("height") ?: 0) * 10_000_000L + (it.longOrNull("bitrate") ?: 0L) }
                .forEach { fmt ->
                    val u = fmt.str("url").orEmpty()
                    val w = fmt.intOrNull("width") ?: 0
                    val h = fmt.intOrNull("height") ?: 0
                    val label = fmt.str("qualityLabel").orEmpty().ifBlank { if (h > 0) "${h}p" else "HD" }
                    val res = if (w > 0 && h > 0) "${w}x${h}" else ""
                    val bw = fmt.longOrNull("bitrate") ?: 0L
                    if (dualVariants.none { it.label == label }) {
                        dualVariants.add(
                            MediaVariant(
                                label = label,
                                url = u,
                                bandwidth = bw,
                                resolution = res,
                                audioUrl = bestAudioUrl
                            )
                        )
                    }
                }
        }

        val preferredDual = dualVariants.firstOrNull { (it.resolution.substringAfter('x', "0").toIntOrNull() ?: 0) <= 1080 }
            ?: dualVariants.firstOrNull()
        if (preferredDual != null) {
            out.add(
                DetectedMediaItem(
                    url = preferredDual.url,
                    audioUrl = preferredDual.audioUrl,
                    title = microTitle,
                    sourceType = "Dual HD",
                    pageUrl = pageUrl,
                    mimeType = "video/mp4",
                    resolution = preferredDual.resolution,
                    qualityLabel = preferredDual.label,
                    variants = (dualVariants + muxedVariants).distinctBy { "${it.label}|${it.url}" },
                    durationSec = durationSec,
                    thumbnailUrl = thumbUrl,
                    isPlayableInApp = true
                )
            )
        } else if (muxedVariants.isNotEmpty()) {
            val topMuxed = muxedVariants.maxByOrNull { it.bandwidth } ?: muxedVariants.first()
            out.add(
                DetectedMediaItem(
                    url = topMuxed.url,
                    title = microTitle,
                    sourceType = "Video",
                    pageUrl = pageUrl,
                    mimeType = "video/mp4",
                    resolution = topMuxed.resolution,
                    qualityLabel = topMuxed.label,
                    variants = muxedVariants,
                    durationSec = durationSec,
                    thumbnailUrl = thumbUrl,
                    isPlayableInApp = true
                )
            )
        }
        return out
    }

    data class ExtractionResult(
        val media: List<DetectedMediaItem>,
        val embedUrls: List<String>
    )

    fun extractFromHtml(html: String, baseUrl: String, allowLoopback: Boolean = false): ExtractionResult {
        if (html.isBlank()) return ExtractionResult(emptyList(), emptyList())
        val items = ArrayList<DetectedMediaItem>()
        val embedUrls = LinkedHashSet<String>()
        val pageHost = runCatching { URI(baseUrl).host.orEmpty() }.getOrDefault("")
        val pageTitle = TITLE_REGEX
            .find(html)?.groupValues?.getOrNull(1)
            ?.replace(WHITESPACE_REGEX, " ")
            ?.trim()
            ?.take(80)
            .orEmpty()
        val ogPoster = extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image")
            ?: ""

        // 1. YouTube embedded player JSON
        val ytPlayerJson = extractBalancedJsonAfter(html, "ytInitialPlayerResponse")
        if (ytPlayerJson != null) {
            items.addAll(parseYouTubePlayerJson(ytPlayerJson, baseUrl))
        }

        // 2. Meta tags & JSON-LD VideoObject
        for (prop in listOf("og:video", "og:video:url", "og:video:secure_url", "twitter:player:stream")) {
            val raw = extractMetaContent(html, prop)?.let { unescapeUrl(it) } ?: continue
            val resolved = resolveRelativeUrl(baseUrl, raw)
            val kind = classifyMediaUrl(resolved, pageHost) ?: "Video"
            if (isUsefulMediaUrl(resolved)) {
                items.add(
                    DetectedMediaItem(
                        url = resolved,
                        title = pageTitle.ifBlank { "Page Video" },
                        sourceType = kind,
                        pageUrl = baseUrl,
                        thumbnailUrl = ogPoster
                    )
                )
            }
        }

        JSON_LD_REGEX.findAll(html).forEach { m ->
            val block = m.groupValues[1].trim()
            val parsed = JsonLite.parseAnyOrNull(block)
            if (parsed != null) {
                collectJsonLdVideos(parsed, baseUrl, pageTitle, ogPoster, pageHost, items)
            }
        }

        // 3. TeraBox, Instagram/social & cloud JSON configs (m3u8, dlink, video_url, video_versions, play_url)
        val decodedHtml = unescapeUrl(html).replace("&amp;", "&")
        CLOUD_URL_REGEX.findAll(decodedHtml).forEach { m ->
            val candidate = m.value.trimEnd(',', ';', ')', ']')
            val kind = classifyMediaUrl(candidate, pageHost)
            if (kind != null && kind != "Segment") {
                items.add(
                    DetectedMediaItem(
                        url = candidate,
                        title = pageTitle.ifBlank { "Extracted Media" },
                        sourceType = kind,
                        pageUrl = baseUrl,
                        thumbnailUrl = ogPoster
                    )
                )
            }
        }

        // 4. HTML attributes (src, data-src, data-hls, data-mp4, data-video-url)
        MEDIA_ATTR_REGEX.findAll(decodedHtml).forEach { m ->
            val raw = unescapeUrl(m.groupValues[1])
            val resolved = resolveRelativeUrl(baseUrl, raw)
            val kind = classifyMediaUrl(resolved, pageHost)
            if (kind != null && kind != "Segment") {
                items.add(
                    DetectedMediaItem(
                        url = resolved,
                        title = pageTitle.ifBlank { "Embedded Media" },
                        sourceType = kind,
                        pageUrl = baseUrl,
                        thumbnailUrl = ogPoster
                    )
                )
            }
        }

        // 5. Base64 atob('...') payloads hiding media URLs
        ATOB_REGEX.findAll(html).forEach { m ->
            val decoded = runCatching {
                String(Base64.getDecoder().decode(m.groupValues[1]), Charsets.UTF_8)
            }.getOrNull().orEmpty()
            CLOUD_URL_REGEX.findAll(unescapeUrl(decoded)).forEach { hit ->
                val kind = classifyMediaUrl(hit.value, pageHost)
                if (kind != null && kind != "Segment") {
                    items.add(
                        DetectedMediaItem(
                            url = hit.value,
                            title = pageTitle.ifBlank { "Decoded Media" },
                            sourceType = kind,
                            pageUrl = baseUrl,
                            thumbnailUrl = ogPoster
                        )
                    )
                }
            }
        }

        // 6. Cross-origin iframe embeds
        IFRAME_SRC_REGEX.findAll(html).forEach { m ->
            val raw = unescapeUrl(m.groupValues[1])
            if (raw.startsWith("http", ignoreCase = true) || raw.startsWith("//")) {
                val resolved = resolveRelativeUrl(baseUrl, raw)
                val embedHost = runCatching { URI(resolved).host.orEmpty().lowercase() }.getOrDefault("")
                if (embedHost.isNotEmpty() &&
                    !embedHost.endsWith("doubleclick.net") &&
                    !embedHost.endsWith("googlesyndication.com") &&
                    (allowLoopback || !isBlockedLocalHost(embedHost))
                ) {
                    embedUrls.add(resolved)
                }
            }
        }

        // 7. Honest DRM indicator when no clear playable stream was found
        if (items.isEmpty()) {
            val lower = html.lowercase()
            if ("com.widevine.alpha" in lower || "requestmediakeysystemaccess" in lower) {
                items.add(
                    DetectedMediaItem(
                        url = baseUrl,
                        title = pageTitle.ifBlank { "Protected Stream" },
                        sourceType = "DRM Protected",
                        pageUrl = baseUrl,
                        isPlayableInApp = false,
                        statusNote = "Widevine DRM stream cannot be downloaded"
                    )
                )
            }
        }

        val deduped = items
            .distinctBy { "${it.sourceType}|${normalizeMediaUrlKey(it.url)}" }
        return ExtractionResult(deduped, embedUrls.toList())
    }

    fun fetchDeepMedia(
        pageUrl: String,
        userAgent: String = "",
        referer: String = "",
        cookie: String = "",
        maxEmbedDepth: Int = 2,
        allowLoopback: Boolean = false
    ): List<DetectedMediaItem> {
        val collected = ArrayList<DetectedMediaItem>()
        val headers = LinkedHashMap<String, String>()
        if (userAgent.isNotBlank()) headers["User-Agent"] = userAgent
        if (referer.isNotBlank()) headers["Referer"] = referer
        if (cookie.isNotBlank()) headers["Cookie"] = cookie
        headers["Accept"] = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
        headers["Accept-Language"] = "en-US,en;q=0.9"

        val ytId = extractYouTubeVideoId(pageUrl)
        if (ytId != null) {
            collected.addAll(fetchYouTubeInnerTube(ytId, pageUrl, userAgent, cookie))
        }

        val visited = HashSet<String>()
        fun crawl(url: String, ref: String, depth: Int) {
            if (!visited.add(url)) return
            val targetHost = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
            if (!allowLoopback && isBlockedLocalHost(targetHost)) return
            val reqHeaders = sanitizeHeadersForOrigin(url, pageUrl, headers) + mapOf("Referer" to ref)
            val html = httpGetText(url, reqHeaders, timeoutMs = 8000, allowLoopback = allowLoopback) ?: return
            val res = extractFromHtml(html, url, allowLoopback = allowLoopback)
            val replayHeaders = filterReplayableHeaders(sanitizeHeadersForOrigin(url, pageUrl, headers))
            collected.addAll(
                res.media.map {
                    if (it.capturedHeaders.isEmpty()) it.copy(capturedHeaders = sanitizeHeadersForOrigin(it.url, pageUrl, replayHeaders)) else it
                }
            )
            if (depth < maxEmbedDepth) {
                res.embedUrls.take(4).forEach { iframeUrl ->
                    crawl(iframeUrl, url, depth + 1)
                }
            }
        }
        crawl(pageUrl, referer.ifBlank { pageUrl }, depth = 0)
        return collected.distinctBy { "${it.sourceType}|${normalizeMediaUrlKey(it.url)}" }
    }

    /**
     * Heavier, user-invoked extraction for hostile video pages. It retries the
     * page with browser identities that commonly expose different player
     * configurations, then merges the results by media session.
     */
    fun fetchAggressiveMedia(
        pageUrl: String,
        userAgent: String = "",
        referer: String = "",
        cookie: String = "",
        maxEmbedDepth: Int = 2
    ): List<DetectedMediaItem> {
        val desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val mobileUa = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        val agents = linkedSetOf<String>().apply {
            userAgent.takeIf { it.isNotBlank() }?.let(::add)
            add(desktopUa)
            add(mobileUa)
        }
        val collected = agents.flatMap { agent ->
            fetchDeepMedia(
                pageUrl = pageUrl,
                userAgent = agent,
                referer = referer,
                cookie = cookie,
                maxEmbedDepth = maxEmbedDepth
            )
        }
        return collected.distinctBy { "${it.sourceType}|${mediaSessionKey(it.url)}" }
    }

    private fun fetchYouTubeInnerTube(
        videoId: String,
        pageUrl: String,
        userAgent: String,
        cookie: String
    ): List<DetectedMediaItem> {
        val rawHost = runCatching { URI(pageUrl).host.orEmpty().lowercase() }.getOrDefault("m.youtube.com")
        val host = if (isYouTubeDomainHost(rawHost)) rawHost else "m.youtube.com"
        val endpoint = "https://$host/youtubei/v1/player?prettyPrint=false"
        val bodies = listOf(
            """{"videoId":"$videoId","context":{"client":{"clientName":"IOS","clientVersion":"19.45.4","deviceModel":"iPhone16,2","hl":"en","gl":"US"}}}""",
            """{"videoId":"$videoId","context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.60.19","deviceModel":"Quest 3","hl":"en","gl":"US"}}}"""
        )
        for (payload in bodies) {
            val reqHeaders = LinkedHashMap<String, String>().apply {
                put("Content-Type", "application/json")
                if (userAgent.isNotBlank()) put("User-Agent", userAgent)
                if (cookie.isNotBlank()) put("Cookie", cookie)
                put("Origin", "https://$host")
                put("Referer", pageUrl)
            }
            val resp = httpPostText(endpoint, payload, reqHeaders, timeoutMs = 8000) ?: continue
            val parsed = parseYouTubePlayerJson(resp, pageUrl)
            if (parsed.isNotEmpty()) {
                return parsed.map { it.copy(capturedHeaders = mapOf("Referer" to "https://www.youtube.com/", "Origin" to "https://www.youtube.com")) }
            }
        }
        return emptyList()
    }

    internal fun resolveRelativeUrl(baseUrl: String, target: String): String {
        val clean = target.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith("//")) {
            val scheme = runCatching { URI(baseUrl).scheme }.getOrNull().orEmpty().ifBlank { "https" }
            return "$scheme:$clean"
        }
        return runCatching { URI(baseUrl).resolve(clean).toString() }.getOrDefault(clean)
    }

    private fun unescapeUrl(raw: String): String =
        raw.replace("\\u002F", "/", ignoreCase = true)
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\/", "/")
            .replace("&amp;", "&")
            .trim()

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val escaped = Regex.escape(propertyName)
        val r1 = Regex(
            """<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        r1.find(html)?.groupValues?.getOrNull(1)?.let { return it }
        val r2 = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$escaped["']""",
            RegexOption.IGNORE_CASE
        )
        return r2.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractBalancedJsonAfter(text: String, marker: String): String? {
        val idx = text.indexOf(marker)
        if (idx < 0) return null
        val braceStart = text.indexOf('{', idx)
        if (braceStart < 0) return null
        var depth = 0
        var inStr = false
        var esc = false
        for (i in braceStart until text.length) {
            val ch = text[i]
            if (inStr) {
                if (esc) {
                    esc = false
                } else if (ch == '\\') {
                    esc = true
                } else if (ch == '"') {
                    inStr = false
                }
            } else {
                when (ch) {
                    '"' -> inStr = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return text.substring(braceStart, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun collectJsonLdVideos(
        node: Any?,
        baseUrl: String,
        fallbackTitle: String,
        fallbackPoster: String,
        pageHost: String,
        out: MutableList<DetectedMediaItem>
    ) {
        when (node) {
            is List<*> -> node.forEach { collectJsonLdVideos(it, baseUrl, fallbackTitle, fallbackPoster, pageHost, out) }
            is Map<*, *> -> {
                val title = node.str("name").orEmpty().ifBlank { fallbackTitle.ifBlank { "Page Video" } }
                val thumb = node.str("thumbnailUrl").orEmpty().ifBlank { fallbackPoster }
                for (key in listOf("contentUrl", "embedUrl")) {
                    val raw = node.str(key)?.let(::unescapeUrl) ?: continue
                    val resolved = resolveRelativeUrl(baseUrl, raw)
                    val kind = classifyMediaUrl(resolved, pageHost) ?: if (key == "contentUrl") "Video" else null
                    if (kind != null && isUsefulMediaUrl(resolved)) {
                        out.add(
                            DetectedMediaItem(
                                url = resolved,
                                title = title,
                                sourceType = kind,
                                pageUrl = baseUrl,
                                thumbnailUrl = thumb
                            )
                        )
                    }
                }
                node.values.forEach { child ->
                    if (child is Map<*, *> || child is List<*>) {
                        collectJsonLdVideos(child, baseUrl, title, thumb, pageHost, out)
                    }
                }
            }
        }
    }

    private fun httpGetText(
        url: String,
        headers: Map<String, String>,
        timeoutMs: Int,
        allowLoopback: Boolean = false
    ): String? = runCatching {
        var currentUrl = url
        var redirects = 0
        while (true) {
            val parsed = URL(currentUrl)
            val proto = parsed.protocol.lowercase()
            if ((proto != "http" && proto != "https") || (!allowLoopback && isBlockedLocalHost(parsed.host))) return null
            val safeHeaders = sanitizeHeadersForOrigin(currentUrl, url, headers)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                safeHeaders.forEach { (k, v) -> if (v.isNotBlank()) setRequestProperty(k, v) }
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location").orEmpty().trim()
                    if (loc.isEmpty() || ++redirects > 5) return null
                    currentUrl = URL(parsed, loc).toString()
                    continue
                }
                if (code !in 200..299) return null
                return conn.inputStream.use { input ->
                    val buf = ByteArrayOutputStream()
                    val chunk = ByteArray(16 * 1024)
                    var total = 0
                    while (total < 1_500_000) {
                        val n = input.read(chunk)
                        if (n <= 0) break
                        buf.write(chunk, 0, n)
                        total += n
                    }
                    buf.toString(Charsets.UTF_8.name())
                }
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()

    private fun httpPostText(url: String, body: String, headers: Map<String, String>, timeoutMs: Int): String? = runCatching {
        val parsed = URL(url)
        val proto = parsed.protocol.lowercase()
        if ((proto != "http" && proto != "https") || isBlockedLocalHost(parsed.host)) return null
        val conn = (parsed.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            headers.forEach { (k, v) -> if (v.isNotBlank()) setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val buf = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (total < 1_500_000) {
                    val n = input.read(chunk)
                    if (n <= 0) break
                    buf.write(chunk, 0, n)
                    total += n
                }
                buf.toString(Charsets.UTF_8.name())
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

private fun Map<*, *>.str(key: String): String? = (this[key] as? String)?.takeIf { it.isNotBlank() }
private fun Map<*, *>.obj(key: String): Map<*, *>? = this[key] as? Map<*, *>
private fun Map<*, *>.arr(key: String): List<*>? = this[key] as? List<*>
private fun Any?.objOrNull(): Map<*, *>? = this as? Map<*, *>
private fun Map<*, *>.longOrNull(key: String): Long? = when (val v = this[key]) {
    is Number -> v.toLong()
    is String -> v.toLongOrNull()
    else -> null
}
private fun Map<*, *>.intOrNull(key: String): Int? = longOrNull(key)?.toInt()

/**
 * Tiny dependency-free recursive-descent JSON reader so JVM tests run cleanly without org.json stubs.
 */
private class JsonLite(private val reader: StringReader) {
    private var lookahead: Int = reader.read()

    companion object {
        fun parseObjectOrNull(text: String): Map<*, *>? =
            runCatching { JsonLite(StringReader(text)).parseValue() as? Map<*, *> }.getOrNull()

        fun parseAnyOrNull(text: String): Any? =
            runCatching { JsonLite(StringReader(text)).parseValue() }.getOrNull()
    }

    private fun skipWs() {
        while (lookahead == ' '.code || lookahead == '\n'.code || lookahead == '\r'.code || lookahead == '\t'.code) {
            lookahead = reader.read()
        }
    }

    private fun nextChar(): Char {
        val c = lookahead.toChar()
        lookahead = reader.read()
        return c
    }

    fun parseValue(): Any? {
        skipWs()
        return when (lookahead) {
            '{'.code -> parseObject()
            '['.code -> parseArray()
            '"'.code -> parseString()
            't'.code, 'f'.code -> parseBoolean()
            'n'.code -> {
                repeat(4) { nextChar() }
                null
            }
            '-'.code, in '0'.code..'9'.code -> parseNumber()
            else -> null
        }
    }

    private fun parseObject(): Map<String, Any?> {
        nextChar() // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (lookahead == '}'.code) {
            nextChar()
            return map
        }
        while (lookahead != -1) {
            skipWs()
            if (lookahead != '"'.code) break
            val k = parseString()
            skipWs()
            if (lookahead == ':'.code) nextChar()
            val v = parseValue()
            map[k] = v
            skipWs()
            if (lookahead == ','.code) {
                nextChar()
            } else {
                if (lookahead == '}'.code) nextChar()
                break
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        nextChar() // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (lookahead == ']'.code) {
            nextChar()
            return list
        }
        while (lookahead != -1) {
            list.add(parseValue())
            skipWs()
            if (lookahead == ','.code) {
                nextChar()
            } else {
                if (lookahead == ']'.code) nextChar()
                break
            }
        }
        return list
    }

    private fun parseString(): String {
        nextChar() // '"'
        val sb = StringBuilder()
        while (lookahead != -1) {
            val ch = nextChar()
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    val esc = nextChar()
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = CharArray(4) { nextChar() }
                            val code = String(hex).toIntOrNull(16)
                            if (code != null) sb.append(code.toChar())
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun parseBoolean(): Boolean {
        val sb = StringBuilder()
        while (lookahead in 'a'.code..'z'.code) sb.append(nextChar())
        return sb.toString() == "true"
    }

    private fun parseNumber(): Number {
        val sb = StringBuilder()
        while (lookahead != -1) {
            val ch = lookahead.toChar()
            if (ch in '0'..'9' || ch == '-' || ch == '+' || ch == '.' || ch == 'e' || ch == 'E') {
                sb.append(nextChar())
            } else {
                break
            }
        }
        val raw = sb.toString()
        return if ('.' in raw || 'e' in raw || 'E' in raw) {
            raw.toDoubleOrNull() ?: 0.0
        } else {
            raw.toLongOrNull() ?: 0L
        }
    }
}
