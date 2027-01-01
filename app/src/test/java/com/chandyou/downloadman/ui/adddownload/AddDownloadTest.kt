package com.chandyou.downloadman.ui.adddownload

import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.network.HttpClient
import com.chandyou.downloadman.core.network.HttpStatusException
import com.chandyou.downloadman.core.system.LocalFileStorage
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class AddDownloadTest {

    private lateinit var server: HttpServer
    private var baseUrl: String = ""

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
    fun validateAndNormalizeAddInput_checksUrlFilenameAndChecksum() {
        assertEquals(
            null to ValidationError.EMPTY_URL,
            validateAndNormalizeAddInput("   ", "file.zip", "", false)
        )
        assertEquals(
            null to ValidationError.INVALID_URL,
            validateAndNormalizeAddInput("ftp://example.com/a.zip", "a.zip", "", false)
        )
        assertEquals(
            null to ValidationError.EMPTY_FILENAME,
            validateAndNormalizeAddInput("example.com/a.zip", "  ", "", false)
        )
        assertEquals(
            null to ValidationError.INVALID_CHECKSUM,
            validateAndNormalizeAddInput("example.com/a.zip", "a.zip", "not-a-hash", false)
        )

        val validMd5 = "d1531b1622de54fe3a0187c3344600e9"
        val (normalized, err) = validateAndNormalizeAddInput("example.com/a.zip", "a.zip", validMd5, false)
        assertEquals("http://example.com/a.zip", normalized)
        assertNull(err)
    }

    @Test
    fun clampPieceCount_respectsPartialSupportAndSize() {
        assertEquals(1, clampPieceCount(8, 1024L, partialSupport = false))
        assertEquals(1, clampPieceCount(8, -1L, partialSupport = true))
        assertEquals(3, clampPieceCount(8, 3L, partialSupport = true))
        assertEquals(128, DownloadInfo.MAX_PIECES)
        assertEquals(16, clampPieceCount(999, 1_000_000L, partialSupport = true, maxThreads = 16))
        assertEquals(64, clampPieceCount(999, 1_000_000L, partialSupport = true, maxThreads = 64))
        assertEquals(DownloadInfo.MAX_PIECES, clampPieceCount(999, 1_000_000L, partialSupport = true))
        assertEquals(6, clampPieceCount(6, 1024L, partialSupport = true))
    }

    @Test
    fun probeMetadata_extractsRedirectedUrlFilenameLengthAndRanges() = runBlocking {
        server.createContext("/start") { exchange ->
            exchange.responseHeaders.add("Location", "/archive")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/archive") { exchange ->
            exchange.responseHeaders.add("Content-Disposition", "attachment; filename=\"bundle.tar.gz\"")
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.responseHeaders.add("ETag", "\"etag-42\"")
            val data = ByteArray(2048) { 1 }
            exchange.sendResponseHeaders(200, data.size.toLong())
            exchange.responseBody.use { it.write(data) }
        }
        server.createContext("/missing") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }

        val storage = LocalFileStorage()
        val probed = HttpClient.probeMetadata("$baseUrl/start", storage)
        assertEquals("$baseUrl/archive", probed.finalUrl)
        assertEquals("bundle.tar.gz", probed.fileName)
        assertEquals(2048L, probed.totalBytes)
        assertTrue(probed.partialSupport)
        assertEquals("\"etag-42\"", probed.eTag)

        var got404 = false
        try {
            HttpClient.probeMetadata("$baseUrl/missing", storage)
        } catch (e: HttpStatusException) {
            got404 = (e.code == 404)
        }
        assertTrue(got404)
    }

    @Test
    fun isAutoFetchEligibleUrl_acceptsCompleteHttpUrlsAndRejectsPartials() {
        assertFalse(isAutoFetchEligibleUrl(""))
        assertFalse(isAutoFetchEligibleUrl("   "))
        assertFalse(isAutoFetchEligibleUrl("example.com/file.zip"))
        assertFalse(isAutoFetchEligibleUrl("https://"))
        assertFalse(isAutoFetchEligibleUrl("https://ex"))
        assertFalse(isAutoFetchEligibleUrl("https://example."))
        assertFalse(isAutoFetchEligibleUrl("ftp://example.com/file.zip"))
        assertTrue(isAutoFetchEligibleUrl("https://example.com/file.zip"))
        assertTrue(isAutoFetchEligibleUrl("  http://cdn.example.org/video.mp4?token=123  "))
    }
}
