package com.chandyou.downloadman.ui.main

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.system.DownloadFileStorage
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.service.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DownloadsUiState(
    val selectedTab: DownloadTab = DownloadTab.QUEUED,
    val filterState: DownloadFilterState = DownloadFilterState(),
    val downloadingItems: List<InfoAndPieces> = emptyList(),
    val finishedItems: List<InfoAndPieces> = emptyList(),
    val queuedCount: Int = 0,
    val finishedCount: Int = 0,
    val selectedIds: Set<UUID> = emptySet()
) {
    val items: List<InfoAndPieces>
        get() = if (selectedTab == DownloadTab.QUEUED) downloadingItems else finishedItems
}

class DownloadsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DownloadManApp
    private val repo = app.repository
    private val storage = app.fileStorage
    private val engine = app.engine

    private val cachePrefs = application.getSharedPreferences(CACHE_PREFS_NAME, Context.MODE_PRIVATE)
    private val cachedInitial = loadCachedSnapshot()
    private val _filterState = MutableStateFlow(DownloadFilterState())
    val filterState: StateFlow<DownloadFilterState> = _filterState.asStateFlow()
    private val _selectedIds = MutableStateFlow<Set<UUID>>(emptySet())
    val selectedIds: StateFlow<Set<UUID>> = _selectedIds.asStateFlow()

    @Volatile
    private var lastSnapshotSignature: String = buildStructuralSignature(cachedInitial.first)

    private val allItemsFlow: StateFlow<List<InfoAndPieces>> = repo.observeAllInfoAndPieces()
        .onEach { allItems ->
            val sig = buildStructuralSignature(allItems)
            if (sig != lastSnapshotSignature) {
                lastSnapshotSignature = sig
                saveCachedSnapshot(allItems)
            }
            val currentSel = _selectedIds.value
            if (currentSel.isNotEmpty()) {
                val validIds = allItems.mapTo(HashSet(allItems.size)) { it.info.id }
                val pruned = currentSel.filterTo(HashSet()) { it in validIds }
                if (pruned.size != currentSel.size) {
                    _selectedIds.value = pruned
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = cachedInitial.first
        )

    val downloadingItems: StateFlow<List<InfoAndPieces>> = combine(
        allItemsFlow,
        _filterState
    ) { allItems, filters ->
        filterAndSortDownloads(allItems, DownloadTab.QUEUED, filters)
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = cachedInitial.second.downloadingItems
    )

    // Finished tab only re-emits when finished items are added/removed/changed or filters change —
    // never on active download byte-progress ticks.
    val finishedItems: StateFlow<List<InfoAndPieces>> = combine(
        allItemsFlow.map { list ->
            list.filter { StatusCode.isStatusSuccess(it.info.statusCode) }
        }.distinctUntilChanged { old, new ->
            old.size == new.size && old.indices.all { i ->
                val a = old[i].info
                val b = new[i].info
                a.id == b.id && a.fileName == b.fileName && a.totalBytes == b.totalBytes &&
                    a.lastModify == b.lastModify && a.statusCode == b.statusCode
            }
        },
        _filterState
    ) { finishedOnly, filters ->
        filterAndSortDownloads(finishedOnly, DownloadTab.FINISHED, filters)
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = cachedInitial.second.finishedItems
    )

    val queuedCount: StateFlow<Int> = allItemsFlow
        .map { list -> list.count { !StatusCode.isStatusSuccess(it.info.statusCode) } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), cachedInitial.second.queuedCount)

    val finishedCount: StateFlow<Int> = allItemsFlow
        .map { list -> list.count { StatusCode.isStatusSuccess(it.info.statusCode) } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), cachedInitial.second.finishedCount)

    val activeSpeedBytesPerSec: StateFlow<Long> = allItemsFlow
        .map { list ->
            list.sumOf { item ->
                if (item.info.statusCode == StatusCode.STATUS_RUNNING) item.totalSpeedBytesPerSec else 0L
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val hasRunningDownloads: StateFlow<Boolean> = allItemsFlow
        .map { list ->
            list.any {
                it.info.statusCode == StatusCode.STATUS_RUNNING ||
                    it.info.statusCode == StatusCode.STATUS_FETCH_METADATA
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _freeStorageBytes = MutableStateFlow(-1L)
    val freeStorageBytes: StateFlow<Long> = _freeStorageBytes.asStateFlow()

    init {
        refreshFreeStorage()
        viewModelScope.launch {
            finishedCount.collect {
                refreshFreeStorage()
            }
        }
    }

    fun refreshFreeStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            val settings = app.settingsStore.settings.value
            val targetDir = settings.defaultSaveDir
                .ifBlank { settings.lastDownloadDir }
                .ifBlank { storage.getDefaultDownloadDirUri() }
            val free = runCatching { storage.getDirAvailableBytes(targetDir) }.getOrDefault(-1L)
            _freeStorageBytes.value = free
        }
    }

    private fun buildStructuralSignature(items: List<InfoAndPieces>): String = buildString(items.size * 44) {
        items.forEach { item ->
            val info = item.info
            append(info.id).append('|').append(info.statusCode).append('|')
                .append(info.totalBytes).append('|').append(info.fileName).append(';')
        }
    }

    private fun loadCachedSnapshot(): Pair<List<InfoAndPieces>, DownloadsUiState> = runCatching {
        val raw = cachePrefs.getString(KEY_SNAPSHOT_JSON, null) ?: return emptyList<InfoAndPieces>() to DownloadsUiState()
        val arr = JSONArray(raw)
        val restored = ArrayList<InfoAndPieces>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = runCatching { UUID.fromString(obj.getString("id")) }.getOrNull() ?: continue
            val total = obj.optLong("totalBytes", -1L)
            val downloaded = obj.optLong("downloadedBytes", 0L).coerceAtLeast(0L)
            val info = DownloadInfo(
                id = id,
                dirPath = obj.optString("dirPath"),
                url = obj.optString("url"),
                fileName = obj.optString("fileName"),
                mimeType = obj.optString("mimeType", "application/octet-stream"),
                totalBytes = total,
                numPieces = 1,
                statusCode = obj.optInt("statusCode", StatusCode.STATUS_PENDING),
                statusMsg = obj.optString("statusMsg").takeIf { it.isNotEmpty() },
                dateAdded = obj.optLong("dateAdded", 0L),
                lastModify = obj.optLong("lastModify", 0L)
            )
            val piece = DownloadPiece(
                infoId = id,
                index = 0,
                size = total,
                curBytes = downloaded
            )
            restored.add(InfoAndPieces(info = info, pieces = listOf(piece)))
        }
        val filters = DownloadFilterState()
        restored to DownloadsUiState(
            selectedTab = DownloadTab.QUEUED,
            filterState = filters,
            downloadingItems = filterAndSortDownloads(restored, DownloadTab.QUEUED, filters),
            finishedItems = filterAndSortDownloads(restored, DownloadTab.FINISHED, filters),
            queuedCount = restored.count { !StatusCode.isStatusSuccess(it.info.statusCode) },
            finishedCount = restored.count { StatusCode.isStatusSuccess(it.info.statusCode) }
        )
    }.getOrDefault(emptyList<InfoAndPieces>() to DownloadsUiState())

    private fun saveCachedSnapshot(allItems: List<InfoAndPieces>) {
        runCatching {
            val arr = JSONArray()
            allItems.sortedByDescending { it.info.lastModify }.take(MAX_CACHED_ITEMS).forEach { item ->
                val info = item.info
                val downloaded = item.pieces.sumOf { info.getDownloadedBytes(it).coerceAtLeast(0L) }
                arr.put(
                    JSONObject().apply {
                        put("id", info.id.toString())
                        put("dirPath", info.dirPath)
                        put("url", info.url)
                        put("fileName", info.fileName)
                        put("mimeType", info.mimeType)
                        put("totalBytes", info.totalBytes)
                        put("downloadedBytes", downloaded)
                        put("statusCode", info.statusCode)
                        if (!info.statusMsg.isNullOrEmpty()) put("statusMsg", info.statusMsg)
                        put("dateAdded", info.dateAdded)
                        put("lastModify", info.lastModify)
                    }
                )
            }
            cachePrefs.edit { putString(KEY_SNAPSHOT_JSON, arr.toString()) }
        }
    }

    fun setSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun setCategoryFilter(category: CategoryFilter) {
        _filterState.value = _filterState.value.copy(category = category)
    }

    fun setStatusFilter(status: StatusFilter) {
        _filterState.value = _filterState.value.copy(status = status)
    }

    fun setDateFilter(date: DateFilter) {
        _filterState.value = _filterState.value.copy(date = date)
    }

    fun setSort(sort: DownloadSort) {
        _filterState.value = _filterState.value.copy(sort = sort)
    }

    fun resetFilters() {
        _filterState.value = DownloadFilterState(query = _filterState.value.query)
    }

    fun toggleSelection(id: UUID) {
        val current = _selectedIds.value
        _selectedIds.value = if (id in current) current - id else current + id
    }

    fun selectAll(tab: DownloadTab) {
        val items = if (tab == DownloadTab.QUEUED) downloadingItems.value else finishedItems.value
        _selectedIds.value = items.map { it.info.id }.toSet()
    }

    fun clearSelection() {
        if (_selectedIds.value.isNotEmpty()) _selectedIds.value = emptySet()
    }

    fun pauseAll() {
        engine.pauseAllDownloads()
    }

    fun resumeAll() {
        DownloadService.resumeAll(app, ignorePaused = false)
    }

    fun shutdownApp() {
        DownloadService.shutdown(app)
    }

    fun togglePauseResume(info: DownloadInfo) {
        if (StatusCode.isStatusStoppedOrPaused(info.statusCode) ||
            info.statusCode == StatusCode.STATUS_PENDING ||
            info.statusCode == StatusCode.STATUS_WAITING_FOR_NETWORK ||
            info.statusCode == StatusCode.STATUS_WAITING_TO_RETRY
        ) {
            DownloadService.startDownload(app, info.id)
        } else {
            engine.pauseDownload(info.id)
        }
    }

    fun retryDownload(info: DownloadInfo) {
        if (StatusCode.isStatusError(info.statusCode)) {
            DownloadService.startDownload(app, info.id)
        }
    }

    fun cancelAndDelete(info: DownloadInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            engine.stopDownload(info.id)
            repo.deleteInfo(info, withFile = true)
        }
    }

    fun deleteDownloads(items: List<DownloadInfo>, withFile: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            items.forEach { info ->
                engine.stopDownload(info.id)
                repo.deleteInfo(info, withFile = withFile)
            }
            _selectedIds.value = emptySet()
        }
    }

    fun createOpenIntent(info: DownloadInfo): Intent? =
        buildOpenDownloadIntent(app, storage, info)

    fun openDownload(context: Context, info: DownloadInfo) {
        openDownloadedFile(context, storage, info)
    }

    fun createShareFilesIntent(items: List<DownloadInfo>): Intent? {
        val uris = ArrayList<Uri>()
        items.forEach { info ->
            val fileUriStr = storage.getFileUri(info.dirPath, info.fileName) ?: return@forEach
            val uri = fileUriStr.toUri()
            val contentUri = if (uri.scheme == "file") {
                val file = File(uri.path ?: return@forEach)
                if (!file.exists()) return@forEach
                runCatching {
                    FileProvider.getUriForFile(app, "${app.packageName}.provider", file)
                }.getOrNull() ?: return@forEach
            } else {
                uri
            }
            uris.add(contentUri)
        }
        if (uris.isEmpty()) return null

        return if (uris.size == 1) {
            val mime = items.firstOrNull()?.mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun createShareUrlIntent(urls: List<String>): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, urls.joinToString("\n"))
    }

    companion object {
        private const val CACHE_PREFS_NAME = "downloadman_downloads_cache"
        private const val KEY_SNAPSHOT_JSON = "recent_snapshot_v1"
        private const val MAX_CACHED_ITEMS = 40
    }
}

internal fun buildOpenDownloadIntent(
    context: Context,
    storage: DownloadFileStorage,
    info: DownloadInfo
): Intent? {
    val fileUriStr = storage.getFileUri(info.dirPath, info.fileName) ?: return null
    if (DownloadUtils.isApkFile(info.fileName, info.mimeType)) {
        return buildOpenLocationIntents(info.dirPath).firstOrNull()
    }
    val uri = fileUriStr.toUri()
    val contentUri: Uri = if (uri.scheme == "file") {
        val file = File(uri.path ?: return null)
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        }.getOrNull() ?: return null
    } else {
        uri
    }
    return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, info.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

private fun buildOpenLocationIntents(dirPath: String): List<Intent> {
    val candidates = mutableListOf<Intent>()
    val parsedDir = dirPath.toUri()
    if (parsedDir.scheme == "content") {
        runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(parsedDir)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(parsedDir, treeDocId)
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }.getOrNull()?.let { candidates.add(it) }
    } else {
        val localDir = if (parsedDir.scheme == "file") {
            parsedDir.path?.let(::File)
        } else {
            File(dirPath)
        }
        val rootPath = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull()
        val targetPath = localDir?.let { runCatching { it.canonicalPath }.getOrNull() }
        if (rootPath != null && targetPath != null && targetPath.startsWith(rootPath)) {
            val relPath = targetPath.removePrefix(rootPath).trimStart('/')
            if (relPath.isNotEmpty() && !relPath.startsWith("Android/data", ignoreCase = true)) {
                val docUri = DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:$relPath"
                )
                candidates.add(
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }
    candidates.add(
        Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
    return candidates
}

internal fun openDownloadedFile(
    context: Context,
    storage: DownloadFileStorage,
    info: DownloadInfo
) {
    val fileUriStr = storage.getFileUri(info.dirPath, info.fileName)
    if (fileUriStr == null) {
        Toast.makeText(context, R.string.error_file_not_found, Toast.LENGTH_SHORT).show()
        return
    }
    if (DownloadUtils.isApkFile(info.fileName, info.mimeType)) {
        val opened = buildOpenLocationIntents(info.dirPath).any { intent ->
            runCatching { context.startActivity(intent) }.isSuccess
        }
        if (!opened) {
            Toast.makeText(context, R.string.error_no_app_to_open, Toast.LENGTH_SHORT).show()
        }
        return
    }
    val intent = buildOpenDownloadIntent(context, storage, info)
    if (intent == null) {
        Toast.makeText(context, R.string.error_file_not_found, Toast.LENGTH_SHORT).show()
        return
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, R.string.error_no_app_to_open, Toast.LENGTH_SHORT).show()
    }
}
