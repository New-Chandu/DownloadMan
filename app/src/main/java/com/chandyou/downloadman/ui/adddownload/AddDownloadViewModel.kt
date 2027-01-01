package com.chandyou.downloadman.ui.adddownload

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.DefaultUserAgents
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.Header
import com.chandyou.downloadman.core.model.UserAgent
import com.chandyou.downloadman.core.network.HttpClient
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.service.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

enum class FetchStatus { IDLE, FETCHING, FETCHED, ERROR }

enum class ValidationError { EMPTY_URL, INVALID_URL, EMPTY_FILENAME, INVALID_CHECKSUM }

data class AddDownloadUiState(
    val url: String = "",
    val fileName: String = "",
    val dirPath: String = "",
    val dirDisplayName: String = "",
    val dirFreeBytes: Long = -1L,
    val description: String = "",
    val referer: String = "",
    val extraHeaders: Map<String, String> = emptyMap(),
    val audioUrl: String = "",
    val userAgent: String = DefaultUserAgents.list.first().userAgent,
    val numPieces: Int = 8,
    val maxPieces: Int = 16,
    val totalBytes: Long = -1L,
    val partialSupport: Boolean = true,
    val mimeType: String = "application/octet-stream",
    val eTag: String? = null,
    val checksum: String = "",
    val unmeteredOnly: Boolean = false,
    val retry: Boolean = true,
    val replaceFile: Boolean = false,
    val uncompressArchive: Boolean = false,
    val fetchStatus: FetchStatus = FetchStatus.IDLE,
    val fetchError: String? = null,
    val submitError: String? = null,
    val urlTouched: Boolean = false,
    val submitAttempted: Boolean = false
)

fun validateAndNormalizeAddInput(
    rawUrl: String,
    fileName: String,
    checksum: String,
    hasFetchedMetadata: Boolean
): Pair<String?, ValidationError?> {
    val trimmedUrl = rawUrl.trim()
    if (trimmedUrl.isEmpty()) return null to ValidationError.EMPTY_URL

    val normalized = if (hasFetchedMetadata) {
        trimmedUrl
    } else {
        runCatching { DownloadUtils.normalizeUrl(trimmedUrl) }.getOrNull()
            ?: return null to ValidationError.INVALID_URL
    }
    val scheme = runCatching { URI(normalized).scheme?.lowercase() }.getOrNull()
    if (scheme != "http" && scheme != "https") {
        return null to ValidationError.INVALID_URL
    }
    if (fileName.trim().isEmpty()) {
        return null to ValidationError.EMPTY_FILENAME
    }
    val trimmedChecksum = checksum.trim()
    if (trimmedChecksum.isNotEmpty() &&
        !DownloadUtils.isMd5Hash(trimmedChecksum) &&
        !DownloadUtils.isSha256Hash(trimmedChecksum)
    ) {
        return null to ValidationError.INVALID_CHECKSUM
    }
    return normalized to null
}

fun clampPieceCount(
    requestedPieces: Int,
    totalBytes: Long,
    partialSupport: Boolean,
    maxThreads: Int = DownloadInfo.MAX_PIECES
): Int {
    if (!partialSupport || totalBytes <= 0L) return DownloadInfo.MIN_PIECES
    val cap = maxThreads.coerceIn(DownloadInfo.MIN_PIECES, DownloadInfo.MAX_PIECES)
    val maxForSize = totalBytes.coerceAtMost(cap.toLong()).toInt()
    return requestedPieces.coerceIn(DownloadInfo.MIN_PIECES, maxForSize)
}

internal fun isAutoFetchEligibleUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return false
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return false
    }
    val normalized = runCatching { DownloadUtils.normalizeUrl(trimmed) }.getOrNull() ?: return false
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false
    val host = uri.host?.trim().orEmpty()
    return host.length >= 4 && host.contains('.') && !host.startsWith('.') && !host.endsWith('.')
}

class AddDownloadViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DownloadManApp
    private val repo = app.repository
    private val storage = app.fileStorage

    private var fetchJob: Job? = null
    private var autoFetchJob: Job? = null
    private var lastAutoFetchedUrl: String? = null
    private val _uiState = MutableStateFlow(AddDownloadUiState())
    val uiState: StateFlow<AddDownloadUiState> = _uiState.asStateFlow()

    val userAgents: StateFlow<List<UserAgent>> = repo.observeUserAgents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DefaultUserAgents.list)

    fun reset(
        initialUrl: String? = null,
        seed: DownloadInfo? = null,
        initialReferer: String? = null,
        initialUserAgent: String? = null,
        initialExtraHeaders: Map<String, String> = emptyMap(),
        initialAudioUrl: String? = null,
        initialSuggestedFileName: String? = null
    ) {
        fetchJob?.cancel()
        autoFetchJob?.cancel()
        lastAutoFetchedUrl = initialUrl?.trim()?.takeIf { it.isNotEmpty() }
        val settings = app.settingsStore.settings.value
        val maxThreadsCap = settings.maxThreads.coerceIn(DownloadInfo.MIN_PIECES, DownloadInfo.MAX_PIECES)
        val fallbackDir = settings.lastDownloadDir
            .ifBlank { settings.defaultSaveDir }
            .ifBlank { storage.getDefaultDownloadDirUri() }
        if (seed != null) {
            val dirPath = seed.dirPath.ifBlank { fallbackDir }
            _uiState.value = AddDownloadUiState(
                url = seed.url,
                fileName = seed.fileName,
                dirPath = dirPath,
                dirDisplayName = dirPath.substringAfterLast('/'),
                dirFreeBytes = -1L,
                description = seed.description.orEmpty(),
                userAgent = seed.userAgent?.takeIf { it.isNotBlank() }
                    ?: userAgents.value.firstOrNull()?.userAgent
                    ?: DefaultUserAgents.list.first().userAgent,
                numPieces = seed.numPieces.coerceIn(DownloadInfo.MIN_PIECES, maxThreadsCap),
                maxPieces = maxThreadsCap,
                checksum = seed.checksum.orEmpty(),
                unmeteredOnly = seed.unmeteredConnectionsOnly,
                retry = seed.retry,
                replaceFile = true,
                uncompressArchive = seed.uncompressArchive
            )
            refreshDirInfoAsync(dirPath)
            fetchMetadata()
            return
        }
        val cleanAudioUrl = initialAudioUrl?.trim().orEmpty()
        val cleanHeaders = LinkedHashMap<String, String>().apply {
            initialExtraHeaders.forEach { (k, v) ->
                if (!k.equals("User-Agent", ignoreCase = true) && !k.equals("Referer", ignoreCase = true)) {
                    put(k, v)
                }
            }
        }
        val rawInitialName = initialSuggestedFileName?.takeIf { it.isNotBlank() }?.let {
            storage.buildValidFatFilename(it)
        } ?: initialUrl?.takeIf { it.isNotBlank() }?.let {
            runCatching {
                DownloadUtils.getHttpFileName(storage, DownloadUtils.normalizeUrl(it), null, null, null)
            }.getOrNull().orEmpty()
        }.orEmpty()
        val lowerInitUrl = initialUrl.orEmpty().lowercase()
        val isHls = lowerInitUrl.substringBefore('?').substringBefore('#').endsWith(".m3u8") ||
            ".m3u8?" in lowerInitUrl ||
            "format=m3u8" in lowerInitUrl ||
            "type=m3u8" in lowerInitUrl
        val isBrowserMediaHint = !initialSuggestedFileName.isNullOrBlank() || cleanHeaders.isNotEmpty()
        val initialFileName = when {
            cleanAudioUrl.isNotBlank() && rawInitialName.isBlank() -> "video.mp4"
            cleanAudioUrl.isNotBlank() && !rawInitialName.endsWith(".mp4", ignoreCase = true) -> "$rawInitialName.mp4"
            isHls && rawInitialName.endsWith(".m3u8", ignoreCase = true) -> rawInitialName.dropLast(5) + ".ts"
            isHls && rawInitialName.isBlank() -> "video.ts"
            isHls && storage.getExtension(rawInitialName).isEmpty() -> "$rawInitialName.ts"
            isBrowserMediaHint && rawInitialName.isNotBlank() && storage.getExtension(rawInitialName).isEmpty() -> "$rawInitialName.mp4"
            else -> rawInitialName
        }
        val initialMime = if (isHls) "application/vnd.apple.mpegurl" else "application/octet-stream"
        _uiState.value = AddDownloadUiState(
            url = initialUrl.orEmpty(),
            fileName = initialFileName,
            mimeType = initialMime,
            dirPath = fallbackDir,
            dirDisplayName = fallbackDir.substringAfterLast('/'),
            dirFreeBytes = -1L,
            referer = initialReferer.orEmpty(),
            extraHeaders = cleanHeaders,
            audioUrl = cleanAudioUrl,
            numPieces = settings.lastNumPieces.coerceIn(DownloadInfo.MIN_PIECES, maxThreadsCap),
            maxPieces = maxThreadsCap,
            unmeteredOnly = settings.lastUnmeteredOnly,
            retry = settings.lastRetryOnError,
            replaceFile = settings.lastReplaceExisting,
            uncompressArchive = settings.lastUncompressArchive,
            userAgent = initialUserAgent?.takeIf { it.isNotBlank() }
                ?: userAgents.value.firstOrNull()?.userAgent
                ?: DefaultUserAgents.list.first().userAgent
        )
        refreshDirInfoAsync(fallbackDir)
        if (!initialUrl.isNullOrBlank() && cleanAudioUrl.isBlank() && !isHls) {
            fetchMetadata(ignoreErrorIfMediaHint = isBrowserMediaHint)
        }
    }

    fun updateUrl(value: String, immediateAutoFetch: Boolean = false) {
        autoFetchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            url = value,
            urlTouched = true,
            fetchStatus = if (_uiState.value.fetchStatus == FetchStatus.FETCHED) FetchStatus.IDLE else _uiState.value.fetchStatus,
            fetchError = null,
            submitError = null
        )
        if (!isAutoFetchEligibleUrl(value)) return
        val trimmed = value.trim()
        val normalized = runCatching { DownloadUtils.normalizeUrl(trimmed) }.getOrNull() ?: return
        if (normalized == lastAutoFetchedUrl) return

        autoFetchJob = viewModelScope.launch {
            if (!immediateAutoFetch) {
                delay(550L)
            }
            val latestTrimmed = _uiState.value.url.trim()
            if (latestTrimmed != trimmed) return@launch
            if (_uiState.value.fetchStatus == FetchStatus.FETCHING) return@launch
            lastAutoFetchedUrl = normalized
            fetchMetadata(ignoreErrorIfMediaHint = true)
        }
    }

    fun updateFileName(value: String) {
        _uiState.value = _uiState.value.copy(fileName = value, submitError = null)
    }

    fun updateDescription(value: String) {
        _uiState.value = _uiState.value.copy(description = value)
    }

    fun updateReferer(value: String) {
        _uiState.value = _uiState.value.copy(referer = value)
    }

    fun updateUserAgent(value: String) {
        _uiState.value = _uiState.value.copy(userAgent = value)
    }

    fun updateNumPieces(value: Int) {
        val current = _uiState.value
        val cap = app.settingsStore.settings.value.maxThreads.coerceIn(DownloadInfo.MIN_PIECES, DownloadInfo.MAX_PIECES)
        val clamped = if (current.totalBytes < 0L && current.partialSupport) {
            value.coerceIn(DownloadInfo.MIN_PIECES, cap)
        } else {
            clampPieceCount(value, current.totalBytes, current.partialSupport, maxThreads = cap)
        }
        _uiState.value = current.copy(numPieces = clamped, maxPieces = cap)
        if (current.partialSupport && current.totalBytes != 0L) {
            app.settingsStore.update { it.copy(lastNumPieces = clamped) }
        }
    }

    fun updateChecksum(value: String) {
        _uiState.value = _uiState.value.copy(checksum = value, submitError = null)
    }

    fun updateUnmeteredOnly(value: Boolean) {
        _uiState.value = _uiState.value.copy(unmeteredOnly = value)
        app.settingsStore.update { it.copy(lastUnmeteredOnly = value) }
    }

    fun updateRetry(value: Boolean) {
        _uiState.value = _uiState.value.copy(retry = value)
        app.settingsStore.update { it.copy(lastRetryOnError = value) }
    }

    fun updateReplaceFile(value: Boolean) {
        _uiState.value = _uiState.value.copy(replaceFile = value)
        app.settingsStore.update { it.copy(lastReplaceExisting = value) }
    }

    fun updateUncompressArchive(value: Boolean) {
        _uiState.value = _uiState.value.copy(uncompressArchive = value)
        app.settingsStore.update { it.copy(lastUncompressArchive = value) }
    }

    fun setDirectory(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.takePersistableTreePermission(uri)
            val path = uri.toString()
            app.settingsStore.update { it.copy(lastDownloadDir = path) }
            val name = storage.getDirDisplayName(path)
            val free = storage.getDirAvailableBytes(path)
            _uiState.value = _uiState.value.copy(
                dirPath = path,
                dirDisplayName = name,
                dirFreeBytes = free,
                submitError = null
            )
        }
    }

    fun addCustomUserAgent(agent: String) {
        val trimmed = agent.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repo.addUserAgent(trimmed)
            _uiState.value = _uiState.value.copy(userAgent = trimmed)
        }
    }

    fun deleteUserAgent(agent: UserAgent) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteUserAgent(agent)
            if (_uiState.value.userAgent == agent.userAgent) {
                val fallback = DefaultUserAgents.list.first().userAgent
                _uiState.value = _uiState.value.copy(userAgent = fallback)
            }
        }
    }

    fun fetchMetadata(ignoreErrorIfMediaHint: Boolean = false) {
        val raw = _uiState.value.url.trim()
        if (raw.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                fetchStatus = FetchStatus.ERROR,
                fetchError = app.getString(R.string.error_empty_url)
            )
            return
        }
        val normalized = runCatching { DownloadUtils.normalizeUrl(raw) }.getOrNull()
        val scheme = normalized?.let { runCatching { URI(it).scheme?.lowercase() }.getOrNull() }
        if (normalized == null || (scheme != "http" && scheme != "https")) {
            _uiState.value = _uiState.value.copy(
                fetchStatus = FetchStatus.ERROR,
                fetchError = app.getString(R.string.error_invalid_url)
            )
            return
        }

        autoFetchJob?.cancel()
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val typedBeforeProbe = _uiState.value.url
            _uiState.value = _uiState.value.copy(
                url = if (ignoreErrorIfMediaHint) typedBeforeProbe else normalized,
                fetchStatus = FetchStatus.FETCHING,
                fetchError = null
            )
            val current = _uiState.value
            val result = runCatching {
                HttpClient.probeMetadata(
                    initialUrl = normalized,
                    storage = storage,
                    userAgent = current.userAgent,
                    initialReferer = current.referer.takeIf { it.isNotBlank() },
                    extraHeaders = current.extraHeaders,
                    cookieProvider = { u -> runCatching { CookieManager.getInstance().getCookie(u) }.getOrNull() }
                )
            }
            result.onSuccess { probed ->
                val latest = _uiState.value
                val nextFileName = latest.fileName.ifBlank { probed.fileName }
                val cap = app.settingsStore.settings.value.maxThreads.coerceIn(DownloadInfo.MIN_PIECES, DownloadInfo.MAX_PIECES)
                val nextMax = if (probed.totalBytes > 0L) {
                    probed.totalBytes.coerceAtMost(cap.toLong()).toInt()
                } else {
                    DownloadInfo.MIN_PIECES
                }
                // Preserve typed input when user is still editing or signed/media links use extra headers.
                val preserveExistingUrl = (ignoreErrorIfMediaHint && latest.extraHeaders.isNotEmpty()) ||
                    latest.url.trim() != raw
                _uiState.value = latest.copy(
                    url = if (preserveExistingUrl) latest.url else probed.finalUrl,
                    fileName = nextFileName,
                    mimeType = if (probed.mimeType == "application/octet-stream" && latest.mimeType != "application/octet-stream") latest.mimeType else probed.mimeType,
                    totalBytes = probed.totalBytes,
                    partialSupport = probed.partialSupport,
                    eTag = probed.eTag,
                    referer = probed.referer ?: latest.referer,
                    maxPieces = nextMax,
                    numPieces = clampPieceCount(latest.numPieces, probed.totalBytes, probed.partialSupport, maxThreads = cap),
                    fetchStatus = FetchStatus.FETCHED,
                    fetchError = null
                )
            }.onFailure { err ->
                _uiState.value = if (ignoreErrorIfMediaHint) {
                    _uiState.value.copy(fetchStatus = FetchStatus.IDLE, fetchError = null)
                } else {
                    _uiState.value.copy(
                        fetchStatus = FetchStatus.ERROR,
                        fetchError = err.message ?: app.getString(R.string.error_fetch_failed)
                    )
                }
            }
        }
    }

    private fun refreshDirInfoAsync(dirPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val display = runCatching { storage.getDirDisplayName(dirPath) }.getOrDefault(dirPath)
            val free = runCatching { storage.getDirAvailableBytes(dirPath) }.getOrDefault(-1L)
            _uiState.update { current ->
                if (current.dirPath == dirPath) {
                    current.copy(dirDisplayName = display, dirFreeBytes = free)
                } else {
                    current
                }
            }
        }
    }

    private val submitting = java.util.concurrent.atomic.AtomicBoolean(false)

    fun submitDownload(onSuccess: () -> Unit) {
        val state = _uiState.value
        if (!submitting.compareAndSet(false, true)) return
        val suggestedName = state.fileName.ifBlank {
            runCatching {
                DownloadUtils.getHttpFileName(storage, DownloadUtils.normalizeUrl(state.url), null, null, null)
            }.getOrDefault(DownloadUtils.DEFAULT_DOWNLOAD_FILENAME)
        }
        val (normalizedUrl, error) = validateAndNormalizeAddInput(
            rawUrl = state.url,
            fileName = suggestedName,
            checksum = state.checksum,
            hasFetchedMetadata = state.fetchStatus == FetchStatus.FETCHED
        )
        if (error != null || normalizedUrl == null) {
            submitting.set(false)
            val msgRes = when (error) {
                ValidationError.EMPTY_URL -> R.string.error_empty_url
                ValidationError.INVALID_URL -> R.string.error_invalid_url
                ValidationError.EMPTY_FILENAME -> R.string.error_empty_filename
                ValidationError.INVALID_CHECKSUM -> R.string.error_invalid_checksum
                null -> R.string.error_invalid_url
            }
            _uiState.value = state.copy(submitAttempted = true, submitError = app.getString(msgRes))
            return
        }

        if (state.dirFreeBytes != -1L && state.totalBytes > 0L && state.dirFreeBytes < state.totalBytes) {
            _uiState.value = state.copy(submitError = app.getString(R.string.error_insufficient_space))
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            var resolvedName = storage.buildValidFatFilename(suggestedName)
            if (storage.getExtension(resolvedName).isEmpty() && state.mimeType != "application/octet-stream") {
                resolvedName = storage.appendExtension(resolvedName, state.mimeType)
            }
            val existingUri = storage.getFileUri(state.dirPath, resolvedName)
            if (existingUri != null && state.replaceFile) {
                runCatching { storage.truncateFile(existingUri, 0L) }
            } else {
                resolvedName = storage.makeUniqueFilename(state.dirPath, resolvedName)
            }

            val cap = app.settingsStore.settings.value.maxThreads.coerceIn(DownloadInfo.MIN_PIECES, DownloadInfo.MAX_PIECES)
            val safePieces = clampPieceCount(state.numPieces, state.totalBytes, state.partialSupport, maxThreads = cap)
            if (state.partialSupport && state.totalBytes > 0L) {
                app.settingsStore.update { it.copy(lastNumPieces = safePieces) }
            }
            val info = DownloadInfo(
                dirPath = state.dirPath,
                url = normalizedUrl,
                fileName = resolvedName,
                description = state.description.trim().takeIf { it.isNotEmpty() },
                mimeType = state.mimeType,
                totalBytes = state.totalBytes,
                numPieces = safePieces,
                unmeteredConnectionsOnly = state.unmeteredOnly,
                retry = state.retry,
                partialSupport = state.partialSupport,
                hasMetadata = state.fetchStatus == FetchStatus.FETCHED,
                userAgent = state.userAgent.takeIf { it.isNotBlank() },
                checksum = state.checksum.trim().takeIf { it.isNotEmpty() },
                uncompressArchive = state.uncompressArchive
            )
            val headers = buildList {
                state.eTag?.let { add(Header(infoId = info.id, name = "ETag", value = it)) }
                state.referer.trim().takeIf { it.isNotEmpty() }?.let {
                    add(Header(infoId = info.id, name = "Referer", value = it))
                }
                state.extraHeaders.forEach { (k, v) ->
                    val name = k.trim()
                    if (name.isNotEmpty() && v.isNotBlank() &&
                        !name.equals("Referer", ignoreCase = true) &&
                        !name.equals("ETag", ignoreCase = true) &&
                        !name.equals("User-Agent", ignoreCase = true)
                    ) {
                        add(Header(infoId = info.id, name = name, value = v))
                    }
                }
                if (state.audioUrl.isNotBlank()) {
                    add(Header(infoId = info.id, name = DownloadInfo.HEADER_AUDIO_URL, value = state.audioUrl))
                }
            }
            try {
                if (app.settingsStore.settings.value.replaceDuplicateDownloads) {
                    repo.replaceInfoByUrl(info, headers)
                } else {
                    repo.addInfo(info, headers)
                }
                withContext(Dispatchers.Main) {
                    DownloadService.startDownload(app, info.id)
                    onSuccess()
                }
            } finally {
                submitting.set(false)
            }
        }
    }
}
