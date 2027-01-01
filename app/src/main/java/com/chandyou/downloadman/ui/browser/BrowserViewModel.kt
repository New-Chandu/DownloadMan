package com.chandyou.downloadman.ui.browser

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.core.browser.AdblockEngine
import com.chandyou.downloadman.core.browser.DetectedMediaItem
import com.chandyou.downloadman.core.browser.MediaVariant
import com.chandyou.downloadman.core.browser.VideoExtractor
import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.BrowserBookmark
import com.chandyou.downloadman.core.model.BrowserScript
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.SitePermissionDecision
import com.chandyou.downloadman.core.settings.SitePermissionType
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.service.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val groupId: String? = null,
    val title: String = "",
    val url: String = "",
    val addressText: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val isSecure: Boolean = false,
    val isBookmarked: Boolean = false,
    val isDesktopMode: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedCount: Int = 0,
    val detectedMedia: List<DetectedMediaItem> = emptyList()
)

data class TabGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorArgb: Long = GROUP_COLORS.first(),
    val collapsed: Boolean = false
) {
    companion object {
        val GROUP_COLORS = listOf(
            0xFF3B82F6L,
            0xFF10B981L,
            0xFFF59E0BL,
            0xFFEF4444L,
            0xFF8B5CF6L,
            0xFF06B6D4L
        )
    }
}

data class PendingBrowserDownload(
    val url: String,
    val referer: String = "",
    val userAgent: String = "",
    val extraHeaders: Map<String, String> = emptyMap(),
    val audioUrl: String = "",
    val suggestedFileName: String = ""
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: String = "",
    val groups: List<TabGroup> = emptyList(),
    val recentlyClosedTabs: List<BrowserTab> = emptyList(),
    val pendingDownload: PendingBrowserDownload? = null,
    val elementPickerActive: Boolean = false,
    val videoPickerActive: Boolean = false,
    val selectedElementSelector: String? = null,
    val selectedElementPreview: String? = null,
    val selectedElementChainSize: Int = 0,
    val selectedElementDepth: Int = 0
) {
    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
}

internal fun resolveHttpsUpgradeTarget(
    url: String,
    httpsOnly: Boolean,
    exceptionsHosts: Set<String>,
    alreadyAttemptedForUrl: Boolean
): String? {
    if (!httpsOnly || alreadyAttemptedForUrl) return null
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true)) return null
    val host = AppSettings.normalizeHostKey(AdblockEngine.extractHost(trimmed))
    if (host.isNotEmpty() && host in exceptionsHosts) return null
    // Skip local loopback/LAN raw IPs which rarely serve valid TLS certs.
    if (host == "localhost" || host == "127.0.0.1" || host.startsWith("192.168.") || host.startsWith("10.")) {
        return null
    }
    return "https://" + trimmed.substring(7)
}

data class VideoOnlyExtractionState(
    val requestUrl: String = "",
    val isLoading: Boolean = false,
    val media: List<DetectedMediaItem> = emptyList(),
    val error: String? = null,
    val requestId: Long = 0L
)

/**
 * Pure state transitions for tabs and tab groups so behavior can be verified in JVM tests.
 */
object BrowserTabReducer {
    fun initial(startPageUrl: String): BrowserUiState {
        val tab = BrowserTab(url = startPageUrl, addressText = startPageUrl)
        return BrowserUiState(tabs = listOf(tab), activeTabId = tab.id)
    }

    fun newTab(
        state: BrowserUiState,
        startPageUrl: String,
        targetUrl: String? = null,
        groupId: String? = null,
        select: Boolean = true
    ): BrowserUiState {
        val resolved = targetUrl?.takeIf { it.isNotBlank() } ?: startPageUrl
        val tab = BrowserTab(
            groupId = groupId,
            url = resolved,
            addressText = resolved,
            isSecure = resolved.startsWith("https://", ignoreCase = true)
        )
        return state.copy(
            tabs = state.tabs + tab,
            activeTabId = if (select) tab.id else state.activeTabId
        )
    }

    /**
     * Brave-style child tab creation: inherits source tab's group, or auto-creates a group
     * containing both the source tab and the new tab when the source tab isn't grouped yet.
     */
    fun openChildTabFrom(
        state: BrowserUiState,
        sourceTabId: String,
        startPageUrl: String,
        targetUrl: String? = null
    ): BrowserUiState {
        val sourceTab = state.tabs.firstOrNull { it.id == sourceTabId }
            ?: return newTab(state, startPageUrl, targetUrl, select = true)
        val existingGroupId = sourceTab.groupId?.takeIf { gid -> state.groups.any { it.id == gid } }
        val baseState = if (existingGroupId != null) {
            state
        } else {
            val groupName = "Group ${state.groups.size + 1}"
            val color = TabGroup.GROUP_COLORS[state.groups.size % TabGroup.GROUP_COLORS.size]
            val group = TabGroup(name = groupName, colorArgb = color)
            state.copy(
                tabs = state.tabs.map { if (it.id == sourceTab.id) it.copy(groupId = group.id) else it },
                groups = state.groups + group
            )
        }
        val groupId = existingGroupId ?: baseState.groups.last().id
        val sourceIdx = baseState.tabs.indexOfFirst { it.id == sourceTab.id }
        val resolved = targetUrl?.takeIf { it.isNotBlank() } ?: startPageUrl
        val child = BrowserTab(
            groupId = groupId,
            url = resolved,
            addressText = resolved,
            isSecure = resolved.startsWith("https://", ignoreCase = true)
        )
        val nextTabs = if (sourceIdx >= 0 && sourceIdx < baseState.tabs.lastIndex) {
            baseState.tabs.toMutableList().apply { add(sourceIdx + 1, child) }
        } else {
            baseState.tabs + child
        }
        return baseState.copy(tabs = nextTabs, activeTabId = child.id)
    }

    fun selectTab(state: BrowserUiState, tabId: String): BrowserUiState {
        if (state.tabs.none { it.id == tabId }) return state
        return state.copy(
            activeTabId = tabId,
            elementPickerActive = false,
            selectedElementSelector = null,
            selectedElementPreview = null,
            selectedElementChainSize = 0,
            selectedElementDepth = 0
        )
    }

    fun closeTab(state: BrowserUiState, tabId: String, startPageUrl: String): BrowserUiState {
        val idx = state.tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return state
        val closingTab = state.tabs[idx]
        val closedHistory = if (closingTab.url.isNotBlank()) {
            (listOf(closingTab) + state.recentlyClosedTabs).take(10)
        } else {
            state.recentlyClosedTabs
        }
        val remaining = state.tabs.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val replacement = BrowserTab(url = startPageUrl, addressText = startPageUrl)
            return state.copy(
                tabs = listOf(replacement),
                activeTabId = replacement.id,
                recentlyClosedTabs = closedHistory,
                elementPickerActive = false,
                selectedElementSelector = null,
                selectedElementPreview = null,
                selectedElementChainSize = 0,
                selectedElementDepth = 0
            )
        }
        val nextActive = if (state.activeTabId == tabId) {
            remaining[idx.coerceAtMost(remaining.lastIndex)].id
        } else {
            state.activeTabId
        }
        return state.copy(
            tabs = remaining,
            activeTabId = nextActive,
            recentlyClosedTabs = closedHistory,
            elementPickerActive = false,
            selectedElementSelector = null,
            selectedElementPreview = null,
            selectedElementChainSize = 0,
            selectedElementDepth = 0
        )
    }

    fun reopenLastClosedTab(state: BrowserUiState): Pair<BrowserUiState, String?> {
        val last = state.recentlyClosedTabs.firstOrNull() ?: return state to null
        val restored = last.copy(
            id = UUID.randomUUID().toString(),
            isLoading = false,
            progress = 0,
            detectedMedia = emptyList()
        )
        return state.copy(
            tabs = state.tabs + restored,
            activeTabId = restored.id,
            recentlyClosedTabs = state.recentlyClosedTabs.drop(1)
        ) to restored.id
    }

    fun setGroupColor(state: BrowserUiState, groupId: String, colorArgb: Long): BrowserUiState =
        state.copy(
            groups = state.groups.map { if (it.id == groupId) it.copy(colorArgb = colorArgb) else it }
        )

    fun assignTabsToGroup(state: BrowserUiState, tabIds: Set<String>, groupId: String?): BrowserUiState {
        val validGroupId = groupId?.takeIf { id -> state.groups.any { it.id == id } }
        return state.copy(
            tabs = state.tabs.map { if (it.id in tabIds) it.copy(groupId = validGroupId) else it }
        )
    }

    fun createGroup(
        state: BrowserUiState,
        name: String,
        initialTabId: String? = null
    ): Pair<BrowserUiState, String?> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return state to null
        val color = TabGroup.GROUP_COLORS[state.groups.size % TabGroup.GROUP_COLORS.size]
        val group = TabGroup(name = cleanName, colorArgb = color)
        val nextTabs = if (initialTabId != null) {
            state.tabs.map { if (it.id == initialTabId) it.copy(groupId = group.id) else it }
        } else {
            state.tabs
        }
        return state.copy(tabs = nextTabs, groups = state.groups + group) to group.id
    }

    fun renameGroup(state: BrowserUiState, groupId: String, newName: String): BrowserUiState {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return state
        return state.copy(
            groups = state.groups.map { if (it.id == groupId) it.copy(name = cleanName) else it }
        )
    }

    fun toggleGroupCollapsed(state: BrowserUiState, groupId: String): BrowserUiState =
        state.copy(
            groups = state.groups.map { if (it.id == groupId) it.copy(collapsed = !it.collapsed) else it }
        )

    fun assignTabToGroup(state: BrowserUiState, tabId: String, groupId: String?): BrowserUiState {
        val validGroupId = groupId?.takeIf { id -> state.groups.any { it.id == id } }
        return state.copy(
            tabs = state.tabs.map { if (it.id == tabId) it.copy(groupId = validGroupId) else it }
        )
    }

    /** Joins sourceTabId into targetTabId's group (or creates a new group for both if ungrouped). */
    fun groupTabsTogether(
        state: BrowserUiState,
        sourceTabId: String,
        targetTabId: String
    ): Pair<BrowserUiState, String?> {
        if (sourceTabId == targetTabId) return state to null
        val source = state.tabs.firstOrNull { it.id == sourceTabId } ?: return state to null
        val target = state.tabs.firstOrNull { it.id == targetTabId } ?: return state to null
        val existingTargetGroup = target.groupId?.takeIf { gid -> state.groups.any { it.id == gid } }
        if (existingTargetGroup != null) {
            return assignTabToGroup(state, sourceTabId, existingTargetGroup) to existingTargetGroup
        }
        val existingSourceGroup = source.groupId?.takeIf { gid -> state.groups.any { it.id == gid } }
        if (existingSourceGroup != null) {
            return assignTabToGroup(state, targetTabId, existingSourceGroup) to existingSourceGroup
        }
        val color = TabGroup.GROUP_COLORS[state.groups.size % TabGroup.GROUP_COLORS.size]
        val groupName = "Group ${state.groups.size + 1}"
        val group = TabGroup(name = groupName, colorArgb = color)
        val nextTabs = state.tabs.map { tab ->
            if (tab.id == sourceTabId || tab.id == targetTabId) tab.copy(groupId = group.id) else tab
        }
        return state.copy(tabs = nextTabs, groups = state.groups + group) to group.id
    }

    fun deleteGroup(
        state: BrowserUiState,
        groupId: String,
        closeTabs: Boolean,
        startPageUrl: String
    ): BrowserUiState {
        val nextGroups = state.groups.filterNot { it.id == groupId }
        if (!closeTabs) {
            return state.copy(
                tabs = state.tabs.map { if (it.groupId == groupId) it.copy(groupId = null) else it },
                groups = nextGroups
            )
        }
        val remainingTabs = state.tabs.filterNot { it.groupId == groupId }
        return if (remainingTabs.isEmpty()) {
            val replacement = BrowserTab(url = startPageUrl, addressText = startPageUrl)
            state.copy(tabs = listOf(replacement), activeTabId = replacement.id, groups = nextGroups)
        } else {
            val nextActive = if (remainingTabs.any { it.id == state.activeTabId }) {
                state.activeTabId
            } else {
                remainingTabs.first().id
            }
            state.copy(tabs = remainingTabs, activeTabId = nextActive, groups = nextGroups)
        }
    }

    fun updateTab(state: BrowserUiState, tabId: String, transform: (BrowserTab) -> BrowserTab): BrowserUiState =
        state.copy(tabs = state.tabs.map { if (it.id == tabId) transform(it) else it })

    fun resetMediaForNavigation(state: BrowserUiState, tabId: String, newUrl: String): BrowserUiState =
        updateTab(state, tabId) { tab ->
            tab.copy(
                url = newUrl,
                addressText = newUrl,
                isSecure = newUrl.startsWith("https://", ignoreCase = true),
                detectedMedia = emptyList()
            )
        }

    fun mergeDetectedMedia(
        current: List<DetectedMediaItem>,
        incoming: DetectedMediaItem
    ): List<DetectedMediaItem> {
        if (incoming.url.isBlank()) return current
        val incomingIsBlob = incoming.url.startsWith("blob:", ignoreCase = true)
        val incomingIsSegment = incoming.sourceType == "Segment" ||
            VideoExtractor.isLikelyMediaSegmentUrl(incoming.url)

        // Cloud players often expose a new 20–30 second URL for every request.
        // Promote those URLs to their stable stream endpoint when possible so
        // the detector shows one playable item instead of a segment list.
        if (incomingIsSegment) {
            val canonicalUrl = VideoExtractor.canonicalizeSegmentUrl(incoming.url)
            if (!canonicalUrl.isNullOrBlank() && canonicalUrl != incoming.url) {
                val promotedType = VideoExtractor.classifyMediaUrl(canonicalUrl, incoming.pageUrl)
                    ?.takeUnless { it == "Segment" }
                    ?: "Stream"
                return mergeDetectedMedia(
                    current,
                    incoming.copy(
                        url = canonicalUrl,
                        sourceType = promotedType,
                        isPlayableInApp = true,
                        statusNote = incoming.statusNote.ifBlank { "Merged segmented stream" }
                    )
                )
            }
        }

        val hasResolvedReal = current.any {
            it.isPlayableInApp && !it.url.startsWith("blob:", ignoreCase = true) && it.sourceType != "Segment"
        }
        if (incomingIsBlob && hasResolvedReal) return current
        if (incomingIsSegment && hasResolvedReal) return current

        // Collapse multiple feed blob: placeholders into one active fallback slot instead of flooding the sheet.
        if (incomingIsBlob) {
            val existingBlobIdx = current.indexOfFirst { it.url.startsWith("blob:", ignoreCase = true) }
            if (existingBlobIdx >= 0) {
                val previous = current[existingBlobIdx]
                val preferIncoming = !incoming.isPaused || previous.isPaused
                if (!preferIncoming) return current
                val updated = incoming.copy(
                    title = if (incoming.title.isNotBlank() && incoming.title != "Page Video") incoming.title else previous.title,
                    thumbnailUrl = incoming.thumbnailUrl.ifBlank { previous.thumbnailUrl },
                    resolution = incoming.resolution.ifBlank { previous.resolution },
                    durationSec = maxOf(incoming.durationSec, previous.durationSec)
                )
                return current.toMutableList().apply { set(existingBlobIdx, updated) }
            }
        }

        if (incomingIsSegment) {
            val sessionKey = VideoExtractor.mediaSessionKey(incoming.url)
            val existingSegment = current.indexOfFirst {
                it.sourceType == "Segment" && VideoExtractor.mediaSessionKey(it.url) == sessionKey
            }
            if (existingSegment >= 0) {
                val previous = current[existingSegment]
                val merged = previous.copy(
                    title = incoming.title.ifBlank { previous.title },
                    capturedHeaders = previous.capturedHeaders + incoming.capturedHeaders,
                    thumbnailUrl = incoming.thumbnailUrl.ifBlank { previous.thumbnailUrl },
                    statusNote = incoming.statusNote.ifBlank { previous.statusNote }
                )
                return current.toMutableList().apply { set(existingSegment, merged) }
            }
        }

        val tbQuality = VideoExtractor.extractTeraBoxQualityLabel(incoming.url)
        val normalizedIncoming = if (tbQuality != null && incoming.variants.isEmpty()) {
            val bw = (tbQuality.removeSuffix("p").toLongOrNull() ?: 0L) * 1_000L
            incoming.copy(
                qualityLabel = tbQuality,
                variants = listOf(MediaVariant(label = tbQuality, url = incoming.url, bandwidth = bw))
            )
        } else {
            incoming
        }

        val incomingKey = VideoExtractor.normalizeMediaUrlKey(normalizedIncoming.url)
        val incomingSessionKey = VideoExtractor.mediaSessionKey(normalizedIncoming.url)
        val incomingPlayableReal = normalizedIncoming.isPlayableInApp && !incomingIsBlob && normalizedIncoming.sourceType != "Segment"
        val incomingIsPlaylistOrMuxed = normalizedIncoming.sourceType in setOf("Stream", "Video", "Dual HD", "Audio+Video")

        var list = current
        if (incomingPlayableReal) {
            list = list.filterNot { it.url.startsWith("blob:", ignoreCase = true) }
        }
        if (incomingIsPlaylistOrMuxed) {
            list = list.filterNot { it.sourceType == "Segment" }
        }

        val existingIdx = list.indexOfFirst {
            VideoExtractor.normalizeMediaUrlKey(it.url) == incomingKey ||
                (incomingSessionKey.startsWith("terabox://") && VideoExtractor.mediaSessionKey(it.url) == incomingSessionKey)
        }
        if (existingIdx >= 0) {
            val prev = list[existingIdx]
            val mergedVariants = (prev.variants + normalizedIncoming.variants)
                .distinctBy { "${it.label}|${VideoExtractor.normalizeMediaUrlKey(it.url)}" }
                .sortedByDescending { it.bandwidth }
            val topVariant = mergedVariants.firstOrNull()
            val merged = prev.copy(
                url = topVariant?.url ?: prev.url,
                title = if (normalizedIncoming.title.isNotBlank() && normalizedIncoming.title != "Video") normalizedIncoming.title else prev.title,
                sourceType = if (normalizedIncoming.sourceType == "Dual HD" || prev.sourceType == "Segment") normalizedIncoming.sourceType else prev.sourceType,
                domIndex = if (normalizedIncoming.domIndex >= 0) normalizedIncoming.domIndex else prev.domIndex,
                resolution = normalizedIncoming.resolution.ifBlank { prev.resolution },
                durationSec = if (normalizedIncoming.durationSec > 0) normalizedIncoming.durationSec else prev.durationSec,
                thumbnailUrl = normalizedIncoming.thumbnailUrl.ifBlank { prev.thumbnailUrl },
                audioUrl = normalizedIncoming.audioUrl.ifBlank { prev.audioUrl },
                qualityLabel = topVariant?.label ?: normalizedIncoming.qualityLabel.ifBlank { prev.qualityLabel },
                variants = mergedVariants,
                capturedHeaders = prev.capturedHeaders + normalizedIncoming.capturedHeaders,
                isPaused = if (normalizedIncoming.domIndex >= 0) normalizedIncoming.isPaused else prev.isPaused,
                isPlayableInApp = prev.isPlayableInApp || normalizedIncoming.isPlayableInApp,
                statusNote = normalizedIncoming.statusNote.ifBlank { prev.statusNote }
            )
            return list.toMutableList().apply { set(existingIdx, merged) }
        }
        val combined = list + normalizedIncoming
        return combined.sortedByDescending {
            when (it.sourceType) {
                "Dual HD" -> 5
                "Stream" -> 4
                "Video", "Audio+Video" -> 3
                "Page Video" -> 2
                "Segment" -> 1
                else -> 0
            }
        }.take(24)
    }
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DownloadManApp
    private val repo = app.repository
    val settingsStore = app.settingsStore

    private val _uiState = MutableStateFlow(
        BrowserTabReducer.initial(settingsStore.settings.value.browserStartPage)
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _videoOnlyExtraction = MutableStateFlow(VideoOnlyExtractionState())
    val videoOnlyExtraction: StateFlow<VideoOnlyExtractionState> = _videoOnlyExtraction.asStateFlow()

    val bookmarks: StateFlow<List<BrowserBookmark>> = repo.observeBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val browserScripts: StateFlow<List<BrowserScript>> = repo.observeBrowserScripts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessionStartMs: Long = System.currentTimeMillis()

    val downloads: StateFlow<List<InfoAndPieces>> = repo.observeAllInfoAndPieces()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessionDownloads: StateFlow<List<InfoAndPieces>> = downloads.map { list ->
        list.filter { item ->
            !StatusCode.isStatusCompleted(item.info.statusCode) ||
                item.info.lastModify >= sessionStartMs ||
                item.info.dateAdded >= sessionStartMs
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val tabHosts = ConcurrentHashMap<String, String>()
    private val tabUrls = ConcurrentHashMap<String, String>()
    private val tabNavGenerations = ConcurrentHashMap<String, AtomicInteger>()
    private val stoppedMediaKeysByTab = ConcurrentHashMap<String, MutableSet<String>>()
    private val deepExtractedKeysByTab = ConcurrentHashMap<String, String>()
    private val customDomainRuleCache = AtomicReference<Set<String>>(emptySet())
    private val customNetworkRulesCache = AtomicReference(AdblockEngine.IndexedNetworkRules())
    private val _cosmeticIndex = MutableStateFlow(AdblockEngine.indexCosmeticRules(emptyList()))
    val cosmeticIndex: StateFlow<AdblockEngine.IndexedCosmeticRules> = _cosmeticIndex.asStateFlow()
    private val pendingBlockedByTab = ConcurrentHashMap<String, AtomicInteger>()
    private val deepExtractionJobsByTab = ConcurrentHashMap<String, Job>()
    private var blockedFlushJob: Job? = null

    init {
        val initialTab = _uiState.value.tabs.first()
        tabHosts[initialTab.id] = AdblockEngine.extractHost(initialTab.url)
        tabUrls[initialTab.id] = initialTab.url
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                repo.observeAdblockRules(),
                repo.observeAdblockSources()
            ) { rules, sources ->
                val disabledSourceIds = sources.asSequence()
                    .filter { !it.enabled }
                    .mapTo(HashSet()) { it.id }
                val activeRules = if (disabledSourceIds.isEmpty()) {
                    rules
                } else {
                    rules.filter { it.sourceId == 0L || it.sourceId !in disabledSourceIds }
                }
                AdblockEngine.indexNetworkRules(activeRules) to AdblockEngine.indexCosmeticRules(activeRules)
            }.collect { (netIndex, cosmeticIdx) ->
                customNetworkRulesCache.set(netIndex)
                customDomainRuleCache.set(netIndex.domainRules)
                _cosmeticIndex.value = cosmeticIdx
            }
        }
    }

    fun startPageUrl(): String = settingsStore.settings.value.browserStartPage

    fun resolveInputUrl(rawInput: String): String =
        DownloadUtils.resolveBrowserInput(rawInput, settingsStore.settings.value.browserSearchEngine)

    fun setTabHost(tabId: String, url: String) {
        val host = AdblockEngine.extractHost(url)
        if (host.isNotEmpty()) {
            tabHosts[tabId] = host
        }
        if (url.isNotBlank()) {
            tabUrls[tabId] = url
        }
    }

    fun prepareNavigation(tabId: String, url: String) {
        val previousUrl = tabUrls[tabId].orEmpty()
        if (!previousUrl.equals(url, ignoreCase = true)) {
            tabNavGenerations.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
            stoppedMediaKeysByTab.remove(tabId)
            deepExtractedKeysByTab.remove(tabId)
            _uiState.update { state -> BrowserTabReducer.resetMediaForNavigation(state, tabId, url) }
        }
        setTabHost(tabId, url)
    }

    fun resetMediaForReload(tabId: String) {
        tabNavGenerations.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
        stoppedMediaKeysByTab.remove(tabId)
        deepExtractedKeysByTab.remove(tabId)
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { it.copy(detectedMedia = emptyList()) }
        }
    }

    fun currentCustomDomainRules(): Set<String> = customDomainRuleCache.get()

    fun shouldBlockRequest(
        tabId: String,
        requestUrl: String,
        isMainFrame: Boolean,
        refererUrl: String = ""
    ): Boolean {
        val refererHost = AdblockEngine.extractHost(refererUrl)
        val pageHost = refererHost.ifBlank { tabHosts[tabId].orEmpty() }
        val settings = settingsStore.settings.value
        val blocked = AdblockEngine.shouldBlockRequestIndexed(
            pageHost = pageHost,
            requestUrl = requestUrl,
            isMainFrame = isMainFrame,
            adblockEnabled = settings.adblockEnabled,
            aggressive = settings.isAggressiveEnabledForHost(pageHost),
            pausedHosts = settings.adblockPausedHosts,
            networkRules = customNetworkRulesCache.get()
        )
        if (blocked) {
            incrementBlockedCount(tabId)
        }
        return blocked
    }

    fun shouldBlockServiceWorkerRequest(
        requestUrl: String,
        refererUrl: String = ""
    ): Boolean {
        val pageHost = AdblockEngine.extractHost(refererUrl).ifBlank { AdblockEngine.extractHost(requestUrl) }
        val settings = settingsStore.settings.value
        return AdblockEngine.shouldBlockRequestIndexed(
            pageHost = pageHost,
            requestUrl = requestUrl,
            isMainFrame = false,
            adblockEnabled = settings.adblockEnabled,
            aggressive = settings.isAggressiveEnabledForHost(pageHost),
            pausedHosts = settings.adblockPausedHosts,
            networkRules = customNetworkRulesCache.get()
        )
    }

    fun newTab(
        url: String? = null,
        groupId: String? = null,
        select: Boolean = true
    ): String {
        val start = startPageUrl()
        val resolved = url?.takeIf { it.isNotBlank() }?.let(::resolveInputUrl) ?: start
        _uiState.update { BrowserTabReducer.newTab(it, start, resolved, groupId, select) }
        val newTab = _uiState.value.tabs.last()
        setTabHost(newTab.id, resolved)
        return newTab.id
    }

    fun openChildTabFrom(
        sourceTabId: String,
        url: String? = null
    ): String {
        val start = startPageUrl()
        val resolved = url?.takeIf { it.isNotBlank() }?.let(::resolveInputUrl) ?: start
        var createdId = ""
        _uiState.update { state ->
            val next = BrowserTabReducer.openChildTabFrom(state, sourceTabId, start, resolved)
            createdId = next.activeTabId
            next
        }
        if (createdId.isNotEmpty()) {
            setTabHost(createdId, resolved)
        }
        return createdId
    }

    fun selectTab(tabId: String) {
        _uiState.update { BrowserTabReducer.selectTab(it, tabId) }
    }

    fun switchAdjacentTab(delta: Int): String? {
        val state = _uiState.value
        if (state.tabs.size <= 1 || delta == 0) return null
        val curIdx = state.tabs.indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)
        val nextIdx = (curIdx + delta).coerceIn(0, state.tabs.lastIndex)
        if (nextIdx == curIdx) return null
        val nextId = state.tabs[nextIdx].id
        selectTab(nextId)
        return nextId
    }

    fun reopenClosedTab(): String? {
        var reopenedId: String? = null
        _uiState.update { state ->
            val (next, id) = BrowserTabReducer.reopenLastClosedTab(state)
            reopenedId = id
            next
        }
        reopenedId?.let { id ->
            _uiState.value.tabs.firstOrNull { it.id == id }?.let { setTabHost(id, it.url) }
        }
        return reopenedId
    }

    fun closeTab(tabId: String) {
        val closingTab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val closingHost = closingTab?.let { AdblockEngine.extractHost(it.url) }.orEmpty()
        val settings = settingsStore.settings.value
        if (closingHost.isNotEmpty() && settings.isAutoClearSiteDataForHost(closingHost)) {
            clearHostSiteData(closingTab?.url.orEmpty().ifBlank { closingHost })
        }
        val start = startPageUrl()
        tabHosts.remove(tabId)
        tabUrls.remove(tabId)
        tabNavGenerations.remove(tabId)
        stoppedMediaKeysByTab.remove(tabId)
        deepExtractedKeysByTab.remove(tabId)
        deepExtractionJobsByTab.remove(tabId)?.cancel()
        _uiState.update { BrowserTabReducer.closeTab(it, tabId, start) }
        _uiState.value.activeTab?.let { setTabHost(it.id, it.url) }
    }

    fun closeAllTabsAndReset() {
        val settings = settingsStore.settings.value
        _uiState.value.tabs.forEach { tab ->
            val host = AdblockEngine.extractHost(tab.url)
            if (host.isNotEmpty() && settings.isAutoClearSiteDataForHost(host)) {
                clearHostSiteData(tab.url.ifBlank { host })
            }
        }
        deepExtractionJobsByTab.values.forEach { it.cancel() }
        deepExtractionJobsByTab.clear()
        blockedFlushJob?.cancel()
        blockedFlushJob = null
        pendingBlockedByTab.clear()
        tabHosts.clear()
        tabUrls.clear()
        tabNavGenerations.clear()
        stoppedMediaKeysByTab.clear()
        deepExtractedKeysByTab.clear()
        val fresh = BrowserTabReducer.initial(startPageUrl())
        _uiState.value = fresh
        fresh.activeTab?.let { setTabHost(it.id, it.url) }
    }

    fun setGroupColor(groupId: String, colorArgb: Long) {
        _uiState.update { BrowserTabReducer.setGroupColor(it, groupId, colorArgb) }
    }

    fun assignTabsToGroup(tabIds: Set<String>, groupId: String?) {
        _uiState.update { BrowserTabReducer.assignTabsToGroup(it, tabIds, groupId) }
    }

    fun setHostTextZoom(host: String, zoomPercent: Int) {
        settingsStore.update { it.withHostTextZoom(host, zoomPercent) }
    }

    fun setHostPermission(host: String, type: SitePermissionType, decision: SitePermissionDecision) {
        settingsStore.update { it.withHostPermission(host, type, decision) }
    }

    fun allowHttpException(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        settingsStore.update { it.copy(httpsExceptionsHosts = it.httpsExceptionsHosts + normalized) }
    }

    fun toggleThirdPartyCookiesForHost(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) {
            settingsStore.update { it.copy(browserBlockThirdPartyCookies = !it.browserBlockThirdPartyCookies) }
            return
        }
        settingsStore.update { current ->
            val nextBlocked = !current.isThirdPartyCookiesBlockedForHost(normalized)
            if (nextBlocked) {
                current.copy(
                    siteBlockThirdPartyCookiesHosts = current.siteBlockThirdPartyCookiesHosts + normalized,
                    siteAllowThirdPartyCookiesHosts = current.siteAllowThirdPartyCookiesHosts - normalized
                )
            } else {
                current.copy(
                    siteBlockThirdPartyCookiesHosts = current.siteBlockThirdPartyCookiesHosts - normalized,
                    siteAllowThirdPartyCookiesHosts = current.siteAllowThirdPartyCookiesHosts + normalized
                )
            }
        }
    }

    fun toggleStrictRefererForHost(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) {
            settingsStore.update { it.copy(browserStrictReferer = !it.browserStrictReferer) }
            return
        }
        settingsStore.update { current ->
            val nextEnabled = !current.isStrictRefererForHost(normalized)
            if (nextEnabled) {
                current.copy(
                    siteStrictRefererHosts = current.siteStrictRefererHosts + normalized,
                    siteStrictRefererDisabledHosts = current.siteStrictRefererDisabledHosts - normalized
                )
            } else {
                current.copy(
                    siteStrictRefererHosts = current.siteStrictRefererHosts - normalized,
                    siteStrictRefererDisabledHosts = current.siteStrictRefererDisabledHosts + normalized
                )
            }
        }
    }

    fun toggleAutoClearSiteDataForHost(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        settingsStore.update { current ->
            current.copy(autoClearSiteDataHosts = toggleHostSet(current.autoClearSiteDataHosts, normalized))
        }
    }

    fun getCookiesPreviewForHost(urlOrHost: String): List<Pair<String, String>> {
        val candidateUrl = if (urlOrHost.startsWith("http")) urlOrHost else "https://${normalizeHost(urlOrHost)}"
        val raw = runCatching { CookieManager.getInstance().getCookie(candidateUrl) }.getOrNull().orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(';')
            .mapNotNull { part ->
                val clean = part.trim()
                val eq = clean.indexOf('=')
                if (eq > 0) clean.substring(0, eq).trim() to clean.substring(eq + 1).trim() else null
            }
    }

    private fun siteOriginsFor(urlOrHost: String): Pair<String, List<String>>? {
        val host = if (urlOrHost.startsWith("http")) AdblockEngine.extractHost(urlOrHost) else normalizeHost(urlOrHost)
        if (host.isEmpty()) return null
        return host to listOf("https://$host", "http://$host", "https://www.$host", "http://www.$host")
    }

    fun clearHostCookies(urlOrHost: String) {
        val (_, origins) = siteOriginsFor(urlOrHost) ?: return
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
        origins.forEach { origin ->
            val cookieStr = runCatching { cm.getCookie(origin) }.getOrNull().orEmpty()
            if (cookieStr.isNotBlank()) {
                cookieStr.split(';').forEach { pair ->
                    val name = pair.trim().substringBefore('=').trim()
                    if (name.isNotEmpty()) {
                        cm.setCookie(origin, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                    }
                }
            }
        }
        runCatching { cm.flush() }
    }

    fun clearHostStorage(urlOrHost: String) {
        val (_, origins) = siteOriginsFor(urlOrHost) ?: return
        origins.forEach { origin ->
            runCatching { WebStorage.getInstance().deleteOrigin(origin) }
        }
    }

    fun clearHostPermissionsAndOverrides(urlOrHost: String) {
        val (host, _) = siteOriginsFor(urlOrHost) ?: return
        settingsStore.update { it.withoutHostOverrides(host) }
    }

    fun clearHostSiteData(urlOrHost: String) {
        clearHostStorage(urlOrHost)
        clearHostCookies(urlOrHost)
    }

    fun clearHostAllData(urlOrHost: String) {
        val (host, _) = siteOriginsFor(urlOrHost) ?: return
        clearHostStorage(urlOrHost)
        clearHostCookies(urlOrHost)
        clearHostPermissionsAndOverrides(host)
        clearHostCssRules(host)
    }

    fun createGroup(name: String, initialTabId: String? = null): String? {
        var createdId: String? = null
        _uiState.update { state ->
            val (next, id) = BrowserTabReducer.createGroup(state, name, initialTabId)
            createdId = id
            next
        }
        return createdId
    }

    fun renameGroup(groupId: String, newName: String) {
        _uiState.update { BrowserTabReducer.renameGroup(it, groupId, newName) }
    }

    fun toggleGroupCollapsed(groupId: String) {
        _uiState.update { BrowserTabReducer.toggleGroupCollapsed(it, groupId) }
    }

    fun assignTabToGroup(tabId: String, groupId: String?) {
        _uiState.update { BrowserTabReducer.assignTabToGroup(it, tabId, groupId) }
    }

    fun groupTabsTogether(sourceTabId: String, targetTabId: String): String? {
        var resultGroupId: String? = null
        _uiState.update { state ->
            val (next, gid) = BrowserTabReducer.groupTabsTogether(state, sourceTabId, targetTabId)
            resultGroupId = gid
            next
        }
        return resultGroupId
    }

    fun deleteGroup(groupId: String, closeTabs: Boolean) {
        val start = startPageUrl()
        _uiState.update { BrowserTabReducer.deleteGroup(it, groupId, closeTabs, start) }
    }

    fun updateAddressText(value: String) {
        _uiState.update { state ->
            val id = state.activeTabId
            BrowserTabReducer.updateTab(state, id) { it.copy(addressText = value) }
        }
    }

    fun onPageStarted(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) {
        val navigatedToDifferentUrl = !tabUrls[tabId].orEmpty().equals(url, ignoreCase = true)
        if (navigatedToDifferentUrl) {
            tabNavGenerations.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
            stoppedMediaKeysByTab.remove(tabId)
            deepExtractedKeysByTab.remove(tabId)
        }
        setTabHost(tabId, url)
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(
                    addressText = url,
                    url = url,
                    isSecure = url.startsWith("https://", ignoreCase = true),
                    isLoading = true,
                    isBookmarked = false,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    blockedCount = if (navigatedToDifferentUrl || !tab.isLoading) 0 else tab.blockedCount,
                    detectedMedia = if (navigatedToDifferentUrl) emptyList() else tab.detectedMedia
                )
            }
        }
    }

    fun onNavigationHistoryUpdated(
        tabId: String,
        url: String,
        isReload: Boolean,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val prevUrl = tabUrls[tabId].orEmpty()
        val urlChanged = url.isNotBlank() && !prevUrl.equals(url, ignoreCase = true)
        if (!urlChanged && !isReload) return
        tabNavGenerations.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
        stoppedMediaKeysByTab.remove(tabId)
        deepExtractedKeysByTab.remove(tabId)
        setTabHost(tabId, url)
        _uiState.update { state ->
            val resetState = BrowserTabReducer.resetMediaForNavigation(state, tabId, url)
            BrowserTabReducer.updateTab(resetState, tabId) { tab ->
                tab.copy(
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    blockedCount = if (urlChanged) 0 else tab.blockedCount
                )
            }
        }
    }

    fun onProgressChanged(tabId: String, progress: Int, canGoBack: Boolean, canGoForward: Boolean) {
        val prevTab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val significant = progress == 0 ||
            progress == 100 ||
            kotlin.math.abs(progress - prevTab.progress) >= 10 ||
            canGoBack != prevTab.canGoBack ||
            canGoForward != prevTab.canGoForward ||
            (progress in 1..99) != prevTab.isLoading
        if (!significant) return
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(
                    progress = progress,
                    isLoading = progress in 1..99,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward
                )
            }
        }
    }

    fun onPageFinished(tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(
                    addressText = url,
                    url = url,
                    title = title?.takeIf { it.isNotBlank() } ?: url,
                    isLoading = false,
                    progress = 100,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward
                )
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val bookmarked = repo.getBookmarkByUrl(url) != null
            _uiState.update { state ->
                BrowserTabReducer.updateTab(state, tabId) { it.copy(isBookmarked = bookmarked) }
            }
        }
    }

    private val blockedFlushLock = Any()
    private var videoOnlyExtractionJob: Job? = null

    fun incrementBlockedCount(tabId: String) {
        pendingBlockedByTab.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
        synchronized(blockedFlushLock) {
            if (blockedFlushJob?.isActive == true) return
            blockedFlushJob = viewModelScope.launch {
                delay(350L)
                val snapshot = LinkedHashMap<String, Int>()
                pendingBlockedByTab.forEach { (id, count) ->
                    val n = count.getAndSet(0)
                    if (n > 0) snapshot[id] = n
                }
                if (snapshot.isEmpty()) return@launch
                _uiState.update { state ->
                    state.copy(
                        tabs = state.tabs.map { tab ->
                            val delta = snapshot[tab.id] ?: 0
                            if (delta > 0) tab.copy(blockedCount = tab.blockedCount + delta) else tab
                        }
                    )
                }
            }
        }
    }

    fun toggleDesktopMode() {
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, state.activeTabId) { it.copy(isDesktopMode = !it.isDesktopMode) }
        }
    }

    fun toggleSiteSpoofDesktop(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) {
            settingsStore.update { it.copy(browserSpoofDesktopUa = !it.browserSpoofDesktopUa) }
            return
        }
        settingsStore.update { current ->
            val nextEnabled = !current.isSpoofDesktopForHost(normalized)
            if (nextEnabled) {
                current.copy(
                    spoofDesktopHosts = current.spoofDesktopHosts + normalized,
                    spoofDesktopDisabledHosts = current.spoofDesktopDisabledHosts - normalized
                )
            } else {
                current.copy(
                    spoofDesktopHosts = current.spoofDesktopHosts - normalized,
                    spoofDesktopDisabledHosts = current.spoofDesktopDisabledHosts + normalized
                )
            }
        }
    }

    fun toggleSiteAggressive(host: String, enabled: Boolean) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) {
            settingsStore.update { it.copy(adblockAggressive = enabled) }
            return
        }
        settingsStore.update { current ->
            if (enabled) {
                current.copy(
                    adblockAggressiveHosts = current.adblockAggressiveHosts + normalized,
                    adblockAggressiveDisabledHosts = current.adblockAggressiveDisabledHosts - normalized
                )
            } else {
                current.copy(
                    adblockAggressiveHosts = current.adblockAggressiveHosts - normalized,
                    adblockAggressiveDisabledHosts = current.adblockAggressiveDisabledHosts + normalized
                )
            }
        }
    }

    private fun normalizeHost(host: String): String =
        host.trim().lowercase().removePrefix("www.")

    private fun toggleHostSet(current: Set<String>, host: String): Set<String> {
        val h = normalizeHost(host)
        if (h.isEmpty()) return current
        return if (h in current) current - h else current + h
    }

    fun toggleSiteShields(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        settingsStore.update { current ->
            current.copy(adblockPausedHosts = toggleHostSet(current.adblockPausedHosts, normalized))
        }
    }

    fun toggleSitePopupBlocker(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        settingsStore.update { current ->
            val nextBlocked = !current.isPopupBlockedForHost(normalized)
            if (nextBlocked) {
                current.copy(
                    sitePopupBlockedHosts = current.sitePopupBlockedHosts + normalized,
                    sitePopupAllowedHosts = current.sitePopupAllowedHosts - normalized
                )
            } else {
                current.copy(
                    sitePopupBlockedHosts = current.sitePopupBlockedHosts - normalized,
                    sitePopupAllowedHosts = current.sitePopupAllowedHosts + normalized
                )
            }
        }
    }

    fun toggleSiteTimerSkipper(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        settingsStore.update { current ->
            val nextEnabled = !current.isTimerSkipperEnabledForHost(normalized)
            if (nextEnabled) {
                current.copy(
                    timerSkipperHosts = current.timerSkipperHosts + normalized,
                    timerSkipperDisabledHosts = current.timerSkipperDisabledHosts - normalized
                )
            } else {
                current.copy(
                    timerSkipperHosts = current.timerSkipperHosts - normalized,
                    timerSkipperDisabledHosts = current.timerSkipperDisabledHosts + normalized
                )
            }
        }
    }

    fun toggleSiteClickHijackBlocker(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        settingsStore.update { current ->
            val nextBlocked = !current.isClickHijackBlockedForHost(normalized)
            if (nextBlocked) {
                current.copy(
                    clickHijackBlockedHosts = current.clickHijackBlockedHosts + normalized,
                    clickHijackAllowedHosts = current.clickHijackAllowedHosts - normalized
                )
            } else {
                current.copy(
                    clickHijackBlockedHosts = current.clickHijackBlockedHosts - normalized,
                    clickHijackAllowedHosts = current.clickHijackAllowedHosts + normalized
                )
            }
        }
    }

    fun startElementPicker() {
        _uiState.update {
            it.copy(
                elementPickerActive = true,
                videoPickerActive = false,
                selectedElementSelector = null,
                selectedElementPreview = null,
                selectedElementChainSize = 0,
                selectedElementDepth = 0
            )
        }
    }

    fun startVideoPicker() {
        _uiState.update {
            it.copy(
                elementPickerActive = false,
                videoPickerActive = true,
                selectedElementSelector = null,
                selectedElementPreview = null,
                selectedElementChainSize = 0,
                selectedElementDepth = 0
            )
        }
    }

    fun cancelElementPicker() {
        _uiState.update {
            it.copy(
                elementPickerActive = false,
                videoPickerActive = false,
                selectedElementSelector = null,
                selectedElementPreview = null,
                selectedElementChainSize = 0,
                selectedElementDepth = 0
            )
        }
    }

    fun toggleVideoDetectorForHost(host: String) {
        val target = normalizeHost(host)
        if (target.isEmpty()) return
        settingsStore.update { s ->
            val enable = !s.isVideoDetectorEnabledForHost(target)
            s.withVideoDetectorForHost(target, enable)
        }
    }

    fun removeInvalidMediaItem(tabId: String, url: String) {
        val key = VideoExtractor.normalizeMediaUrlKey(url)
        stoppedMediaKeysByTab.getOrPut(tabId) { HashSet() }.add(key)
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(detectedMedia = tab.detectedMedia.filterNot {
                    VideoExtractor.normalizeMediaUrlKey(it.url) == key
                })
            }
        }
    }

    fun extractVideosFromPickedElement(
        tabId: String,
        payloadJson: String,
        userAgent: String,
        onFinished: (foundCount: Int) -> Unit
    ) {
        val gen = currentNavGeneration(tabId)
        val obj = runCatching { org.json.JSONObject(payloadJson) }.getOrNull()
        if (obj == null) {
            onFinished(0)
            return
        }
        val pageUrl = obj.optString("pageUrl").ifBlank { tabUrls[tabId].orEmpty() }
        val fallbackTitle = obj.optString("title").ifBlank {
            _uiState.value.tabs.firstOrNull { it.id == tabId }?.title.orEmpty().ifBlank { "Video" }
        }
        val mediaArr = obj.optJSONArray("media")
        val embedArr = obj.optJSONArray("embeds")
        val linkArr = obj.optJSONArray("links")

        val directItems = ArrayList<DetectedMediaItem>()
        if (mediaArr != null) {
            for (i in 0 until mediaArr.length()) {
                val m = mediaArr.optJSONObject(i) ?: continue
                val u = m.optString("url").trim()
                if (!VideoExtractor.isUsefulMediaUrl(u)) continue
                val kind = m.optString("sourceType").ifBlank {
                    VideoExtractor.classifyMediaUrl(u, tabHosts[tabId].orEmpty()) ?: "Video"
                }
                val candidate = DetectedMediaItem(
                    url = u,
                    title = m.optString("title").ifBlank { fallbackTitle },
                    sourceType = kind,
                    pageUrl = m.optString("pageUrl").ifBlank { pageUrl },
                    resolution = m.optString("resolution"),
                    durationSec = m.optInt("durationSec", 0),
                    thumbnailUrl = m.optString("thumbnailUrl"),
                    isPlayableInApp = kind != "Segment" && !u.startsWith("blob:", ignoreCase = true)
                )
                if (VideoExtractor.isValidPlayableMedia(candidate)) {
                    directItems.add(candidate)
                }
            }
        }

        val targetUrls = ArrayList<String>()
        if (embedArr != null) {
            for (i in 0 until embedArr.length()) {
                val u = embedArr.optString(i).trim()
                if (VideoExtractor.isUsefulMediaUrl(u)) targetUrls.add(u)
            }
        }
        if (linkArr != null && targetUrls.size < 4) {
            for (i in 0 until linkArr.length()) {
                val u = linkArr.optString(i).trim()
                if (VideoExtractor.isUsefulMediaUrl(u) && targetUrls.size < 4) targetUrls.add(u)
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            val allFound = ArrayList<DetectedMediaItem>(directItems)
            if (directItems.isEmpty() && targetUrls.isNotEmpty()) {
                for (target in targetUrls.distinct().take(4)) {
                    val h = runCatching { java.net.URI(target).host.orEmpty() }.getOrDefault("")
                    if (VideoExtractor.isBlockedLocalHost(h)) continue
                    val targetCookie = runCatching {
                        android.webkit.CookieManager.getInstance().getCookie(target)
                    }.getOrNull().orEmpty()
                    val deep = VideoExtractor.fetchDeepMedia(
                        pageUrl = target,
                        userAgent = userAgent,
                        referer = pageUrl.ifBlank { target },
                        cookie = targetCookie,
                        maxEmbedDepth = 1
                    )
                    deep.filter { VideoExtractor.isValidPlayableMedia(it) }.forEach { allFound.add(it) }
                }
            }
            if (gen == currentNavGeneration(tabId) && allFound.isNotEmpty()) {
                val hostKey = tabHosts[tabId].orEmpty()
                if (hostKey.isNotBlank()) {
                    settingsStore.update { it.withVideoDetectorForHost(hostKey, true) }
                }
                _uiState.update { state ->
                    if (gen != currentNavGeneration(tabId)) return@update state
                    BrowserTabReducer.updateTab(state, tabId) { tab ->
                        var media = tab.detectedMedia
                        allFound.forEach { item ->
                            stoppedMediaKeysByTab[tabId]?.remove(VideoExtractor.normalizeMediaUrlKey(item.url))
                            media = BrowserTabReducer.mergeDetectedMedia(media, item)
                        }
                        tab.copy(detectedMedia = media.filter { VideoExtractor.isValidPlayableMedia(it) })
                    }
                }
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onFinished(allFound.size)
            }
        }
    }

    fun onElementPicked(selector: String, preview: String, chainSize: Int = 1, depth: Int = 0) {
        _uiState.update {
            if (!it.elementPickerActive && !it.videoPickerActive) {
                it
            } else if (selector.isBlank()) {
                it.copy(
                    selectedElementSelector = null,
                    selectedElementPreview = null,
                    selectedElementChainSize = 0,
                    selectedElementDepth = 0
                )
            } else {
                it.copy(
                    selectedElementSelector = selector.trim(),
                    selectedElementPreview = preview.trim(),
                    selectedElementChainSize = chainSize.coerceAtLeast(1),
                    selectedElementDepth = depth.coerceAtLeast(0)
                )
            }
        }
    }

    fun savePickedElementRule(host: String, selector: String) {
        val cleanSelector = selector.trim()
        val targetHost = normalizeHost(host)
        if (cleanSelector.isEmpty() || targetHost.isEmpty()) {
            cancelElementPicker()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.addAdblockRule(
                AdblockRule(
                    host = targetHost,
                    ruleType = AdblockRule.TYPE_CSS,
                    pattern = cleanSelector
                )
            )
        }
        cancelElementPicker()
    }

    fun clearHostCssRules(host: String) {
        val targetHost = normalizeHost(host)
        if (targetHost.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearHostCssRules(targetHost)
        }
    }

    fun toggleSiteDarkMode(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) {
            settingsStore.update { it.copy(browserForceDarkMode = !it.browserForceDarkMode) }
            return
        }
        settingsStore.update { current ->
            val nextEnabled = !current.isDarkModeEnabledForHost(normalized)
            if (nextEnabled) {
                current.copy(
                    siteDarkModeEnabledHosts = current.siteDarkModeEnabledHosts + normalized,
                    browserDarkModeExcludedHosts = current.browserDarkModeExcludedHosts - normalized
                )
            } else {
                current.copy(
                    siteDarkModeEnabledHosts = current.siteDarkModeEnabledHosts - normalized,
                    browserDarkModeExcludedHosts = current.browserDarkModeExcludedHosts + normalized
                )
            }
        }
    }

    fun setDarkModeStyle(style: String) {
        settingsStore.update { it.copy(browserDarkModeStyle = style) }
    }

    fun pauseDownload(id: UUID) {
        app.engine.pauseDownload(id)
    }

    fun resumeDownload(id: UUID) {
        DownloadService.startDownload(app, id)
    }

    fun cancelDownload(info: DownloadInfo) {
        app.engine.stopDownload(info.id)
    }

    fun deleteDownload(info: DownloadInfo) {
        app.engine.stopDownload(info.id)
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteInfo(info, withFile = false)
        }
    }

    fun toggleBookmarkCurrentPage() {
        val tab = _uiState.value.activeTab ?: return
        val url = tab.url.ifBlank { return }
        val title = tab.title.ifBlank { url }
        val tabId = tab.id
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repo.getBookmarkByUrl(url)
            if (existing != null) {
                repo.deleteBookmarks(listOf(existing))
                _uiState.update { state ->
                    BrowserTabReducer.updateTab(state, tabId) { it.copy(isBookmarked = false) }
                }
            } else {
                repo.upsertBookmark(BrowserBookmark(url = url, name = title))
                _uiState.update { state ->
                    BrowserTabReducer.updateTab(state, tabId) { it.copy(isBookmarked = true) }
                }
            }
        }
    }

    fun updateBookmark(bookmark: BrowserBookmark, newName: String, newUrl: String) {
        val trimmedName = newName.trim()
        val trimmedUrl = newUrl.trim()
        if (trimmedName.isEmpty() || trimmedUrl.isEmpty()) return
        val normalizedUrl = DownloadUtils.resolveBrowserInput(trimmedUrl, settingsStore.settings.value.browserSearchEngine)
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateBookmark(bookmark, trimmedName, normalizedUrl)
            _uiState.update { state ->
                state.copy(
                    tabs = state.tabs.map { tab ->
                        when (tab.url) {
                            normalizedUrl -> tab.copy(isBookmarked = true)
                            bookmark.url -> tab.copy(isBookmarked = false)
                            else -> tab
                        }
                    }
                )
            }
        }
    }

    fun deleteBookmarks(targets: List<BrowserBookmark>) {
        if (targets.isEmpty()) return
        val urls = targets.map { it.url }.toSet()
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteBookmarks(targets)
            _uiState.update { state ->
                state.copy(
                    tabs = state.tabs.map { tab ->
                        if (tab.url in urls) tab.copy(isBookmarked = false) else tab
                    }
                )
            }
        }
    }

    fun currentNavGeneration(tabId: String): Int =
        tabNavGenerations.getOrPut(tabId) { AtomicInteger(0) }.get()

    fun recordNetworkMedia(
        tabId: String,
        url: String,
        titleHint: String = "",
        contentType: String? = null,
        requestHeaders: Map<String, String>? = null,
        expectedGeneration: Int? = null
    ) {
        if (expectedGeneration != null && expectedGeneration != currentNavGeneration(tabId)) return
        val pageHost = tabHosts[tabId].orEmpty()
        if (!settingsStore.settings.value.isVideoDetectorEnabledForHost(pageHost)) return
        val sourceType = VideoExtractor.classifyMediaUrl(url, pageHost, contentType) ?: return
        val key = VideoExtractor.normalizeMediaUrlKey(url)
        if (stoppedMediaKeysByTab[tabId]?.contains(key) == true) return
        val sessionKey = VideoExtractor.mediaSessionKey(url)
        val alreadyRecorded = _uiState.value.tabs
            .firstOrNull { it.id == tabId }
            ?.detectedMedia
            ?.any { VideoExtractor.mediaSessionKey(it.url) == sessionKey } == true
        if (alreadyRecorded) return

        val pageUrl = tabUrls[tabId].orEmpty()
        val item = DetectedMediaItem(
            url = url,
            title = titleHint.ifBlank { _uiState.value.tabs.firstOrNull { it.id == tabId }?.title.orEmpty().ifBlank { "Media ($sourceType)" } },
            sourceType = sourceType,
            pageUrl = pageUrl,
            mimeType = contentType.orEmpty(),
            capturedHeaders = VideoExtractor.filterReplayableHeaders(requestHeaders),
            isPlayableInApp = !url.startsWith("blob:", ignoreCase = true) && sourceType != "Segment"
        )
        if (!VideoExtractor.isValidPlayableMedia(item)) return
        _uiState.update { state ->
            if (expectedGeneration != null && expectedGeneration != currentNavGeneration(tabId)) return@update state
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(detectedMedia = BrowserTabReducer.mergeDetectedMedia(tab.detectedMedia, item))
            }
        }
    }

    fun updateDomVideos(tabId: String, jsonArrayText: String) {
        if (!settingsStore.settings.value.isVideoDetectorEnabledForHost(tabHosts[tabId].orEmpty())) return
        val gen = currentNavGeneration(tabId)
        val parsed = runCatching { JSONArray(jsonArrayText) }.getOrNull() ?: return
        val pageUrl = tabUrls[tabId].orEmpty()
        _uiState.update { state ->
            if (gen != currentNavGeneration(tabId)) return@update state
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                var media = tab.detectedMedia
                for (i in 0 until parsed.length()) {
                    val obj = parsed.optJSONObject(i) ?: continue
                    val u = obj.optString("url").trim()
                    if (u.isEmpty() || !VideoExtractor.isUsefulMediaUrl(u)) continue
                    val key = VideoExtractor.normalizeMediaUrlKey(u)
                    if (stoppedMediaKeysByTab[tabId]?.contains(key) == true) continue
                    val item = DetectedMediaItem(
                        url = u,
                        title = obj.optString("title").ifBlank { tab.title.ifBlank { "Page Video" } },
                        sourceType = VideoExtractor.classifyMediaUrl(u, tabHosts[tabId].orEmpty()) ?: "Page Video",
                        pageUrl = obj.optString("pageUrl").ifBlank { pageUrl },
                        domIndex = obj.optInt("domIndex", -1),
                        resolution = obj.optString("resolution"),
                        durationSec = obj.optInt("durationSec", 0),
                        thumbnailUrl = obj.optString("thumbnailUrl"),
                        isPaused = obj.optBoolean("isPaused", false),
                        isPlayableInApp = true
                    )
                    if (VideoExtractor.isValidPlayableMedia(item)) {
                        media = BrowserTabReducer.mergeDetectedMedia(media, item)
                    }
                }
                tab.copy(detectedMedia = media.filter { VideoExtractor.isValidPlayableMedia(it) })
            }
        }
    }

    fun addExtractedMedia(tabId: String, jsonArrayText: String) {
        if (!settingsStore.settings.value.isVideoDetectorEnabledForHost(tabHosts[tabId].orEmpty())) return
        val gen = currentNavGeneration(tabId)
        val arr = runCatching { JSONArray(jsonArrayText) }.getOrNull() ?: return
        val pageUrl = tabUrls[tabId].orEmpty()
        _uiState.update { state ->
            if (gen != currentNavGeneration(tabId)) return@update state
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                var media = tab.detectedMedia
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val u = obj.optString("url").trim()
                    if (!VideoExtractor.isUsefulMediaUrl(u)) continue
                    val kind = obj.optString("sourceType").ifBlank {
                        VideoExtractor.classifyMediaUrl(u, tabHosts[tabId].orEmpty()) ?: "Video"
                    }
                    val item = DetectedMediaItem(
                        url = u,
                        title = obj.optString("title").ifBlank { tab.title.ifBlank { "Video" } },
                        sourceType = kind,
                        pageUrl = obj.optString("pageUrl").ifBlank { pageUrl },
                        resolution = obj.optString("resolution"),
                        durationSec = obj.optInt("durationSec", 0),
                        thumbnailUrl = obj.optString("thumbnailUrl"),
                        isPlayableInApp = kind != "Segment"
                    )
                    if (VideoExtractor.isValidPlayableMedia(item) &&
                        stoppedMediaKeysByTab[tabId]?.contains(VideoExtractor.normalizeMediaUrlKey(u)) != true
                    ) {
                        media = BrowserTabReducer.mergeDetectedMedia(media, item)
                    }
                }
                tab.copy(detectedMedia = media.filter { VideoExtractor.isValidPlayableMedia(it) })
            }
        }
    }

    fun onYouTubePlayerJson(tabId: String, jsonText: String) {
        if (!settingsStore.settings.value.isVideoDetectorEnabledForHost(tabHosts[tabId].orEmpty())) return
        val gen = currentNavGeneration(tabId)
        val pageUrl = tabUrls[tabId].orEmpty()
        val parsed = VideoExtractor.parseYouTubePlayerJson(jsonText, pageUrl)
            .filter { VideoExtractor.isValidPlayableMedia(it) }
        if (parsed.isEmpty()) return
        _uiState.update { state ->
            if (gen != currentNavGeneration(tabId)) return@update state
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                var media = tab.detectedMedia
                parsed.forEach { item ->
                    if (stoppedMediaKeysByTab[tabId]?.contains(VideoExtractor.normalizeMediaUrlKey(item.url)) != true) {
                        media = BrowserTabReducer.mergeDetectedMedia(media, item)
                    }
                }
                tab.copy(detectedMedia = media)
            }
        }
    }

    fun onDrmDetected(tabId: String, pageUrl: String) {
        val gen = currentNavGeneration(tabId)
        _uiState.update { state ->
            if (gen != currentNavGeneration(tabId)) return@update state
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                val hasUnprotected = tab.detectedMedia.any { it.isPlayableInApp && !it.url.startsWith("blob:", ignoreCase = true) }
                if (hasUnprotected) return@updateTab tab
                val drmItem = DetectedMediaItem(
                    url = pageUrl,
                    title = tab.title.ifBlank { "Protected Stream" },
                    sourceType = "DRM Protected",
                    pageUrl = pageUrl,
                    isPlayableInApp = false,
                    statusNote = "Widevine DRM protected stream"
                )
                tab.copy(detectedMedia = BrowserTabReducer.mergeDetectedMedia(tab.detectedMedia, drmItem))
            }
        }
    }

    fun extractFromEmbeds(tabId: String, jsonArrayText: String, userAgent: String) {
        if (!settingsStore.settings.value.isVideoDetectorEnabledForHost(tabHosts[tabId].orEmpty())) return
        val gen = currentNavGeneration(tabId)
        val arr = runCatching { JSONArray(jsonArrayText) }.getOrNull() ?: return
        val parentUrl = tabUrls[tabId].orEmpty()
        val urls = (0 until arr.length())
            .mapNotNull { arr.optString(it).trim().takeIf { u -> VideoExtractor.isUsefulMediaUrl(u) } }
            .filterNot { embedUrl ->
                val h = runCatching { java.net.URI(embedUrl).host.orEmpty() }.getOrDefault("")
                VideoExtractor.isBlockedLocalHost(h)
            }
            .take(4)
        if (urls.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val found = urls.flatMap { embedUrl ->
                // SECURITY: Only attach cookies belonging to the embed URL's own origin/domain — NEVER exfiltrate parentUrl cookies cross-origin.
                val embedCookie = runCatching {
                    android.webkit.CookieManager.getInstance().getCookie(embedUrl)
                }.getOrNull().orEmpty()
                VideoExtractor.fetchDeepMedia(
                    embedUrl,
                    userAgent = userAgent,
                    referer = parentUrl,
                    cookie = embedCookie,
                    maxEmbedDepth = 1
                )
            }
            if (found.isEmpty() || gen != currentNavGeneration(tabId)) return@launch
            _uiState.update { state ->
                if (gen != currentNavGeneration(tabId)) return@update state
                BrowserTabReducer.updateTab(state, tabId) { tab ->
                    var media = tab.detectedMedia
                    found.filter { VideoExtractor.isValidPlayableMedia(it) }
                        .forEach { item -> media = BrowserTabReducer.mergeDetectedMedia(media, item) }
                    tab.copy(detectedMedia = media.filter { VideoExtractor.isValidPlayableMedia(it) })
                }
            }
        }
    }

    fun triggerDeepExtraction(tabId: String, pageUrl: String, userAgent: String, force: Boolean = false) {
        if (!pageUrl.startsWith("http", ignoreCase = true)) return
        if (!force && !settingsStore.settings.value.isVideoDetectorEnabledForHost(tabHosts[tabId].orEmpty())) return
        val gen = currentNavGeneration(tabId)
        val cacheKey = "$gen|${userAgent.hashCode()}|$pageUrl"
        if (!force && deepExtractedKeysByTab[tabId] == cacheKey) return
        deepExtractedKeysByTab[tabId] = cacheKey
        deepExtractionJobsByTab.remove(tabId)?.cancel()
        val job = viewModelScope.launch(Dispatchers.IO) {
            val cookie = runCatching { android.webkit.CookieManager.getInstance().getCookie(pageUrl) }.getOrNull().orEmpty()
            val extracted = VideoExtractor.fetchDeepMedia(
                pageUrl = pageUrl,
                userAgent = userAgent,
                referer = pageUrl,
                cookie = cookie,
                maxEmbedDepth = 2
            )
            if (extracted.isEmpty() || gen != currentNavGeneration(tabId)) return@launch
            _uiState.update { state ->
                if (gen != currentNavGeneration(tabId)) return@update state
                BrowserTabReducer.updateTab(state, tabId) { tab ->
                    var media = tab.detectedMedia
                    extracted.filter { VideoExtractor.isValidPlayableMedia(it) }.forEach { item ->
                        if (stoppedMediaKeysByTab[tabId]?.contains(VideoExtractor.normalizeMediaUrlKey(item.url)) != true) {
                            media = BrowserTabReducer.mergeDetectedMedia(media, item)
                        }
                    }
                    tab.copy(detectedMedia = media.filter { VideoExtractor.isValidPlayableMedia(it) })
                }
            }
        }
        deepExtractionJobsByTab[tabId] = job
    }

    fun startVideoOnlyExtraction(pageUrl: String, userAgent: String) {
        val resolved = pageUrl.trim()
        if (!resolved.startsWith("http", ignoreCase = true)) {
            _videoOnlyExtraction.value = VideoOnlyExtractionState(
                requestUrl = resolved,
                error = "Enter a valid http or https URL",
                requestId = System.nanoTime()
            )
            return
        }
        val requestId = System.nanoTime()
        _videoOnlyExtraction.value = VideoOnlyExtractionState(
            requestUrl = resolved,
            isLoading = true,
            requestId = requestId
        )
        videoOnlyExtractionJob?.cancel()
        videoOnlyExtractionJob = viewModelScope.launch(Dispatchers.IO) {
            val cookie = runCatching { android.webkit.CookieManager.getInstance().getCookie(resolved) }
                .getOrNull()
                .orEmpty()
            val result = runCatching {
                VideoExtractor.fetchAggressiveMedia(
                    pageUrl = resolved,
                    userAgent = userAgent,
                    referer = resolved,
                    cookie = cookie,
                    maxEmbedDepth = 2
                )
            }
            _videoOnlyExtraction.update { current ->
                if (current.requestId != requestId) return@update current
                result.fold(
                    onSuccess = { media ->
                        current.copy(
                            isLoading = false,
                            media = media,
                            error = if (media.isEmpty()) "No playable media was found" else null
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            isLoading = false,
                            error = error.localizedMessage ?: "Video extraction failed"
                        )
                    }
                )
            }
        }
    }

    fun resetVideoOnlyExtraction() {
        _videoOnlyExtraction.value = VideoOnlyExtractionState()
    }

    fun stopMediaItem(tabId: String, item: DetectedMediaItem) {
        val key = VideoExtractor.normalizeMediaUrlKey(item.url)
        stoppedMediaKeysByTab.getOrPut(tabId) { ConcurrentHashMap.newKeySet() }.add(key)
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(detectedMedia = tab.detectedMedia.filterNot {
                    VideoExtractor.normalizeMediaUrlKey(it.url) == key
                })
            }
        }
    }

    /** Removes a single entry from the detector list without stopping or breaking the page video. */
    fun removeMediaItem(tabId: String, item: DetectedMediaItem) {
        val key = VideoExtractor.normalizeMediaUrlKey(item.url)
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(detectedMedia = tab.detectedMedia.filterNot {
                    VideoExtractor.normalizeMediaUrlKey(it.url) == key
                })
            }
        }
    }

    /** Clears all entries from the detector list without stopping any video on the page. */
    fun clearMediaList(tabId: String) {
        _uiState.update { state ->
            BrowserTabReducer.updateTab(state, tabId) { tab ->
                tab.copy(detectedMedia = emptyList())
            }
        }
    }

    fun onDownloadRequested(
        url: String,
        referer: String = "",
        userAgent: String = "",
        extraHeaders: Map<String, String> = emptyMap(),
        audioUrl: String = "",
        suggestedFileName: String = ""
    ) {
        _uiState.update {
            it.copy(
                pendingDownload = PendingBrowserDownload(
                    url = url,
                    referer = referer,
                    userAgent = userAgent,
                    extraHeaders = extraHeaders,
                    audioUrl = audioUrl,
                    suggestedFileName = suggestedFileName
                )
            )
        }
    }

    fun consumePendingDownload() {
        _uiState.update { it.copy(pendingDownload = null) }
    }
}
