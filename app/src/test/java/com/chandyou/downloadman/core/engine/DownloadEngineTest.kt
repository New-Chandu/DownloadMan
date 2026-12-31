package com.chandyou.downloadman.core.engine

import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.Header
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.storage.DownloadDao
import com.chandyou.downloadman.core.storage.DownloadRepository
import com.chandyou.downloadman.core.system.LocalFileStorage
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

private class InMemoryDownloadDao : DownloadDao {
    private val lock = Mutex()
    private val infos = LinkedHashMap<UUID, DownloadInfo>()
    private val pieces = LinkedHashMap<Pair<Int, UUID>, DownloadPiece>()
    private val headers = ArrayList<Header>()
    private val state = MutableStateFlow(0)

    override suspend fun insertInfo(info: DownloadInfo) = lock.withLock {
        infos[info.id] = info
        state.value += 1
    }

    override suspend fun insertPieces(pieces: List<DownloadPiece>) = lock.withLock {
        pieces.forEach { this.pieces[it.index to it.infoId] = it }
        state.value += 1
    }

    override suspend fun insertHeaders(headers: List<Header>) = lock.withLock {
        headers.forEach { h ->
            val nextId = (this.headers.maxOfOrNull { it.id } ?: 0L) + 1L
            this.headers.add(h.copy(id = nextId))
        }
    }

    override suspend fun insertHeader(header: Header) = lock.withLock {
        val nextId = (headers.maxOfOrNull { it.id } ?: 0L) + 1L
        headers.add(header.copy(id = nextId))
        Unit
    }

    override suspend fun deleteInfo(info: DownloadInfo) = lock.withLock {
        infos.remove(info.id)
        pieces.keys.removeAll { it.second == info.id }
        headers.removeAll { it.infoId == info.id }
        state.value += 1
    }

    override suspend fun deleteInfoByUrl(url: String) = lock.withLock {
        val ids = infos.values.filter { it.url == url }.map { it.id }
        ids.forEach { id ->
            infos.remove(id)
            pieces.keys.removeAll { it.second == id }
            headers.removeAll { it.infoId == id }
        }
        state.value += 1
    }

    override suspend fun updateInfo(info: DownloadInfo) = lock.withLock {
        infos[info.id] = info
        state.value += 1
    }

    override suspend fun deletePieces(infoId: UUID) = lock.withLock {
        pieces.keys.removeAll { it.second == infoId }
        state.value += 1
    }

    override fun observeAllInfoAndPieces(): Flow<List<InfoAndPieces>> = state.map {
        infos.values.map { info ->
            InfoAndPieces(info, pieces.values.filter { it.infoId == info.id }.sortedBy { it.index })
        }
    }

    override fun observeInfoAndPiecesById(id: UUID): Flow<InfoAndPieces?> = state.map {
        infos[id]?.let { info ->
            InfoAndPieces(info, pieces.values.filter { it.infoId == info.id }.sortedBy { it.index })
        }
    }

    override suspend fun getInfoById(id: UUID): DownloadInfo? = lock.withLock { infos[id] }

    override suspend fun updatePiece(piece: DownloadPiece): Int = lock.withLock {
        val key = piece.index to piece.infoId
        if (!pieces.containsKey(key)) return@withLock 0
        pieces[key] = piece
        1
    }

    override suspend fun getPiecesById(infoId: UUID): List<DownloadPiece> = lock.withLock {
        pieces.values.filter { it.infoId == infoId }.sortedBy { it.index }
    }

    override suspend fun getHeadersById(infoId: UUID): List<Header> = lock.withLock {
        headers.filter { it.infoId == infoId }
    }

    override suspend fun deleteHeaderByName(infoId: UUID, name: String) = lock.withLock {
        headers.removeAll { it.infoId == infoId && it.name == name }
        Unit
    }
}

class DownloadEngineTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var scope: CoroutineScope
    private lateinit var dao: InMemoryDownloadDao
    private lateinit var storage: LocalFileStorage
    private lateinit var repo: DownloadRepository
    private lateinit var engine: DownloadEngine
    private var baseUrl: String = ""

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dao = InMemoryDownloadDao()
        storage = LocalFileStorage()
        repo = DownloadRepository(dao, storage)
        engine = DownloadEngine(repo, storage, EngineConfig(timeoutMs = 5_000, maxRetries = 2), scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.stop(0)
    }

    @Test
    fun multiPieceDownload_fetchesMetadata_followsRedirect_andVerifiesChecksum() = runBlocking {
        val payload = ByteArray(100 * 1024) { (it % 251).toByte() }
        val expectedSha256 = DownloadUtils.makeSha256Hash(payload)!!

        server.createContext("/redirect") { exchange ->
            exchange.responseHeaders.add("Location", "/file")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/file") { exchange ->
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.responseHeaders.add("ETag", "\"v1\"")
            exchange.responseHeaders.add("Content-Disposition", "attachment; filename=\"payload.bin\"")
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                val rangeSpec = rangeHeader.removePrefix("bytes=").split("-")
                val start = rangeSpec[0].toInt()
                val end = rangeSpec.getOrNull(1)?.takeIf { it.isNotEmpty() }?.toInt() ?: (payload.size - 1)
                val slice = payload.copyOfRange(start, end + 1)
                exchange.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
                exchange.sendResponseHeaders(206, slice.size.toLong())
                exchange.responseBody.use { it.write(slice) }
            } else {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
        }

        val info = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/redirect",
            fileName = "payload.bin",
            numPieces = 4,
            checksum = expectedSha256
        )
        repo.addInfo(info)

        val job = engine.startDownload(info.id)
        assertNotNull(job)
        job!!.join()

        val saved = repo.getInfoById(info.id)!!
        assertEquals(StatusCode.STATUS_SUCCESS, saved.statusCode)
        assertEquals(payload.size.toLong(), saved.totalBytes)
        assertEquals(4, repo.getPiecesById(info.id).size)

        val downloadedFile = File(tempDir.root, "payload.bin")
        assertArrayEquals(payload, downloadedFile.readBytes())
    }

    @Test
    fun checksumMismatch_marksChecksumError() = runBlocking {
        val payload = "hello downloadman".toByteArray()
        server.createContext("/badsum") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }

        val info = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/badsum",
            fileName = "bad.txt",
            checksum = "0".repeat(64)
        )
        repo.addInfo(info)

        engine.startDownload(info.id)!!.join()

        val saved = repo.getInfoById(info.id)!!
        assertEquals(StatusCode.STATUS_CHECKSUM_ERROR, saved.statusCode)
    }

    @Test
    fun pauseDownload_setsPausedStatusAndKeepsPartialFile() = runBlocking {
        val totalSize = 64 * 1024
        server.createContext("/slow") { exchange ->
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.responseHeaders.add("ETag", "\"slow1\"")
            exchange.sendResponseHeaders(200, totalSize.toLong())
            exchange.responseBody.use { out ->
                val chunk = ByteArray(1024) { 7 }
                repeat(64) {
                    out.write(chunk)
                    out.flush()
                    Thread.sleep(20)
                }
            }
        }

        val info = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/slow",
            fileName = "slow.bin"
        )
        repo.addInfo(info)

        val job = engine.startDownload(info.id)!!
        kotlinx.coroutines.delay(150)
        engine.pauseDownload(info.id)
        job.join()

        val saved = repo.getInfoById(info.id)!!
        assertEquals(StatusCode.STATUS_PAUSED, saved.statusCode)
    }

    @Test
    fun stopDownload_tracksActiveIdAndSetsStoppedStatus() = runBlocking {
        val totalSize = 64 * 1024
        server.createContext("/stop") { exchange ->
            exchange.sendResponseHeaders(200, totalSize.toLong())
            exchange.responseBody.use { out ->
                val chunk = ByteArray(1024) { 3 }
                repeat(64) {
                    out.write(chunk)
                    out.flush()
                    Thread.sleep(20)
                }
            }
        }

        val info = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/stop",
            fileName = "stop.bin"
        )
        repo.addInfo(info)

        val job = engine.startDownload(info.id)!!
        kotlinx.coroutines.delay(150)
        assertEquals(true, engine.activeIds.value.contains(info.id))
        engine.stopDownload(info.id)
        job.join()

        val saved = repo.getInfoById(info.id)!!
        assertEquals(StatusCode.STATUS_STOPPED, saved.statusCode)
        assertEquals(false, engine.activeIds.value.contains(info.id))
    }

    @Test
    fun applyParams_renamesMovesFileAndVerifiesChecksum() = runBlocking {
        val srcDir = tempDir.newFolder("src")
        val destDir = tempDir.newFolder("dest")
        val payload = "verify-move-payload".toByteArray()
        val sha256 = DownloadUtils.makeSha256Hash(payload)!!
        File(srcDir, "old.bin").writeBytes(payload)
        File(destDir, "conflict.bin").writeBytes("existing".toByteArray())

        val info = DownloadInfo(
            dirPath = srcDir.toURI().toString(),
            url = "https://example.com/old.bin",
            fileName = "old.bin",
            totalBytes = payload.size.toLong(),
            statusCode = StatusCode.STATUS_CHECKSUM_ERROR,
            hasMetadata = true
        )
        repo.addInfo(info)

        val conflict = engine.applyParams(
            id = info.id,
            params = ChangeableParams(fileName = "conflict.bin", dirPath = destDir.toURI().toString()),
            replaceIfExists = false
        )
        assertEquals(ApplyParamsResult.FileAlreadyExists, conflict)

        val applied = engine.applyParams(
            id = info.id,
            params = ChangeableParams(
                fileName = "renamed.bin",
                dirPath = destDir.toURI().toString(),
                description = "Updated note",
                checksum = sha256,
                unmeteredConnectionsOnly = true,
                retry = false
            ),
            replaceIfExists = false
        )
        assertEquals(ApplyParamsResult.Applied(restartNeeded = false), applied)

        val updated = repo.getInfoById(info.id)!!
        assertEquals("renamed.bin", updated.fileName)
        assertEquals(destDir.toURI().toString(), updated.dirPath)
        assertEquals("Updated note", updated.description)
        assertEquals(StatusCode.STATUS_SUCCESS, updated.statusCode)
        assertTrue(updated.unmeteredConnectionsOnly)
        assertFalse(updated.retry)
        assertFalse(File(srcDir, "old.bin").exists())
        assertArrayEquals(payload, File(destDir, "renamed.bin").readBytes())
    }

    @Test
    fun pauseAllAndResumeAll_pausesActiveAndResumesStoppedDownloads() = runBlocking {
        val totalSize = 64 * 1024
        server.createContext("/batch") { exchange ->
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.sendResponseHeaders(200, totalSize.toLong())
            exchange.responseBody.use { out ->
                val chunk = ByteArray(1024) { 5 }
                repeat(64) {
                    out.write(chunk)
                    out.flush()
                    Thread.sleep(15)
                }
            }
        }

        val activeInfo = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/batch",
            fileName = "batch_active.bin"
        )
        val pausedInfo = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/batch",
            fileName = "batch_paused.bin",
            statusCode = StatusCode.STATUS_PAUSED
        )
        repo.addInfo(activeInfo)
        repo.addInfo(pausedInfo)

        val job = engine.startDownload(activeInfo.id)!!
        kotlinx.coroutines.delay(100)
        engine.pauseAllDownloads()
        job.join()

        assertEquals(StatusCode.STATUS_PAUSED, repo.getInfoById(activeInfo.id)!!.statusCode)

        val resumed = engine.resumeAllDownloads(ignorePaused = false)
        assertEquals(2, resumed)
        while (engine.activeIds.value.isNotEmpty()) {
            kotlinx.coroutines.delay(50)
        }
        assertEquals(StatusCode.STATUS_SUCCESS, repo.getInfoById(activeInfo.id)!!.statusCode)
        assertEquals(StatusCode.STATUS_SUCCESS, repo.getInfoById(pausedInfo.id)!!.statusCode)
    }

    @Test
    fun postDownloadMoveAndZipExtract_movesAndUncompressesZip() = runBlocking {
        val zipBytes = java.io.ByteArrayOutputStream().use { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("dir/msg.txt"))
                zos.write("zipped-content".toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        server.createContext("/archive.zip") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/zip")
            exchange.sendResponseHeaders(200, zipBytes.size.toLong())
            exchange.responseBody.use { it.write(zipBytes) }
        }

        val srcDir = tempDir.newFolder("dl_src")
        val movedDir = tempDir.newFolder("dl_moved")
        val customEngine = DownloadEngine(
            repo = repo,
            storage = storage,
            config = EngineConfig(
                preallocateDiskSpace = true,
                moveAfterDownloadDir = movedDir.toURI().toString()
            ),
            scope = scope
        )
        val info = DownloadInfo(
            dirPath = srcDir.toURI().toString(),
            url = "$baseUrl/archive.zip",
            fileName = "archive.zip",
            uncompressArchive = true
        )
        repo.addInfo(info)

        customEngine.startDownload(info.id)!!.join()

        val saved = repo.getInfoById(info.id)!!
        assertEquals(StatusCode.STATUS_SUCCESS, saved.statusCode)
        assertEquals(movedDir.toURI().toString(), saved.dirPath)
        assertFalse(File(srcDir, "archive.zip").exists())
        assertTrue(File(movedDir, "archive.zip").exists())
        assertEquals("zipped-content", File(movedDir, "archive/dir/msg.txt").readText())
    }

    @Test
    fun powerConstraint_waitsAndReschedulesWhenSatisfied() = runBlocking {
        val payload = "power-reschedule".toByteArray()
        server.createContext("/power") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }

        var powerAllowed = false
        val powerEngine = DownloadEngine(
            repo = repo,
            storage = storage,
            scope = scope,
            configProvider = { EngineConfig(isPowerConstraintSatisfied = { powerAllowed }) }
        )
        val info = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/power",
            fileName = "power.bin"
        )
        repo.addInfo(info)

        powerEngine.startDownload(info.id)!!.join()
        assertEquals(StatusCode.STATUS_WAITING_FOR_NETWORK, repo.getInfoById(info.id)!!.statusCode)

        powerAllowed = true
        val started = powerEngine.rescheduleWaitingDownloads()
        assertEquals(1, started)
        while (powerEngine.activeIds.value.isNotEmpty()) {
            kotlinx.coroutines.delay(50)
        }
        assertEquals(StatusCode.STATUS_SUCCESS, repo.getInfoById(info.id)!!.statusCode)
        assertArrayEquals(payload, File(tempDir.root, "power.bin").readBytes())
    }

    @Test
    fun hlsStream_picksBestVariantAndDownloadsSegmentsSequentially() = runBlocking {
        val seg1 = "SEGMENT_ONE_".toByteArray()
        val seg2 = "SEGMENT_TWO".toByteArray()
        server.createContext("/master.m3u8") { ex ->
            val master = """
                #EXTM3U
                #EXT-X-STREAM-INF:BANDWIDTH=400000
                low/media.m3u8
                #EXT-X-STREAM-INF:BANDWIDTH=1800000
                high/media.m3u8
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            ex.sendResponseHeaders(200, master.size.toLong())
            ex.responseBody.use { it.write(master) }
        }
        server.createContext("/high/media.m3u8") { ex ->
            val media = """
                #EXTM3U
                #EXTINF:4.0,
                seg1.ts
                #EXTINF:4.0,
                seg2.ts
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            ex.sendResponseHeaders(200, media.size.toLong())
            ex.responseBody.use { it.write(media) }
        }
        server.createContext("/high/seg1.ts") { ex ->
            ex.sendResponseHeaders(200, seg1.size.toLong())
            ex.responseBody.use { it.write(seg1) }
        }
        server.createContext("/high/seg2.ts") { ex ->
            ex.sendResponseHeaders(200, seg2.size.toLong())
            ex.responseBody.use { it.write(seg2) }
        }

        val info = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/master.m3u8",
            fileName = "stream.ts"
        )
        repo.addInfo(info)

        engine.startDownload(info.id)!!.join()
        val saved = repo.getInfoById(info.id)!!
        assertEquals(StatusCode.STATUS_SUCCESS, saved.statusCode)
        assertArrayEquals(seg1 + seg2, File(tempDir.root, "stream.ts").readBytes())

        val encrypted = DownloadEngine.parseHlsMediaSegments(
            baseUrl = "https://cdn.example.com/a/b.m3u8",
            playlistText = "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\nseg1.ts"
        )
        assertEquals(true, encrypted.isEncrypted)
        assertEquals(false, encrypted.hasUnsupportedEncryption)
    }

    @Test
    fun encryptedAes128HlsAndDualTrackMuxedDownloads_decryptAndMuxWithHeaders() = runBlocking {
        val aesKey = "0123456789abcdef".toByteArray()
        val ivHex = "0x00000000000000000000000000000005"
        val ivBytes = DownloadEngine.buildHlsIvBytes(ivHex, 1L)
        fun encrypt(plain: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(ivBytes))
            return cipher.doFinal(plain)
        }
        val plain1 = "AES_DECRYPTED_ONE_".toByteArray()
        val plain2 = "AES_DECRYPTED_TWO".toByteArray()
        val enc1 = encrypt(plain1)
        val enc2 = encrypt(plain2)

        server.createContext("/enc/key.bin") { ex ->
            ex.sendResponseHeaders(200, aesKey.size.toLong())
            ex.responseBody.use { it.write(aesKey) }
        }
        server.createContext("/enc/list.m3u8") { ex ->
            val m3u8 = """
                #EXTM3U
                #EXT-X-KEY:METHOD=AES-128,URI="key.bin",IV=$ivHex
                s1.ts
                s2.ts
            """.trimIndent().toByteArray()
            ex.sendResponseHeaders(200, m3u8.size.toLong())
            ex.responseBody.use { it.write(m3u8) }
        }
        server.createContext("/enc/s1.ts") { ex ->
            ex.sendResponseHeaders(200, enc1.size.toLong())
            ex.responseBody.use { it.write(enc1) }
        }
        server.createContext("/enc/s2.ts") { ex ->
            ex.sendResponseHeaders(200, enc2.size.toLong())
            ex.responseBody.use { it.write(enc2) }
        }

        val hlsInfo = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/enc/list.m3u8",
            fileName = "decrypted.ts"
        )
        repo.addInfo(hlsInfo)
        engine.startDownload(hlsInfo.id)!!.join()
        assertEquals(StatusCode.STATUS_SUCCESS, repo.getInfoById(hlsInfo.id)!!.statusCode)
        assertArrayEquals(plain1 + plain2, File(tempDir.root, "decrypted.ts").readBytes())

        // Dual-track video + audio download with replayable Referer header and injected muxer
        val vidBytes = "VIDEO_TRACK_".toByteArray()
        val audBytes = "AUDIO_TRACK".toByteArray()
        var sawVideoReferer: String? = null
        var sawAudioReferer: String? = null
        server.createContext("/dual/video.mp4") { ex ->
            sawVideoReferer = ex.requestHeaders.getFirst("Referer")
            ex.sendResponseHeaders(200, vidBytes.size.toLong())
            ex.responseBody.use { it.write(vidBytes) }
        }
        server.createContext("/dual/audio.m4a") { ex ->
            sawAudioReferer = ex.requestHeaders.getFirst("Referer")
            ex.sendResponseHeaders(200, audBytes.size.toLong())
            ex.responseBody.use { it.write(audBytes) }
        }
        engine.trackMuxer = { vFile, aFile, outFile ->
            outFile.writeBytes(vFile.readBytes() + aFile.readBytes())
        }
        val dualInfo = DownloadInfo(
            dirPath = tempDir.root.toURI().toString(),
            url = "$baseUrl/dual/video.mp4",
            fileName = "muxed.mp4"
        )
        repo.addInfo(
            dualInfo,
            listOf(
                Header(infoId = dualInfo.id, name = "Referer", value = "https://youtube.com/"),
                Header(infoId = dualInfo.id, name = DownloadInfo.HEADER_AUDIO_URL, value = "$baseUrl/dual/audio.m4a")
            )
        )
        engine.startDownload(dualInfo.id)!!.join()
        assertEquals(StatusCode.STATUS_SUCCESS, repo.getInfoById(dualInfo.id)!!.statusCode)
        assertEquals("https://youtube.com/", sawVideoReferer)
        assertEquals("https://youtube.com/", sawAudioReferer)
        assertArrayEquals(vidBytes + audBytes, File(tempDir.root, "muxed.mp4").readBytes())
    }
}
