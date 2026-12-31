package com.chandyou.downloadman.core.engine

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.chandyou.downloadman.core.archive.ArchiveExtractor
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.Header
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.network.HttpClient
import com.chandyou.downloadman.core.network.TooManyRedirectsException
import com.chandyou.downloadman.core.storage.DownloadRepository
import com.chandyou.downloadman.core.system.DownloadFileStorage
import com.chandyou.downloadman.core.utils.DownloadUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EngineConfig(
    val timeoutMs: Int = 20_000,
    val maxRetries: Int = 3,
    val speedLimitKbps: Int = 0,
    val maxActiveDownloads: Int = 3,
    val deleteFileIfError: Boolean = true,
    val preallocateDiskSpace: Boolean = false,
    val moveAfterDownloadDir: String? = null,
    val isNetworkAvailable: (unmeteredOnly: Boolean) -> Boolean = { true },
    val isPowerConstraintSatisfied: () -> Boolean = { true },
    val cookieProvider: (String) -> String? = { null },
    val onPostProcessError: (id: UUID, fileName: String, message: String, isUncompress: Boolean) -> Unit = { _, _, _, _ -> }
)

data class ChangeableParams(
    val url: String? = null,
    val fileName: String? = null,
    val dirPath: String? = null,
    val description: String? = null,
    val unmeteredConnectionsOnly: Boolean? = null,
    val retry: Boolean? = null,
    val checksum: String? = null
)

sealed interface ApplyParamsResult {
    data class Applied(val restartNeeded: Boolean) : ApplyParamsResult
    data object FileAlreadyExists : ApplyParamsResult
    data class Error(val message: String) : ApplyParamsResult
}

private enum class CancelReason { PAUSE, STOP, WAIT_CONSTRAINTS }

private class PieceFailure(
    val statusCode: Int,
    val message: String? = null,
    val retryAfterSec: Long = 0L
)

class DownloadEngine(
    private val repo: DownloadRepository,
    private val storage: DownloadFileStorage,
    private val config: EngineConfig = EngineConfig(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val configProvider: () -> EngineConfig = { config }
) {
    private val activeJobs = ConcurrentHashMap<UUID, Job>()
    private val cancelReasons = ConcurrentHashMap<UUID, CancelReason>()
    private val pendingQueue = ConcurrentLinkedQueue<UUID>()

    internal var trackMuxer: (File, File, File) -> Unit = Companion::muxAudioVideoMp4

    private val _activeIds = MutableStateFlow<Set<UUID>>(emptySet())
    val activeIds: StateFlow<Set<UUID>> = _activeIds.asStateFlow()

    fun startDownload(infoId: UUID): Job? {
        if (activeJobs.containsKey(infoId)) return activeJobs[infoId]
        val currentConfig = configProvider()
        if (activeJobs.size >= currentConfig.maxActiveDownloads) {
            if (!pendingQueue.contains(infoId)) pendingQueue.add(infoId)
            return null
        }

        cancelReasons.remove(infoId)
        val job = scope.launch {
            try {
                runDownloadTask(infoId)
            } finally {
                withContext(NonCancellable) {
                    activeJobs.remove(infoId)
                    cancelReasons.remove(infoId)
                    _activeIds.value = activeJobs.keys.toSet()
                    scheduleNextFromQueue()
                }
            }
        }
        activeJobs[infoId] = job
        _activeIds.value = activeJobs.keys.toSet()
        return job
    }

    fun pauseDownload(infoId: UUID) {
        cancelReasons[infoId] = CancelReason.PAUSE
        activeJobs[infoId]?.cancel()
    }

    fun stopDownload(infoId: UUID) {
        cancelReasons[infoId] = CancelReason.STOP
        pendingQueue.remove(infoId)
        activeJobs[infoId]?.cancel()
    }

    fun pauseAllDownloads() {
        val queuedIds = mutableListOf<UUID>()
        while (true) {
            val id = pendingQueue.poll() ?: break
            queuedIds.add(id)
        }
        activeJobs.keys.toList().forEach { pauseDownload(it) }
        if (queuedIds.isNotEmpty()) {
            scope.launch {
                queuedIds.forEach { id ->
                    repo.getInfoById(id)?.takeIf { !StatusCode.isStatusCompleted(it.statusCode) }?.let { info ->
                        repo.updateInfo(info.copy(statusCode = StatusCode.STATUS_PAUSED, lastModify = System.currentTimeMillis()))
                    }
                }
            }
        }
    }

    suspend fun resumeAllDownloads(ignorePaused: Boolean = false): Int {
        val candidates = repo.observeAllInfoAndPieces()
            .first()
            .map { it.info }
            .filter { info ->
                info.statusCode == StatusCode.STATUS_STOPPED ||
                    info.statusCode == StatusCode.STATUS_WAITING_FOR_NETWORK ||
                    info.statusCode == StatusCode.STATUS_WAITING_TO_RETRY ||
                    (!ignorePaused && info.statusCode == StatusCode.STATUS_PAUSED)
            }
        candidates.forEach { startDownload(it.id) }
        return candidates.size
    }

    fun stopAllDownloads() {
        pendingQueue.clear()
        activeJobs.keys.toList().forEach { stopDownload(it) }
    }

    fun pauseActiveForConstraints() {
        val cfg = configProvider()
        if (cfg.isPowerConstraintSatisfied()) return
        activeJobs.keys.toList().forEach { id ->
            cancelReasons[id] = CancelReason.WAIT_CONSTRAINTS
            activeJobs[id]?.cancel()
        }
    }

    suspend fun rescheduleWaitingDownloads(): Int {
        val cfg = configProvider()
        if (!cfg.isPowerConstraintSatisfied()) return 0
        val waiting = repo.observeAllInfoAndPieces()
            .first()
            .map { it.info }
            .filter {
                (it.statusCode == StatusCode.STATUS_WAITING_FOR_NETWORK ||
                    it.statusCode == StatusCode.STATUS_WAITING_TO_RETRY) &&
                    cfg.isNetworkAvailable(it.unmeteredConnectionsOnly)
            }
        waiting.forEach { startDownload(it.id) }
        return waiting.size
    }

    suspend fun applyParams(
        id: UUID,
        params: ChangeableParams,
        replaceIfExists: Boolean = false
    ): ApplyParamsResult {
        val wasActive = activeJobs[id]?.isActive == true
        if (wasActive) {
            pauseDownload(id)
            activeJobs[id]?.join()
        }
        val info = repo.getInfoById(id) ?: return ApplyParamsResult.Error("Download not found")
        var updated = info
        var changed = false

        if (params.url != null && params.url != info.url) {
            updated = updated.copy(url = params.url, hasMetadata = false)
            changed = true
        }
        if (params.description != null && params.description != info.description) {
            updated = updated.copy(description = params.description.ifBlank { null })
            changed = true
        }
        if (params.unmeteredConnectionsOnly != null && params.unmeteredConnectionsOnly != info.unmeteredConnectionsOnly) {
            updated = updated.copy(unmeteredConnectionsOnly = params.unmeteredConnectionsOnly)
            changed = true
        }
        if (params.retry != null && params.retry != info.retry) {
            updated = updated.copy(retry = params.retry)
            changed = true
        }
        if (params.checksum != null && params.checksum != info.checksum) {
            val cleanChecksum = params.checksum.trim().ifBlank { null }
            val existingFile = storage.getFileUri(updated.dirPath, updated.fileName)
            updated = if (cleanChecksum != null && existingFile != null && StatusCode.isStatusCompleted(updated.statusCode)) {
                if (verifyChecksum(existingFile, cleanChecksum)) {
                    updated.copy(checksum = cleanChecksum, statusCode = StatusCode.STATUS_SUCCESS, statusMsg = null)
                } else {
                    updated.copy(checksum = cleanChecksum, statusCode = StatusCode.STATUS_CHECKSUM_ERROR, statusMsg = "Checksum verification failed")
                }
            } else {
                updated.copy(checksum = cleanChecksum)
            }
            changed = true
        }

        val targetName = params.fileName ?: updated.fileName
        val targetDir = params.dirPath ?: updated.dirPath
        if (targetName != updated.fileName || targetDir != updated.dirPath) {
            val srcExists = storage.getFileUri(updated.dirPath, updated.fileName) != null
            if (srcExists) {
                try {
                    storage.moveFile(updated.dirPath, updated.fileName, targetDir, targetName, replaceIfExists)
                } catch (_: com.chandyou.downloadman.core.system.FileAlreadyExistsException) {
                    return ApplyParamsResult.FileAlreadyExists
                } catch (e: IOException) {
                    return ApplyParamsResult.Error(e.message ?: "Failed to move file")
                }
            } else if (!replaceIfExists && storage.getFileUri(targetDir, targetName) != null) {
                return ApplyParamsResult.FileAlreadyExists
            }
            updated = updated.copy(fileName = targetName, dirPath = targetDir)
            changed = true
        }

        if (changed) {
            repo.updateInfo(updated.copy(lastModify = System.currentTimeMillis()))
        }
        val restartNeeded = (params.url != null && params.url != info.url) || wasActive
        return ApplyParamsResult.Applied(restartNeeded = restartNeeded)
    }

    private fun scheduleNextFromQueue() {
        val maxActive = configProvider().maxActiveDownloads
        while (activeJobs.size < maxActive) {
            val nextId = pendingQueue.poll() ?: break
            startDownload(nextId)
        }
    }

    private suspend fun runDownloadTask(infoId: UUID) {
        var info = repo.getInfoById(infoId) ?: return
        if (info.statusCode == StatusCode.STATUS_SUCCESS) return

        info = info.copy(
            statusCode = if (info.hasMetadata) StatusCode.STATUS_RUNNING else StatusCode.STATUS_FETCH_METADATA,
            statusMsg = null,
            lastModify = System.currentTimeMillis()
        )
        repo.updateInfo(info)

        try {
            if (!info.hasMetadata) {
                val (updated, failure) = fetchMetadata(info)
                info = updated
                if (failure != null) {
                    finishWithFailure(info, failure)
                    return
                }
            }

            if (!configProvider().isNetworkAvailable(info.unmeteredConnectionsOnly)) {
                finishWithFailure(info, PieceFailure(StatusCode.STATUS_WAITING_FOR_NETWORK))
                return
            }
            if (!configProvider().isPowerConstraintSatisfied()) {
                finishWithFailure(info, PieceFailure(StatusCode.STATUS_WAITING_FOR_NETWORK, "Waiting for power constraints"))
                return
            }

            val filePath = try {
                storage.createFile(info.dirPath, info.fileName, replace = false)
            } catch (e: IOException) {
                finishWithFailure(info, PieceFailure(StatusCode.STATUS_FILE_ERROR, e.message))
                return
            }

            val audioTrackUrl = repo.getHeadersById(info.id)
                .firstOrNull { it.name == DownloadInfo.HEADER_AUDIO_URL }
                ?.value
                ?.takeIf { it.isNotBlank() }

            if (audioTrackUrl != null) {
                val (muxedBytes, muxFailure) = downloadMuxedTracks(info, filePath, audioTrackUrl)
                if (muxFailure != null) {
                    finishWithFailure(info, muxFailure)
                    return
                }
                repo.updateInfo(
                    info.copy(
                        mimeType = "video/mp4",
                        totalBytes = muxedBytes,
                        statusCode = StatusCode.STATUS_SUCCESS,
                        statusMsg = null,
                        lastModify = System.currentTimeMillis()
                    )
                )
                return
            }

            if (isHlsStream(info)) {
                val (hlsBytes, hlsFailure) = downloadHlsStream(info, filePath)
                if (hlsFailure != null) {
                    finishWithFailure(info, hlsFailure)
                    return
                }
                repo.updateInfo(
                    info.copy(
                        mimeType = "video/mp2t",
                        totalBytes = hlsBytes,
                        statusCode = StatusCode.STATUS_SUCCESS,
                        statusMsg = null,
                        lastModify = System.currentTimeMillis()
                    )
                )
                return
            }

            if (info.totalBytes == 0L) {
                repo.updateInfo(
                    info.copy(
                        statusCode = StatusCode.STATUS_SUCCESS,
                        statusMsg = null,
                        lastModify = System.currentTimeMillis()
                    )
                )
                return
            }

            val existingSize = storage.getFileSize(filePath).coerceAtLeast(0L)
            val availBytes = storage.getDirAvailableBytes(info.dirPath)
            if (availBytes != -1L && info.totalBytes > 0L && availBytes < (info.totalBytes - existingSize)) {
                finishWithFailure(
                    info,
                    PieceFailure(StatusCode.STATUS_INSUFFICIENT_SPACE_ERROR, "No space left on device")
                )
                return
            }
            if (configProvider().preallocateDiskSpace && info.totalBytes > 0L && existingSize == 0L) {
                runCatching { storage.preallocateFile(filePath, info.totalBytes) }
            }

            val pieceResults = coroutineScope {
                val pieces = repo.getPiecesById(infoId)
                pieces.map { piece ->
                    async(Dispatchers.IO) { downloadPieceWithRetries(info, piece, filePath) }
                }.awaitAll()
            }

            val refreshedPieces = repo.getPiecesById(infoId)
            val finalFailure = evaluatePiecesResult(info, refreshedPieces, pieceResults)
            if (finalFailure != null) {
                finishWithFailure(info, finalFailure)
                return
            }

            var finalBytes = info.totalBytes
            if (refreshedPieces.size == 1 && finalBytes == -1L && StatusCode.isStatusSuccess(refreshedPieces[0].statusCode)) {
                finalBytes = refreshedPieces[0].curBytes
            }

            var finalStatus = StatusCode.STATUS_SUCCESS
            var finalMsg: String? = null
            var finalDirPath = info.dirPath
            var activeFilePath = filePath
            if (!info.checksum.isNullOrEmpty() && !verifyChecksum(filePath, info.checksum)) {
                finalStatus = StatusCode.STATUS_CHECKSUM_ERROR
                finalMsg = "Checksum verification failed"
            }

            if (finalStatus == StatusCode.STATUS_SUCCESS) {
                val cfg = configProvider()
                val moveDir = cfg.moveAfterDownloadDir?.takeIf { it.isNotBlank() && it != info.dirPath }
                if (moveDir != null) {
                    runCatching {
                        storage.moveFile(
                            srcDir = info.dirPath,
                            srcFileName = info.fileName,
                            destDir = moveDir,
                            destFileName = info.fileName,
                            replace = false
                        )
                        finalDirPath = moveDir
                        activeFilePath = storage.getFileUri(moveDir, info.fileName) ?: activeFilePath
                    }.onFailure { err ->
                        cfg.onPostProcessError(info.id, info.fileName, err.message ?: "Move failed", false)
                    }
                }
                if (info.uncompressArchive && info.fileName.endsWith(".zip", ignoreCase = true)) {
                    runCatching {
                        ArchiveExtractor.extractZip(
                            storage = storage,
                            zipFilePath = activeFilePath,
                            archiveFileName = info.fileName,
                            destDirPath = finalDirPath
                        )
                    }.onFailure { err ->
                        cfg.onPostProcessError(info.id, info.fileName, err.message ?: "Extract failed", true)
                    }
                }
            }

            repo.updateInfo(
                info.copy(
                    dirPath = finalDirPath,
                    totalBytes = finalBytes,
                    statusCode = finalStatus,
                    statusMsg = finalMsg,
                    lastModify = System.currentTimeMillis()
                )
            )
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                val status = when (cancelReasons[infoId]) {
                    CancelReason.PAUSE -> StatusCode.STATUS_PAUSED
                    CancelReason.WAIT_CONSTRAINTS -> StatusCode.STATUS_WAITING_FOR_NETWORK
                    else -> StatusCode.STATUS_STOPPED
                }
                val latest = repo.getInfoById(infoId) ?: info
                repo.updateInfo(
                    latest.copy(
                        statusCode = status,
                        lastModify = System.currentTimeMillis()
                    )
                )
            }
            throw ce
        } catch (t: Throwable) {
            finishWithFailure(info, PieceFailure(StatusCode.STATUS_UNKNOWN_ERROR, t.message))
        }
    }

    private suspend fun fetchMetadata(initialInfo: DownloadInfo): Pair<DownloadInfo, PieceFailure?> {
        var info = initialInfo
        var useReferer = false

        while (true) {
            val currentConfig = configProvider()
            val headers = repo.getHeadersById(info.id)
            try {
                var retryWithReferer = false
                var failure: PieceFailure? = null

                HttpClient.execute(
                    initialUrl = info.url,
                    timeoutMs = currentConfig.timeoutMs,
                    referer = if (useReferer) info.url else null,
                    probeContentRangeIfChunked = true,
                    cookieProvider = currentConfig.cookieProvider,
                    configureConnection = { conn ->
                        applyHttpHeaders(conn, headers, info.userAgent)
                    },
                    onRedirect = { newUrl -> info = info.copy(url = newUrl) },
                    onResponse = { conn, code, message ->
                        when (code) {
                            HttpURLConnection.HTTP_OK,
                            HttpURLConnection.HTTP_PARTIAL -> {
                                val (updated, needsRef) = applyOkMetadata(conn, info, headers, useReferer)
                                info = updated
                                retryWithReferer = needsRef
                            }
                            HttpURLConnection.HTTP_PRECON_FAILED ->
                                failure = PieceFailure(StatusCode.STATUS_CANNOT_RESUME, "Precondition failed")
                            StatusCode.HTTP_UNAVAILABLE ->
                                failure = PieceFailure(
                                    StatusCode.HTTP_UNAVAILABLE,
                                    message,
                                    conn.getHeaderFieldInt("Retry-After", -1).toLong()
                                )
                            StatusCode.HTTP_INTERNAL_ERROR ->
                                failure = PieceFailure(StatusCode.HTTP_INTERNAL_ERROR, message)
                            else ->
                                failure = unhandledHttpFailure(code, message)
                        }
                    }
                )

                if (retryWithReferer && !useReferer) {
                    useReferer = true
                    continue
                }
                return info to failure
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: MalformedURLException) {
                return info to PieceFailure(StatusCode.STATUS_BAD_REQUEST, "Bad URL: ${info.url}")
            } catch (_: TooManyRedirectsException) {
                return info to PieceFailure(StatusCode.STATUS_TOO_MANY_REDIRECTS, "Too many redirects")
            } catch (e: ProtocolException) {
                val status = if (e.message?.startsWith("Unexpected status line") == true) {
                    StatusCode.STATUS_UNHANDLED_HTTP_CODE
                } else {
                    StatusCode.STATUS_HTTP_DATA_ERROR
                }
                return info to PieceFailure(status, e.message)
            } catch (e: IOException) {
                return info to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, e.message)
            }
        }
    }

    private suspend fun applyOkMetadata(
        conn: HttpURLConnection,
        currentInfo: DownloadInfo,
        existingHeaders: List<com.chandyou.downloadman.core.model.Header>,
        usedReferer: Boolean
    ): Pair<DownloadInfo, Boolean> {
        var mimeType = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
        var detectedFileName: String? = null
        if (mimeType == null || mimeType == "application/octet-stream") {
            detectedFileName = DownloadUtils.getHttpFileName(
                storage = storage,
                decodedUrl = conn.url.toString(),
                contentDisposition = conn.getHeaderField("Content-Disposition"),
                contentLocation = conn.getHeaderField("Content-Location"),
                mimeType = null
            )
            val ext = storage.getExtension(detectedFileName)
            if (ext.isNotEmpty()) {
                mimeType = DownloadUtils.mimeFromExtension(ext) ?: mimeType
            }
        }

        val currentRefererEmpty = conn.getHeaderField("Referer").isNullOrEmpty()
        val needsReferer = currentRefererEmpty && DownloadUtils.needsReferer(
            mimeType,
            detectedFileName?.let { storage.getExtension(it) }
        )
        if (needsReferer && !usedReferer) {
            return currentInfo to true
        }
        if (!needsReferer && usedReferer && currentRefererEmpty) {
            if (existingHeaders.none { it.name == "Referer" }) {
                repo.upsertHeader(currentInfo.id, "Referer", currentInfo.url)
            }
        }

        var fileName = currentInfo.fileName
        val finalMime = mimeType ?: currentInfo.mimeType
        if (finalMime != currentInfo.mimeType && storage.getExtension(fileName).isEmpty()) {
            fileName = storage.appendExtension(fileName, finalMime)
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
        val safePieces = if (!partialSupport || totalBytes <= 0L) {
            1
        } else {
            currentInfo.numPieces.coerceIn(1, totalBytes.coerceAtMost(DownloadInfo.MAX_PIECES.toLong()).toInt())
        }

        repo.upsertHeader(currentInfo.id, "ETag", conn.getHeaderField("ETag"))

        val updatedInfo = currentInfo.copy(
            fileName = fileName,
            mimeType = finalMime,
            totalBytes = totalBytes,
            numPieces = safePieces,
            partialSupport = partialSupport,
            hasMetadata = true,
            statusCode = StatusCode.STATUS_RUNNING,
            lastModify = System.currentTimeMillis()
        )
        repo.updateInfo(updatedInfo, rebuildPieces = true)
        return updatedInfo to false
    }

    private suspend fun downloadPieceWithRetries(
        info: DownloadInfo,
        initialPiece: DownloadPiece,
        filePath: String
    ): PieceFailure? {
        var piece = initialPiece
        if (piece.statusCode == StatusCode.STATUS_SUCCESS) return null

        var attempt = 0
        while (true) {
            piece = piece.copy(statusCode = StatusCode.STATUS_RUNNING, statusMsg = null)
            repo.updatePiece(piece)

            val (updatedPiece, failure) = executePieceDownload(info, piece, filePath)
            piece = updatedPiece
            if (failure == null) {
                repo.updatePiece(piece.copy(statusCode = StatusCode.STATUS_SUCCESS, speed = 0L))
                return null
            }

            if (StatusCode.isStatusRetryable(failure.statusCode) && info.retry && attempt < configProvider().maxRetries) {
                attempt++
                repo.updatePiece(piece.copy(statusCode = StatusCode.STATUS_WAITING_TO_RETRY, statusMsg = failure.message))
                delay(500L * attempt)
                continue
            }

            repo.updatePiece(piece.copy(statusCode = failure.statusCode, statusMsg = failure.message, speed = 0L))
            return failure
        }
    }

    private suspend fun executePieceDownload(
        info: DownloadInfo,
        initialPiece: DownloadPiece,
        filePath: String
    ): Pair<DownloadPiece, PieceFailure?> {
        var piece = initialPiece
        if (piece.size == 0L) return piece to null

        val startPos = info.pieceStartPos(piece)
        val endPos = info.pieceEndPos(piece)
        if (!info.partialSupport) {
            piece = piece.copy(curBytes = startPos)
            repo.updatePiece(piece)
        }
        val currentConfig = configProvider()
        if (!currentConfig.isNetworkAvailable(info.unmeteredConnectionsOnly)) {
            return piece to PieceFailure(StatusCode.STATUS_WAITING_FOR_NETWORK)
        }

        val resuming = piece.curBytes != startPos
        val headers = repo.getHeadersById(info.id)
        val eTag = headers.firstOrNull { it.name == "ETag" }?.value

        return try {
            var resultFailure: PieceFailure? = null
            HttpClient.execute(
                initialUrl = info.url,
                timeoutMs = currentConfig.timeoutMs,
                cookieProvider = currentConfig.cookieProvider,
                configureConnection = { conn ->
                    applyHttpHeaders(conn, headers, info.userAgent, skipETag = true)
                    if (resuming && eTag != null) {
                        conn.addRequestProperty("If-Match", eTag)
                    }
                    val range = if (endPos >= 0L) "bytes=${piece.curBytes}-$endPos" else "bytes=${piece.curBytes}-"
                    conn.addRequestProperty("Range", range)
                },
                onResponse = { conn, code, message ->
                    when (code) {
                        HttpURLConnection.HTTP_OK -> {
                            if (startPos != 0L || resuming) {
                                resultFailure = PieceFailure(
                                    StatusCode.STATUS_CANNOT_RESUME,
                                    "Expected partial, received 200 OK"
                                )
                            } else {
                                val (nextPiece, transferFail) = transferStream(conn, piece, endPos, filePath)
                                piece = nextPiece
                                resultFailure = transferFail
                            }
                        }
                        HttpURLConnection.HTTP_PARTIAL -> {
                            val (nextPiece, transferFail) = transferStream(conn, piece, endPos, filePath)
                            piece = nextPiece
                            resultFailure = transferFail
                        }
                        HttpURLConnection.HTTP_PRECON_FAILED ->
                            resultFailure = PieceFailure(StatusCode.STATUS_CANNOT_RESUME, "Precondition failed")
                        StatusCode.HTTP_UNAVAILABLE ->
                            resultFailure = PieceFailure(
                                StatusCode.HTTP_UNAVAILABLE,
                                message,
                                conn.getHeaderFieldInt("Retry-After", -1).toLong()
                            )
                        StatusCode.HTTP_INTERNAL_ERROR ->
                            resultFailure = PieceFailure(StatusCode.HTTP_INTERNAL_ERROR, message)
                        else ->
                            resultFailure = unhandledHttpFailure(code, message)
                    }
                }
            )
            piece to resultFailure
        } catch (ce: CancellationException) {
            withContext(NonCancellable) { repo.updatePiece(piece) }
            throw ce
        } catch (_: MalformedURLException) {
            piece to PieceFailure(StatusCode.STATUS_BAD_REQUEST, "Bad URL: ${info.url}")
        } catch (_: TooManyRedirectsException) {
            piece to PieceFailure(StatusCode.STATUS_TOO_MANY_REDIRECTS, "Too many redirects")
        } catch (_: SocketTimeoutException) {
            piece to PieceFailure(HttpURLConnection.HTTP_GATEWAY_TIMEOUT, "Download timeout")
        } catch (e: ProtocolException) {
            val status = if (e.message?.startsWith("Unexpected status line") == true) {
                StatusCode.STATUS_UNHANDLED_HTTP_CODE
            } else {
                StatusCode.STATUS_HTTP_DATA_ERROR
            }
            piece to PieceFailure(status, e.message)
        } catch (e: IOException) {
            piece to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, e.message)
        }
    }

    private suspend fun transferStream(
        conn: HttpURLConnection,
        initialPiece: DownloadPiece,
        endPos: Long,
        filePath: String
    ): Pair<DownloadPiece, PieceFailure?> = coroutineScope {
        var piece = initialPiece
        val hasLength = piece.size != -1L
        val isConnectionClose = conn.getHeaderField("Connection").equals("close", ignoreCase = true)
        val isChunked = conn.getHeaderField("Transfer-Encoding").equals("chunked", ignoreCase = true)
        if (!(hasLength || isConnectionClose || isChunked)) {
            val contentLength = conn.getHeaderField("Content-Length")?.toLongOrNull()
            if (contentLength != null && piece.index == 0) {
                piece = piece.copy(size = contentLength)
                repo.updatePiece(piece)
            } else {
                return@coroutineScope piece to PieceFailure(
                    StatusCode.STATUS_CANNOT_RESUME,
                    "Can't determine download size"
                )
            }
        }

        val input = try {
            conn.inputStream
        } catch (_: SocketTimeoutException) {
            return@coroutineScope piece to PieceFailure(HttpURLConnection.HTTP_GATEWAY_TIMEOUT, "Download timeout")
        } catch (e: IOException) {
            return@coroutineScope piece to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, e.message)
        }

        val output = try {
            storage.openRandomAccessWrite(filePath, piece.curBytes)
        } catch (e: IOException) {
            runCatching { input.close() }
            return@coroutineScope piece to PieceFailure(StatusCode.STATUS_FILE_ERROR, e.message)
        }

        var lastUpdateBytes = piece.curBytes
        var lastUpdateMs = System.currentTimeMillis()
        var speedSampleStartMs = lastUpdateMs
        var speedSampleBytes = piece.curBytes
        var bandwidthBytes = 0L
        var bandwidthWindowStartMs = lastUpdateMs

        try {
            input.use { stream ->
                output.use { out ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val speedLimitBytes = configProvider().speedLimitKbps * 1024
                        var maxRead = if (speedLimitBytes in 1 until DEFAULT_BUFFER_SIZE) {
                            speedLimitBytes
                        } else {
                            DEFAULT_BUFFER_SIZE
                        }
                        if (piece.size != -1L) {
                            val remaining = (endPos + 1L) - piece.curBytes
                            if (remaining <= 0L) break
                            maxRead = minOf(maxRead.toLong(), remaining).toInt()
                        }

                        val read = try {
                            stream.read(buffer, 0, maxRead)
                        } catch (e: IOException) {
                            return@coroutineScope piece to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, e.message)
                        }
                        if (read == -1) break

                        try {
                            out.write(buffer, 0, read)
                        } catch (e: IOException) {
                            return@coroutineScope piece to PieceFailure(StatusCode.STATUS_FILE_ERROR, e.message)
                        }

                        piece = piece.copy(curBytes = piece.curBytes + read)
                        val now = System.currentTimeMillis()
                        val sampleDelta = now - speedSampleStartMs
                        if (sampleDelta > 500L) {
                            val sampleSpeed = ((piece.curBytes - speedSampleBytes) * 1000L) / sampleDelta
                            val smoothed = if (piece.speed == 0L) sampleSpeed else ((piece.speed * 3L) + sampleSpeed) / 4L
                            piece = piece.copy(speed = smoothed)
                            speedSampleStartMs = now
                            speedSampleBytes = piece.curBytes
                        }

                        val minStep = if (speedLimitBytes in 1 until MIN_PROGRESS_STEP) speedLimitBytes else MIN_PROGRESS_STEP
                        if (piece.curBytes - lastUpdateBytes > minStep && now - lastUpdateMs > MIN_PROGRESS_TIME_MS) {
                            runCatching { out.sync() }
                            if (repo.updatePiece(piece) <= 0) {
                                return@coroutineScope piece to PieceFailure(StatusCode.STATUS_STOPPED, "Download deleted")
                            }
                            lastUpdateBytes = piece.curBytes
                            lastUpdateMs = now
                        }

                        if (piece.size != -1L && piece.curBytes >= endPos + 1L) break

                        if (speedLimitBytes > 0) {
                            bandwidthBytes += read
                            if (bandwidthBytes >= speedLimitBytes) {
                                val elapsed = System.currentTimeMillis() - bandwidthWindowStartMs
                                if (elapsed in 0 until 1000L) {
                                    delay(1000L - elapsed)
                                }
                                bandwidthWindowStartMs = System.currentTimeMillis()
                                bandwidthBytes = 0L
                            }
                        }
                    }

                    if (piece.size != -1L && piece.curBytes != endPos + 1L) {
                        return@coroutineScope piece to PieceFailure(
                            StatusCode.STATUS_HTTP_DATA_ERROR,
                            "Piece length mismatch: found ${piece.curBytes}, expected ${endPos + 1L}"
                        )
                    }
                    out.sync()
                }
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) { repo.updatePiece(piece) }
            throw ce
        }

        piece to null
    }

    private fun evaluatePiecesResult(
        info: DownloadInfo,
        pieces: List<DownloadPiece>,
        failures: List<PieceFailure?>
    ): PieceFailure? {
        if (pieces.isEmpty()) return PieceFailure(StatusCode.STATUS_STOPPED, "Download deleted or missing")
        if (pieces.size != info.numPieces) return PieceFailure(StatusCode.STATUS_UNKNOWN_ERROR, "Some pieces are missing")
        return failures.firstOrNull { it != null }
    }

    private suspend fun finishWithFailure(info: DownloadInfo, failure: PieceFailure) {
        val retryAfterMs = if (failure.statusCode == StatusCode.HTTP_UNAVAILABLE && failure.retryAfterSec > 0L) {
            val clamped = failure.retryAfterSec.coerceIn(
                DownloadInfo.MIN_RETRY_AFTER_SEC,
                DownloadInfo.MAX_RETRY_AFTER_SEC
            )
            (clamped * 1000L).toInt()
        } else {
            info.retryAfter
        }

        repo.updateInfo(
            info.copy(
                statusCode = failure.statusCode,
                statusMsg = failure.message,
                numFailed = if (StatusCode.isStatusError(failure.statusCode)) info.numFailed + 1 else info.numFailed,
                retryAfter = retryAfterMs,
                lastModify = System.currentTimeMillis()
            )
        )

        if (StatusCode.isStatusError(failure.statusCode) && configProvider().deleteFileIfError) {
            storage.getFileUri(info.dirPath, info.fileName)?.let { fileUri ->
                runCatching { storage.deleteFile(fileUri) }
            }
        }
    }

    private fun verifyChecksum(filePath: String, expected: String): Boolean {
        val actual = runCatching {
            storage.openInputStream(filePath).use { stream ->
                when {
                    DownloadUtils.isMd5Hash(expected) -> DownloadUtils.makeMd5Hash(stream)
                    DownloadUtils.isSha256Hash(expected) -> DownloadUtils.makeSha256Hash(stream)
                    else -> null
                }
            }
        }.getOrNull()
        return actual != null && actual.equals(expected, ignoreCase = true)
    }

    private fun unhandledHttpFailure(code: Int, message: String): PieceFailure {
        val msg = "Unhandled HTTP response: $code $message"
        val status = when {
            code in 400..599 -> code
            code in 300..399 -> StatusCode.STATUS_UNHANDLED_REDIRECT
            else -> StatusCode.STATUS_UNHANDLED_HTTP_CODE
        }
        return PieceFailure(status, msg)
    }

    private fun applyHttpHeaders(
        conn: HttpURLConnection,
        headers: List<Header>,
        userAgent: String?,
        skipETag: Boolean = false
    ) {
        if (conn.getRequestProperty("User-Agent") == null && !userAgent.isNullOrEmpty()) {
            conn.addRequestProperty("User-Agent", userAgent)
        }
        headers.forEach { h ->
            if (h.name.startsWith("__DM_")) return@forEach
            if (skipETag && h.name.equals("ETag", ignoreCase = true)) return@forEach
            h.value?.let { conn.addRequestProperty(h.name, it) }
        }
    }

    private suspend fun downloadMuxedTracks(
        info: DownloadInfo,
        filePath: String,
        audioUrl: String
    ): Pair<Long, PieceFailure?> = coroutineScope {
        val currentConfig = configProvider()
        val headers = repo.getHeadersById(info.id)
        var piece = repo.getPiecesById(info.id).firstOrNull()
            ?: return@coroutineScope 0L to PieceFailure(StatusCode.STATUS_STOPPED)
        val videoTemp = File.createTempFile("dm_vid_", ".mp4")
        val audioTemp = File.createTempFile("dm_aud_", ".m4a")
        val muxedTemp = File.createTempFile("dm_mux_", ".mp4")

        suspend fun downloadTrackToTemp(trackUrl: String, dest: File, baseWritten: Long): Pair<Long, PieceFailure?> {
            var written = 0L
            var fail: PieceFailure? = null
            try {
                HttpClient.execute(
                    initialUrl = trackUrl,
                    timeoutMs = currentConfig.timeoutMs,
                    referer = headers.firstOrNull { it.name.equals("Referer", ignoreCase = true) }?.value,
                    cookieProvider = currentConfig.cookieProvider,
                    configureConnection = { conn -> applyHttpHeaders(conn, headers, info.userAgent, skipETag = true) },
                    onResponse = { conn, code, msg ->
                        if (code !in 200..299) {
                            fail = unhandledHttpFailure(code, msg)
                            return@execute
                        }
                        val trackTotal = conn.contentLengthLong.coerceAtLeast(0L)
                        dest.outputStream().use { out ->
                            val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                            var lastUiMs = System.currentTimeMillis()
                            conn.inputStream.use { input ->
                                while (true) {
                                    ensureActive()
                                    val r = input.read(buf)
                                    if (r == -1) break
                                    out.write(buf, 0, r)
                                    written += r
                                    val now = System.currentTimeMillis()
                                    if (now - lastUiMs >= 600L) {
                                        lastUiMs = now
                                        val totalSoFar = baseWritten + written
                                        val est = (baseWritten + trackTotal).coerceAtLeast(totalSoFar)
                                        piece = piece.copy(curBytes = totalSoFar, size = est)
                                        repo.updatePiece(piece)
                                        repo.updateInfo(info.copy(totalBytes = est, statusCode = StatusCode.STATUS_RUNNING, lastModify = now))
                                    }
                                }
                            }
                        }
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: IOException) {
                return written to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, e.message)
            }
            return written to fail
        }

        try {
            val (vidBytes, vidFail) = downloadTrackToTemp(info.url, videoTemp, 0L)
            if (vidFail != null) return@coroutineScope 0L to vidFail
            val (_, audFail) = downloadTrackToTemp(audioUrl, audioTemp, vidBytes)
            if (audFail != null) return@coroutineScope 0L to audFail

            ensureActive()
            trackMuxer(videoTemp, audioTemp, muxedTemp)
            val muxedLen = muxedTemp.length()
            if (muxedLen <= 0L) {
                return@coroutineScope 0L to PieceFailure(StatusCode.STATUS_FILE_ERROR, "Muxed output was empty")
            }
            val seekOut = storage.openRandomAccessWrite(filePath, 0L)
            seekOut.use { out ->
                FileInputStream(muxedTemp).use { input ->
                    val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val r = input.read(buf)
                        if (r == -1) break
                        out.write(buf, 0, r)
                    }
                }
                out.sync()
            }
            repo.updatePiece(piece.copy(size = muxedLen, curBytes = muxedLen, statusCode = StatusCode.STATUS_SUCCESS))
            muxedLen to null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            0L to PieceFailure(StatusCode.STATUS_FILE_ERROR, e.message)
        } finally {
            videoTemp.delete()
            audioTemp.delete()
            muxedTemp.delete()
        }
    }

    private fun isHlsStream(info: DownloadInfo): Boolean {
        val mime = info.mimeType.lowercase()
        val lowerUrl = info.url.lowercase()
        return mime == "application/vnd.apple.mpegurl" ||
            mime == "application/x-mpegurl" ||
            lowerUrl.substringBefore('?').substringBefore('#').endsWith(".m3u8") ||
            ".m3u8?" in lowerUrl ||
            "format=m3u8" in lowerUrl ||
            "type=m3u8" in lowerUrl
    }

    private suspend fun downloadHlsStream(info: DownloadInfo, filePath: String): Pair<Long, PieceFailure?> = coroutineScope {
        val currentConfig = configProvider()
        val headers = repo.getHeadersById(info.id)

        suspend fun fetchBytes(targetUrl: String, onStream: suspend (HttpURLConnection) -> Unit): PieceFailure? {
            var fail: PieceFailure? = null
            try {
                HttpClient.execute(
                    initialUrl = targetUrl,
                    timeoutMs = currentConfig.timeoutMs,
                    referer = headers.firstOrNull { it.name.equals("Referer", ignoreCase = true) }?.value,
                    cookieProvider = currentConfig.cookieProvider,
                    configureConnection = { conn ->
                        applyHttpHeaders(conn, headers, info.userAgent, skipETag = true)
                    },
                    onResponse = { conn, code, msg ->
                        if (code in 200..299) {
                            onStream(conn)
                        } else {
                            fail = unhandledHttpFailure(code, msg)
                        }
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: IOException) {
                return PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, e.message)
            }
            return fail
        }

        var mediaUrl = info.url
        var playlistText = ""
        val firstFail = fetchBytes(mediaUrl) { conn ->
            playlistText = conn.inputStream.bufferedReader().readText()
            mediaUrl = conn.url.toString()
        }
        if (firstFail != null) return@coroutineScope 0L to firstFail

        val variantUrl = pickHighestBandwidthHlsVariant(mediaUrl, playlistText)
        if (variantUrl != null) {
            mediaUrl = variantUrl
            val varFail = fetchBytes(mediaUrl) { conn ->
                playlistText = conn.inputStream.bufferedReader().readText()
                mediaUrl = conn.url.toString()
            }
            if (varFail != null) return@coroutineScope 0L to varFail
        }

        val parsed = parseHlsMediaSegments(mediaUrl, playlistText)
        if (parsed.hasUnsupportedEncryption) {
            return@coroutineScope 0L to PieceFailure(StatusCode.STATUS_UNHANDLED_HTTP_CODE, "DRM / SAMPLE-AES HLS stream is not supported")
        }
        if (parsed.segments.isEmpty()) {
            return@coroutineScope 0L to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, "Empty HLS playlist")
        }

        var piece = repo.getPiecesById(info.id).firstOrNull() ?: return@coroutineScope 0L to PieceFailure(StatusCode.STATUS_STOPPED)
        val out = try {
            storage.openRandomAccessWrite(filePath, 0L)
        } catch (e: IOException) {
            return@coroutineScope 0L to PieceFailure(StatusCode.STATUS_FILE_ERROR, e.message)
        }

        val keyCache = HashMap<String, ByteArray>()
        suspend fun resolveAesKey(keyUri: String): ByteArray? {
            keyCache[keyUri]?.let { return it }
            var loaded: ByteArray? = null
            fetchBytes(keyUri) { conn ->
                loaded = conn.inputStream.readBytes()
            }
            return loaded?.takeIf { it.size == 16 }?.also { keyCache[keyUri] = it }
        }

        var totalWritten = 0L
        var speedSampleStartMs = System.currentTimeMillis()
        var speedSampleBytes = 0L
        try {
            out.use { seekOut ->
                val segCount = parsed.segments.size
                parsed.segments.forEachIndexed { idx, seg ->
                    ensureActive()
                    val aesKey = seg.keyUri?.let { resolveAesKey(it) }
                    if (seg.keyUri != null && aesKey == null) {
                        return@coroutineScope totalWritten to PieceFailure(StatusCode.STATUS_HTTP_DATA_ERROR, "Failed to fetch HLS decryption key")
                    }
                    val segBytesOut = ByteArrayOutputStream()
                    val segFail = fetchBytes(seg.url) { conn ->
                        val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                        conn.inputStream.use { input ->
                            while (true) {
                                ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                if (aesKey != null) {
                                    segBytesOut.write(buf, 0, read)
                                } else {
                                    seekOut.write(buf, 0, read)
                                    totalWritten += read
                                }
                            }
                        }
                    }
                    if (segFail != null) return@coroutineScope totalWritten to segFail
                    if (aesKey != null) {
                        val ivBytes = buildHlsIvBytes(seg.keyIvHex, seg.mediaSequence)
                        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(ivBytes))
                        val decrypted = cipher.doFinal(segBytesOut.toByteArray())
                        seekOut.write(decrypted, 0, decrypted.size)
                        totalWritten += decrypted.size
                    }
                    val now = System.currentTimeMillis()
                    val delta = now - speedSampleStartMs
                    val speed = if (delta > 300L) {
                        val s = ((totalWritten - speedSampleBytes) * 1000L) / delta
                        speedSampleStartMs = now
                        speedSampleBytes = totalWritten
                        s
                    } else piece.speed
                    piece = piece.copy(
                        curBytes = totalWritten,
                        size = (totalWritten * segCount) / (idx + 1),
                        speed = speed
                    )
                    repo.updatePiece(piece)
                    repo.updateInfo(
                        info.copy(
                            totalBytes = piece.size,
                            statusCode = StatusCode.STATUS_RUNNING,
                            lastModify = now
                        )
                    )
                }
                seekOut.sync()
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) { repo.updatePiece(piece) }
            throw ce
        }
        repo.updatePiece(piece.copy(size = totalWritten, curBytes = totalWritten, statusCode = StatusCode.STATUS_SUCCESS))
        totalWritten to null
    }

    internal data class HlsMediaSegment(
        val url: String,
        val keyUri: String? = null,
        val keyIvHex: String? = null,
        val mediaSequence: Long = 0L
    )

    internal data class HlsPlaylistResult(
        val segments: List<HlsMediaSegment>,
        val isEncrypted: Boolean,
        val hasUnsupportedEncryption: Boolean = false
    )

    companion object {
        internal fun buildHlsIvBytes(ivHex: String?, mediaSequence: Long): ByteArray {
            if (!ivHex.isNullOrBlank()) {
                val clean = ivHex.removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
                return ByteArray(16) { i ->
                    clean.substring(i * 2, i * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
                }
            }
            val iv = ByteArray(16)
            var seq = mediaSequence
            for (i in 15 downTo 8) {
                iv[i] = (seq and 0xFFL).toByte()
                seq = seq ushr 8
            }
            return iv
        }

        internal fun muxAudioVideoMp4(videoFile: File, audioFile: File, outFile: File) {
            val videoExtractor = MediaExtractor()
            val audioExtractor = MediaExtractor()
            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                videoExtractor.setDataSource(videoFile.absolutePath)
                audioExtractor.setDataSource(audioFile.absolutePath)

                var videoTrackIdx = -1
                var muxVideoTrack = -1
                for (i in 0 until videoExtractor.trackCount) {
                    val fmt = videoExtractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/")) {
                        videoTrackIdx = i
                        videoExtractor.selectTrack(i)
                        muxVideoTrack = muxer.addTrack(fmt)
                        break
                    }
                }
                var audioTrackIdx = -1
                var muxAudioTrack = -1
                for (i in 0 until audioExtractor.trackCount) {
                    val fmt = audioExtractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        audioExtractor.selectTrack(i)
                        muxAudioTrack = muxer.addTrack(fmt)
                        break
                    }
                }
                if (muxVideoTrack < 0 && muxAudioTrack < 0) {
                    throw IOException("No valid audio/video tracks to mux")
                }
                muxer.start()
                val buf = ByteBuffer.allocate(1024 * 1024)
                val info = MediaCodec.BufferInfo()
                fun copyTrack(ext: MediaExtractor, muxIdx: Int) {
                    while (true) {
                        buf.clear()
                        val sampleSize = ext.readSampleData(buf, 0)
                        if (sampleSize < 0) break
                        info.offset = 0
                        info.size = sampleSize
                        info.presentationTimeUs = ext.sampleTime
                        info.flags = if ((ext.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else 0
                        muxer.writeSampleData(muxIdx, buf, info)
                        ext.advance()
                    }
                }
                if (videoTrackIdx >= 0 && muxVideoTrack >= 0) copyTrack(videoExtractor, muxVideoTrack)
                if (audioTrackIdx >= 0 && muxAudioTrack >= 0) copyTrack(audioExtractor, muxAudioTrack)
                muxer.stop()
            } finally {
                runCatching { videoExtractor.release() }
                runCatching { audioExtractor.release() }
                runCatching { muxer.release() }
            }
        }

        internal fun pickHighestBandwidthHlsVariant(baseUrl: String, playlistText: String): String? {
            var bestBandwidth = -1L
            var bestUri: String? = null
            var pendingBandwidth: Long? = null
            for (rawLine in playlistText.lineSequence()) {
                val line = rawLine.trim()
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val bwMatch = Regex("""BANDWIDTH=(\d+)""").find(line)
                    pendingBandwidth = bwMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                } else if (pendingBandwidth != null && line.isNotEmpty() && !line.startsWith("#")) {
                    if (pendingBandwidth >= bestBandwidth) {
                        bestBandwidth = pendingBandwidth
                        bestUri = resolveRelativeUrl(baseUrl, line)
                    }
                    pendingBandwidth = null
                }
            }
            return bestUri
        }

        internal fun parseHlsMediaSegments(baseUrl: String, playlistText: String): HlsPlaylistResult {
            val segments = ArrayList<HlsMediaSegment>()
            var encrypted = false
            var unsupportedEncryption = false
            var currentKeyUri: String? = null
            var currentKeyIvHex: String? = null
            var mediaSequence = 0L

            for (rawLine in playlistText.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: mediaSequence
                    continue
                }
                if (line.startsWith("#EXT-X-KEY:")) {
                    val method = Regex("""METHOD=([^,\s]+)""", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
                    when (method) {
                        "", "NONE" -> {
                            currentKeyUri = null
                            currentKeyIvHex = null
                        }
                        "AES-128" -> {
                            encrypted = true
                            val rawUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                            currentKeyUri = rawUri?.let { resolveRelativeUrl(baseUrl, it) }
                            currentKeyIvHex = Regex("""IV=([^,\s]+)""", RegexOption.IGNORE_CASE)
                                .find(line)?.groupValues?.getOrNull(1)
                        }
                        else -> {
                            encrypted = true
                            unsupportedEncryption = true
                        }
                    }
                    continue
                }
                if (line.startsWith("#EXT-X-MAP:")) {
                    val uriMatch = Regex("""URI="([^"]+)"""").find(line)
                    val mapUri = uriMatch?.groupValues?.getOrNull(1)
                    if (!mapUri.isNullOrBlank()) {
                        segments.add(
                            HlsMediaSegment(
                                url = resolveRelativeUrl(baseUrl, mapUri),
                                keyUri = currentKeyUri,
                                keyIvHex = currentKeyIvHex,
                                mediaSequence = mediaSequence
                            )
                        )
                    }
                    continue
                }
                if (!line.startsWith("#")) {
                    segments.add(
                        HlsMediaSegment(
                            url = resolveRelativeUrl(baseUrl, line),
                            keyUri = currentKeyUri,
                            keyIvHex = currentKeyIvHex,
                            mediaSequence = mediaSequence++
                        )
                    )
                }
            }
            return HlsPlaylistResult(
                segments = segments,
                isEncrypted = encrypted,
                hasUnsupportedEncryption = unsupportedEncryption
            )
        }

        private fun resolveRelativeUrl(baseUrl: String, target: String): String =
            runCatching { URI(baseUrl).resolve(target).toString() }.getOrDefault(target)

        private const val DEFAULT_BUFFER_SIZE = 8192
        private const val MIN_PROGRESS_STEP = 65536
        private const val MIN_PROGRESS_TIME_MS = 2000L
    }
}
