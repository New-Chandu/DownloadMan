package com.chandyou.downloadman.ui.details

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.engine.ApplyParamsResult
import com.chandyou.downloadman.core.engine.ChangeableParams
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.service.DownloadService
import com.chandyou.downloadman.ui.adddownload.ValidationError
import com.chandyou.downloadman.ui.adddownload.validateAndNormalizeAddInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class HashCalcState { IDLE, CALCULATING, DONE }

data class StorageBreakdown(
    val totalBytes: Long,
    val occupiedBytes: Long,
    val downloadBytes: Long,
    val freeBytes: Long
) {
    val occupiedFraction: Float
        get() = if (totalBytes > 0L) (occupiedBytes.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f) else 0f
    val downloadFraction: Float
        get() = if (totalBytes > 0L) (downloadBytes.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f - occupiedFraction) else 0f
}

internal fun computeStorageBreakdown(
    totalStorageBytes: Long,
    freeStorageBytes: Long,
    downloadBytes: Long
): StorageBreakdown? {
    if (totalStorageBytes <= 0L || freeStorageBytes < 0L) return null
    val clampedFree = freeStorageBytes.coerceIn(0L, totalStorageBytes)
    val clampedDownload = downloadBytes.coerceIn(0L, totalStorageBytes - clampedFree)
    val occupiedOther = (totalStorageBytes - clampedFree - clampedDownload).coerceAtLeast(0L)
    return StorageBreakdown(
        totalBytes = totalStorageBytes,
        occupiedBytes = occupiedOther,
        downloadBytes = clampedDownload,
        freeBytes = clampedFree
    )
}

data class DownloadDetailsUiState(
    val info: DownloadInfo? = null,
    val pieces: List<DownloadPiece> = emptyList(),
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val url: String = "",
    val fileName: String = "",
    val dirPath: String = "",
    val dirDisplayName: String = "",
    val dirFreeBytes: Long = -1L,
    val dirTotalBytes: Long = -1L,
    val fileUri: String? = null,
    val description: String = "",
    val checksum: String = "",
    val unmeteredOnly: Boolean = false,
    val retry: Boolean = true,
    val md5State: HashCalcState = HashCalcState.IDLE,
    val md5Hash: String? = null,
    val sha256State: HashCalcState = HashCalcState.IDLE,
    val sha256Hash: String? = null,
    val isApplying: Boolean = false,
    val confirmReplaceFile: Boolean = false,
    val errorMessage: String? = null,
    val deletedOrMissing: Boolean = false
) {
    val isDirty: Boolean
        get() {
            val orig = info ?: return false
            return url.trim() != orig.url ||
                fileName.trim() != orig.fileName ||
                dirPath != orig.dirPath ||
                description.trim() != orig.description.orEmpty() ||
                checksum.trim() != orig.checksum.orEmpty() ||
                unmeteredOnly != orig.unmeteredConnectionsOnly ||
                retry != orig.retry
        }
}

class DownloadDetailsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DownloadManApp
    private val repo = app.repository
    private val storage = app.fileStorage
    private val engine = app.engine

    private var observeJob: Job? = null
    private var loadedId: UUID? = null
    private val _uiState = MutableStateFlow(DownloadDetailsUiState())
    val uiState: StateFlow<DownloadDetailsUiState> = _uiState.asStateFlow()

    fun load(id: UUID) {
        if (loadedId == id && observeJob?.isActive == true) return
        loadedId = id
        _uiState.value = DownloadDetailsUiState()
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            repo.observeInfoAndPiecesById(id).collectLatest { item ->
                if (item == null) {
                    _uiState.value = _uiState.value.copy(deletedOrMissing = true)
                    return@collectLatest
                }
                val current = _uiState.value
                val firstLoad = current.info == null
                if (firstLoad) {
                    val dirName = withContext(Dispatchers.IO) { storage.getDirDisplayName(item.info.dirPath) }
                    val freeBytes = withContext(Dispatchers.IO) { storage.getDirAvailableBytes(item.info.dirPath) }
                    val totalStorageBytes = withContext(Dispatchers.IO) { storage.getDirTotalBytes(item.info.dirPath) }
                    val fileUri = withContext(Dispatchers.IO) { storage.getFileUri(item.info.dirPath, item.info.fileName) }
                    _uiState.value = current.copy(
                        info = item.info,
                        pieces = item.pieces,
                        downloadedBytes = item.downloadedBytes,
                        speedBytesPerSec = item.totalSpeedBytesPerSec,
                        url = item.info.url,
                        fileName = item.info.fileName,
                        dirPath = item.info.dirPath,
                        dirDisplayName = dirName,
                        dirFreeBytes = freeBytes,
                        dirTotalBytes = totalStorageBytes,
                        fileUri = fileUri,
                        description = item.info.description.orEmpty(),
                        checksum = item.info.checksum.orEmpty(),
                        unmeteredOnly = item.info.unmeteredConnectionsOnly,
                        retry = item.info.retry
                    )
                } else {
                    val fileUri = current.fileUri ?: withContext(Dispatchers.IO) {
                        storage.getFileUri(item.info.dirPath, item.info.fileName)
                    }
                    _uiState.value = current.copy(
                        info = item.info,
                        pieces = item.pieces,
                        downloadedBytes = item.downloadedBytes,
                        speedBytesPerSec = item.totalSpeedBytesPerSec,
                        fileUri = fileUri
                    )
                }
            }
        }
    }

    fun togglePauseResume() {
        val info = _uiState.value.info ?: return
        if (StatusCode.isStatusSuccess(info.statusCode)) return
        if (StatusCode.isStatusError(info.statusCode) ||
            StatusCode.isStatusStoppedOrPaused(info.statusCode) ||
            info.statusCode == StatusCode.STATUS_PENDING ||
            info.statusCode == StatusCode.STATUS_WAITING_FOR_NETWORK ||
            info.statusCode == StatusCode.STATUS_WAITING_TO_RETRY
        ) {
            DownloadService.startDownload(app, info.id)
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                engine.pauseDownload(info.id)
            }
        }
    }

    fun updateUrl(value: String) {
        _uiState.value = _uiState.value.copy(url = value, errorMessage = null)
    }

    fun updateFileName(value: String) {
        _uiState.value = _uiState.value.copy(fileName = value, errorMessage = null)
    }

    fun renameTitle(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        _uiState.value = _uiState.value.copy(fileName = trimmed, errorMessage = null)
        saveChanges(replaceIfExists = false, onSaved = {})
    }

    fun updateDescription(value: String) {
        _uiState.value = _uiState.value.copy(description = value, errorMessage = null)
    }

    fun updateChecksum(value: String) {
        _uiState.value = _uiState.value.copy(checksum = value, errorMessage = null)
    }

    fun updateUnmeteredOnly(value: Boolean) {
        _uiState.value = _uiState.value.copy(unmeteredOnly = value)
    }

    fun updateRetry(value: Boolean) {
        _uiState.value = _uiState.value.copy(retry = value)
    }

    fun setDirectory(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.takePersistableTreePermission(uri)
            val path = uri.toString()
            val dirName = storage.getDirDisplayName(path)
            val freeBytes = storage.getDirAvailableBytes(path)
            val totalStorageBytes = storage.getDirTotalBytes(path)
            _uiState.value = _uiState.value.copy(
                dirPath = path,
                dirDisplayName = dirName,
                dirFreeBytes = freeBytes,
                dirTotalBytes = totalStorageBytes,
                errorMessage = null
            )
        }
    }

    fun calculateMd5() {
        val info = _uiState.value.info ?: return
        _uiState.value = _uiState.value.copy(md5State = HashCalcState.CALCULATING)
        viewModelScope.launch(Dispatchers.IO) {
            val hash = runCatching {
                val uri = storage.getFileUri(info.dirPath, info.fileName) ?: return@runCatching null
                storage.openInputStream(uri).use { DownloadUtils.makeMd5Hash(it) }
            }.getOrNull()
            _uiState.value = _uiState.value.copy(md5Hash = hash, md5State = HashCalcState.DONE)
        }
    }

    fun calculateSha256() {
        val info = _uiState.value.info ?: return
        _uiState.value = _uiState.value.copy(sha256State = HashCalcState.CALCULATING)
        viewModelScope.launch(Dispatchers.IO) {
            val hash = runCatching {
                val uri = storage.getFileUri(info.dirPath, info.fileName) ?: return@runCatching null
                storage.openInputStream(uri).use { DownloadUtils.makeSha256Hash(it) }
            }.getOrNull()
            _uiState.value = _uiState.value.copy(sha256Hash = hash, sha256State = HashCalcState.DONE)
        }
    }

    fun dismissReplacePrompt() {
        _uiState.value = _uiState.value.copy(confirmReplaceFile = false)
    }

    fun saveChanges(replaceIfExists: Boolean = false, onSaved: () -> Unit) {
        val state = _uiState.value
        val orig = state.info ?: return
        val (normalizedUrl, err) = validateAndNormalizeAddInput(
            rawUrl = state.url,
            fileName = state.fileName,
            checksum = state.checksum,
            hasFetchedMetadata = false
        )
        if (err != null || normalizedUrl == null) {
            val msgRes = when (err) {
                ValidationError.EMPTY_URL -> R.string.error_empty_url
                ValidationError.INVALID_URL -> R.string.error_invalid_url
                ValidationError.EMPTY_FILENAME -> R.string.error_empty_filename
                ValidationError.INVALID_CHECKSUM -> R.string.error_invalid_checksum
                null -> R.string.error_invalid_url
            }
            _uiState.value = state.copy(errorMessage = app.getString(msgRes))
            return
        }

        if (state.dirFreeBytes != -1L && orig.totalBytes > 0L && state.dirFreeBytes < orig.totalBytes) {
            _uiState.value = state.copy(errorMessage = app.getString(R.string.error_insufficient_space))
            return
        }

        val cleanName = storage.buildValidFatFilename(state.fileName.trim())
        val params = ChangeableParams(
            url = normalizedUrl.takeIf { it != orig.url },
            fileName = cleanName.takeIf { it != orig.fileName },
            dirPath = state.dirPath.takeIf { it != orig.dirPath },
            description = state.description.trim().takeIf { it != orig.description.orEmpty() },
            unmeteredConnectionsOnly = state.unmeteredOnly.takeIf { it != orig.unmeteredConnectionsOnly },
            retry = state.retry.takeIf { it != orig.retry },
            checksum = state.checksum.trim().takeIf { it != orig.checksum.orEmpty() }
        )

        _uiState.value = state.copy(isApplying = true, confirmReplaceFile = false, errorMessage = null)
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = engine.applyParams(orig.id, params, replaceIfExists)) {
                is ApplyParamsResult.Applied -> {
                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(isApplying = false)
                        if (result.restartNeeded) {
                            DownloadService.startDownload(app, orig.id)
                        }
                        onSaved()
                    }
                }
                ApplyParamsResult.FileAlreadyExists -> {
                    _uiState.value = _uiState.value.copy(isApplying = false, confirmReplaceFile = true)
                }
                is ApplyParamsResult.Error -> {
                    _uiState.value = _uiState.value.copy(isApplying = false, errorMessage = result.message)
                }
            }
        }
    }
}
