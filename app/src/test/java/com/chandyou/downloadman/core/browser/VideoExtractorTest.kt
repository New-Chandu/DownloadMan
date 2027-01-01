package com.chandyou.downloadman.core.browser

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Base64

class VideoExtractorTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun parseYouTubePlayerJson_extractsHlsDualHdAndMuxedVariants() {
        val json = """
            {
              "videoDetails": {
                "videoId": "abc123XYZ99",
                "title": "Sample 4K Video",
                "lengthSeconds": "245",
                "thumbnail": {
                  "thumbnails": [
                    {"url": "https://i.ytimg.com/vi/abc123XYZ99/hqdefault.jpg"}
                  ]
                }
              },
              "streamingData": {
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8",
                "formats": [
                  {"itag": 18, "url": "https://r1.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4", "width": 640, "height": 360, "qualityLabel": "360p", "bitrate": 500000}
                ],
                "adaptiveFormats": [
                  {"itag": 137, "mimeType": "video/mp4; codecs=\"avc1.640028\"", "url": "https://r1.googlevideo.com/videoplayback?itag=137", "width": 1920, "height": 1080, "qualityLabel": "1080p", "bitrate": 4200000},
                  {"itag": 136, "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "url": "https://r1.googlevideo.com/videoplayback?itag=136", "width": 1280, "height": 720, "qualityLabel": "720p", "bitrate": 2100000},
                  {"itag": 140, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://r1.googlevideo.com/videoplayback?itag=140", "bitrate": 128000}
                ]
              }
            }
        """.trimIndent()

        val items = VideoExtractor.parseYouTubePlayerJson(json, "https://m.youtube.com/watch?v=abc123XYZ99")
        assertEquals(2, items.size)

        val hls = items.first { it.sourceType == "Stream" }
        assertEquals("Sample 4K Video", hls.title)
        assertEquals(245, hls.durationSec)

        val dual = items.first { it.sourceType == "Dual HD" }
        assertEquals("https://r1.googlevideo.com/videoplayback?itag=137", dual.url)
        assertEquals("https://r1.googlevideo.com/videoplayback?itag=140", dual.audioUrl)
        assertEquals("1920x1080", dual.resolution)
        assertEquals("1080p", dual.qualityLabel)
        assertTrue(dual.variants.any { it.label == "720p" && it.audioUrl.contains("itag=140") })
        assertTrue(dual.variants.any { it.label == "360p" && it.audioUrl.isEmpty() })
    }

    @Test
    fun parseHlsMasterVariants_sortsHighestBandwidthAndBindsAudioGroup() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",NAME="English",URI="audio/eng.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=854x480,AUDIO="aac"
            480/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3500000,RESOLUTION=1920x1080,AUDIO="aac"
            1080/index.m3u8
        """.trimIndent()

        val variants = VideoExtractor.parseHlsMasterVariants("https://cdn.example.com/v/master.m3u8", m3u8)
        assertEquals(2, variants.size)
        assertEquals("1080p", variants[0].label)
        assertEquals("https://cdn.example.com/v/1080/index.m3u8", variants[0].url)
        assertEquals("https://cdn.example.com/v/audio/eng.m3u8", variants[0].audioUrl)
        assertEquals("480p", variants[1].label)
    }

    @Test
    fun extractFromHtmlAndDeepFetch_handlesGatedObfuscationEmbedsAndDrm() {
        val encoded = Base64.getEncoder().encodeToString("https://cdn.example.com/secret/hidden.mp4?tok=9".toByteArray())
        val embedHtml = """
            <html><head><title>Inner Embed</title></head>
            <body><script>var u = atob("$encoded"); var alt = "https:\/\/cdn.example.com\/hls\/master.m3u8";</script></body></html>
        """.trimIndent().toByteArray()

        server.createContext("/embed") { ex ->
            ex.responseHeaders.add("Content-Type", "text/html")
            ex.sendResponseHeaders(200, embedHtml.size.toLong())
            ex.responseBody.use { it.write(embedHtml) }
        }

        val outerHtml = """
            <html><head><title>Outer Page</title></head>
            <body><iframe src="$baseUrl/embed"></iframe></body></html>
        """.trimIndent().toByteArray()
        server.createContext("/watch") { ex ->
            ex.responseHeaders.add("Content-Type", "text/html")
            ex.sendResponseHeaders(200, outerHtml.size.toLong())
            ex.responseBody.use { it.write(outerHtml) }
        }

        val deep = VideoExtractor.fetchDeepMedia("$baseUrl/watch", userAgent = "TestAgent", allowLoopback = true)
        assertTrue(deep.any { it.url == "https://cdn.example.com/secret/hidden.mp4?tok=9" && it.sourceType == "Video" })
        assertTrue(deep.any { it.url == "https://cdn.example.com/hls/master.m3u8" && it.sourceType == "Stream" })

        val drmHtml = "<html><head><title>Locked</title></head><script>navigator.requestMediaKeySystemAccess('com.widevine.alpha',[]);</script></html>"
        val drmRes = VideoExtractor.extractFromHtml(drmHtml, "https://stream.example.com/watch")
        assertEquals(1, drmRes.media.size)
        assertFalse(drmRes.media.first().isPlayableInApp)
        assertEquals("DRM Protected", drmRes.media.first().sourceType)
    }

    @Test
    fun classifyMediaUrlAndHeaders_rejectsNoiseAndPreservesAuthHeaders() {
        assertEquals("Video", VideoExtractor.classifyMediaUrl("https://cdn.example.com/movie.mp4?token=1", "example.com"))
        assertEquals("Stream", VideoExtractor.classifyMediaUrl("https://www.terabox.com/share/streaming?uk=1", "terabox.com"))
        assertNull(VideoExtractor.classifyMediaUrl("https://www.google.com/search?q=movie.mp4", "google.com"))
        assertNull(VideoExtractor.classifyMediaUrl("https://r1.googlevideo.com/videoplayback?mime=video%2Fmp4&ump=1", "youtube.com"))
        assertNull(VideoExtractor.classifyMediaUrl("https://cdn.example.com/assets/chunk.main.ts", "example.com"))

        val filtered = VideoExtractor.filterReplayableHeaders(
            mapOf("Referer" to "https://terabox.com/", "Origin" to "https://terabox.com", "Range" to "bytes=0-100", "Host" to "cdn.example.com")
        )
        assertEquals("https://terabox.com/", filtered["Referer"])
        assertEquals("https://terabox.com", filtered["Origin"])
        assertNull(filtered["Range"])
        assertNull(filtered["Host"])
    }

    @Test
    fun segmentUrls_promoteToStableCloudStreamEndpoint() {
        val segment = "https://www.terabox.com/api/streaming?uk=7&start=30&end=60"

        assertTrue(VideoExtractor.isLikelyMediaSegmentUrl(segment))
        assertEquals(
            "https://www.terabox.com/api/streaming?uk=7",
            VideoExtractor.canonicalizeSegmentUrl(segment)
        )
        assertEquals(
            "Stream",
            VideoExtractor.classifyMediaUrl(VideoExtractor.canonicalizeSegmentUrl(segment)!!, "terabox.com")
        )

        val rangedMp4 = "https://cdn.example.com/movie.mp4?start=0&end=30"
        assertTrue(VideoExtractor.isLikelyMediaSegmentUrl(rangedMp4))
        assertEquals("https://cdn.example.com/movie.mp4", VideoExtractor.canonicalizeSegmentUrl(rangedMp4))
    }

    @Test
    fun byteRangeMetaChunks_classifyAsSingleSessionAndHtmlExtractsUnescapedReelsUrl() {
        val chunkA = "https://scontent.cdninstagram.com/v/t50/reel.mp4?bytestart=0&byteend=65535&oh=abc"
        val chunkB = "https://scontent.cdninstagram.com/v/t50/reel.mp4?bytestart=65536&byteend=131071&oh=abc"
        assertEquals("Segment", VideoExtractor.classifyMediaUrl(chunkA, "instagram.com"))
        assertNull(VideoExtractor.canonicalizeSegmentUrl(chunkA))
        assertEquals(VideoExtractor.mediaSessionKey(chunkA), VideoExtractor.mediaSessionKey(chunkB))

        val igHtml = """
            <html><head><title>Reel</title></head><body>
            <script>{"video_versions":[{"url":"https:\/\/scontent.cdninstagram.com\/v\/t50\/full_reel.mp4?_nc_ht=scontent&amp;oh=xyz"}]}</script>
            </body></html>
        """.trimIndent()
        val parsed = VideoExtractor.extractFromHtml(igHtml, "https://www.instagram.com/reel/abc/")
        assertEquals(1, parsed.media.size)
        assertEquals("https://scontent.cdninstagram.com/v/t50/full_reel.mp4?_nc_ht=scontent&oh=xyz", parsed.media.first().url)
    }

    @Test
    fun teraboxStreams_groupByFileIdExtractQualityAndSeparateDlinkVideo() {
        val tb480 = "https://www.terabox.com/api/streaming?uk=7&fid=999&type=M3U8_AUTO_480"
        val tb720 = "https://www.terabox.com/api/streaming?uk=7&fid=999&type=M3U8_AUTO_720"
        assertEquals(VideoExtractor.mediaSessionKey(tb480), VideoExtractor.mediaSessionKey(tb720))
        assertEquals("480p", VideoExtractor.extractTeraBoxQualityLabel(tb480))
        assertEquals("720p", VideoExtractor.extractTeraBoxQualityLabel(tb720))
        assertEquals("Video", VideoExtractor.classifyMediaUrl("https://d.terabox.com/dlink?fid=999", "terabox.com"))
        assertFalse(VideoExtractor.shouldAutoDeepExtract("https://www.terabox.com/s/1abc"))
        assertNull(VideoExtractor.classifyMediaUrl("https://cdn.example.com/bundle.js?v=123", "example.com"))
    }

    @Test
    fun securityHelpers_blockSsrfAndSpoofedHostsAndStripCrossOriginAuth() {
        assertTrue(VideoExtractor.isBlockedLocalHost("localhost"))
        assertTrue(VideoExtractor.isBlockedLocalHost("127.0.0.1"))
        assertTrue(VideoExtractor.isBlockedLocalHost("169.254.169.254"))
        assertTrue(VideoExtractor.isBlockedLocalHost("192.168.1.10"))
        assertTrue(VideoExtractor.isBlockedLocalHost("10.0.0.5"))
        assertTrue(VideoExtractor.isBlockedLocalHost("172.16.4.2"))
        assertTrue(VideoExtractor.isBlockedLocalHost("::1"))
        assertFalse(VideoExtractor.isBlockedLocalHost("cdn.example.com"))

        // Spoofed substring hosts must never match YouTube.
        assertNull(VideoExtractor.extractYouTubeVideoId("https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", VideoExtractor.extractYouTubeVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))

        val authHeaders = mapOf(
            "Cookie" to "sid=secret",
            "Authorization" to "Bearer abc",
            "Referer" to "https://site.example/page"
        )
        val crossOrigin = VideoExtractor.sanitizeHeadersForOrigin(
            targetUrl = "https://cdn.other.net/video.mp4",
            sourcePageUrl = "https://site.example/page",
            headers = authHeaders
        )
        assertFalse(crossOrigin.containsKey("Cookie"))
        assertFalse(crossOrigin.containsKey("Authorization"))
        assertEquals("https://site.example/page", crossOrigin["Referer"])

        val sameSite = VideoExtractor.sanitizeHeadersForOrigin(
            targetUrl = "https://media.site.example/video.mp4",
            sourcePageUrl = "https://www.site.example/page",
            headers = authHeaders
        )
        assertEquals("sid=secret", sameSite["Cookie"])
        assertEquals("Bearer abc", sameSite["Authorization"])
    }

    @Test
    fun isValidPlayableMedia_rejectsInvalidUnplayableAndSegments() {
        assertTrue(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "https://cdn.example.com/movie.mp4", title = "Movie", sourceType = "Video")
            )
        )
        assertTrue(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "http://cdn.example.com/stream/master.m3u8", title = "Stream", sourceType = "Stream")
            )
        )
        assertFalse(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "blob:https://example.com/1234", title = "Blob", sourceType = "Video")
            )
        )
        assertFalse(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "https://cdn.example.com/chunk.mp4", title = "Chunk", sourceType = "Segment")
            )
        )
        assertFalse(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "https://cdn.example.com/locked.mpd", title = "Locked", sourceType = "DRM Protected", isPlayableInApp = false)
            )
        )
        assertFalse(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "file:///sdcard/video.mp4", title = "Local", sourceType = "Video")
            )
        )
        assertFalse(
            VideoExtractor.isValidPlayableMedia(
                DetectedMediaItem(url = "   ", title = "Empty", sourceType = "Video")
            )
        )
    }
}
