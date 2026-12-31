package com.chandyou.downloadman.ui.browser

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockEngine
import android.util.Log
import com.chandyou.downloadman.core.browser.VideoExtractor
import com.chandyou.downloadman.core.model.BrowserBookmark
import com.chandyou.downloadman.core.model.BrowserScript
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.SitePermissionDecision
import com.chandyou.downloadman.core.settings.SitePermissionType
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.service.VideoPlaybackManager
import com.chandyou.downloadman.ui.adddownload.AddDownloadSheet
import com.chandyou.downloadman.ui.adddownload.AddDownloadViewModel
import com.chandyou.downloadman.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.net.URL
import kotlin.math.abs

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private fun desktopUserAgentFor(mobileUserAgent: String): String {
    val chromeToken = Regex("Chrome/[0-9.]+")
        .find(mobileUserAgent)
        ?.value
        ?: DESKTOP_USER_AGENT.substringAfter("KHTML, like Gecko) ").substringBefore(" Safari")
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromeToken Safari/537.36"
}

private class BrowserWebView(context: Context) : WebView(context) {
    var ptrStartedAtRootTop: Boolean = false
    var ptrTouchLockedByDom: Boolean = false
    var topOverscrollConfirmed: Boolean = false
    var explicitNavGraceUntilMs: Long = 0L
    var onRootScrollDelta: ((scrollY: Int, dy: Int, canScrollLongPage: Boolean) -> Unit)? = null
    var boundMainHandler: Handler? = null
    private val pendingRunnables = ArrayList<Runnable>()

    fun scheduleDelayed(handler: Handler, delayMs: Long, task: Runnable) {
        boundMainHandler = handler
        lateinit var wrapper: Runnable
        wrapper = Runnable {
            pendingRunnables.remove(wrapper)
            if (isAttachedToWindow) {
                task.run()
            }
        }
        pendingRunnables.add(wrapper)
        handler.postDelayed(wrapper, delayMs)
    }

    fun clearScheduled() {
        val handler = boundMainHandler
        if (handler != null) {
            pendingRunnables.forEach { handler.removeCallbacks(it) }
        }
        pendingRunnables.clear()
    }

    override fun overScrollBy(
        deltaX: Int,
        deltaY: Int,
        scrollX: Int,
        scrollY: Int,
        scrollRangeX: Int,
        scrollRangeY: Int,
        maxOverScrollX: Int,
        maxOverScrollY: Int,
        isTouchEvent: Boolean
    ): Boolean {
        if (isTouchEvent && deltaY < 0 && scrollY <= 0 && !canScrollVertically(-1) && ptrStartedAtRootTop && !ptrTouchLockedByDom) {
            topOverscrollConfirmed = true
        }
        return super.overScrollBy(
            deltaX,
            deltaY,
            scrollX,
            scrollY,
            scrollRangeX,
            scrollRangeY,
            maxOverScrollX,
            maxOverScrollY,
            isTouchEvent
        )
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        val dy = t - oldt
        if (dy != 0 || t <= 12) {
            val range = computeVerticalScrollRange()
            val extent = computeVerticalScrollExtent()
            onRootScrollDelta?.invoke(t, dy, range > extent + 240)
        }
    }
}

private class ElementPickerBridge(
    private val mainHandler: Handler,
    private val onPicked: (String, String, Int, Int) -> Unit,
    private val onJsBlockedEvent: () -> Unit,
    private val onVideosScanned: (String) -> Unit,
    private val onMediaExtracted: (String) -> Unit,
    private val onYouTubePlayerJsonFound: (String) -> Unit,
    private val onEmbedUrlsFound: (String) -> Unit,
    private val onDrmFound: (String) -> Unit
) {
    @JavascriptInterface
    fun onElementSelected(selector: String, preview: String, chainSize: Int, depth: Int) {
        mainHandler.post { onPicked(selector, preview, chainSize, depth) }
    }

    @JavascriptInterface
    fun onElementSelected(selector: String, preview: String) {
        mainHandler.post { onPicked(selector, preview, 1, 0) }
    }

    @JavascriptInterface
    fun onElementSelected(selector: String) {
        mainHandler.post { onPicked(selector, "", 1, 0) }
    }

    @JavascriptInterface
    fun onJsBlocked() {
        mainHandler.post { onJsBlockedEvent() }
    }

    @JavascriptInterface
    fun onVideosScanned(json: String) {
        mainHandler.post { onVideosScanned.invoke(json) }
    }

    @JavascriptInterface
    fun onExtractedMedia(json: String) {
        mainHandler.post { onMediaExtracted.invoke(json) }
    }

    @JavascriptInterface
    fun onYouTubePlayerJson(json: String) {
        mainHandler.post { onYouTubePlayerJsonFound.invoke(json) }
    }

    @JavascriptInterface
    fun onEmbedUrls(json: String) {
        mainHandler.post { onEmbedUrlsFound.invoke(json) }
    }

    @JavascriptInterface
    fun onDrmDetected(url: String) {
        mainHandler.post { onDrmFound.invoke(url) }
    }
}

private data class PendingWebPermission(
    val host: String,
    val types: List<SitePermissionType>,
    val webRequest: PermissionRequest? = null,
    val geoOrigin: String? = null,
    val geoCallback: GeolocationPermissions.Callback? = null
)

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    isVisible: Boolean = true,
    revealFraction: Float = 1f,
    isInPipMode: Boolean = false,
    pipSupported: Boolean = false,
    onRequestPip: () -> Unit = {},
    initialUrl: String? = null,
    onInitialUrlConsumed: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onBackProgressChange: (Float) -> Unit = {},
    onBackToDownloads: () -> Unit,
    onBackToDownloadsFromBack: () -> Unit = onBackToDownloads,
    onFullCloseBrowser: () -> Unit = onBackToDownloads
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val uiState by viewModel.uiState.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val cosmeticIndex by viewModel.cosmeticIndex.collectAsState()
    val browserScripts by viewModel.browserScripts.collectAsState()
    val sessionDownloads by viewModel.sessionDownloads.collectAsState()
    val appSettings by viewModel.settingsStore.settings.collectAsState()
    val playbackState by VideoPlaybackManager.state.collectAsState()

    if (isInPipMode && playbackState.item != null) {
        PipVideoSurface(modifier = Modifier.fillMaxSize())
        return
    }

    val activeTab = uiState.activeTab ?: return
    val currentHost = remember(activeTab.url) { AdblockEngine.extractHost(activeTab.url) }
    val sitePaused = remember(currentHost, appSettings.adblockPausedHosts) {
        AdblockEngine.isSitePaused(currentHost, appSettings.adblockPausedHosts)
    }
    val shieldsActive = appSettings.adblockEnabled && !sitePaused
    val siteDarkEnabled = remember(
        currentHost,
        appSettings.browserForceDarkMode,
        appSettings.siteDarkModeEnabledHosts,
        appSettings.browserDarkModeExcludedHosts
    ) {
        appSettings.isDarkModeEnabledForHost(currentHost)
    }
    val siteAggressiveEnabled = remember(
        currentHost,
        appSettings.adblockAggressive,
        appSettings.adblockAggressiveHosts,
        appSettings.adblockAggressiveDisabledHosts
    ) {
        appSettings.isAggressiveEnabledForHost(currentHost)
    }
    val siteSpoofDesktopEnabled = remember(
        currentHost,
        appSettings.browserSpoofDesktopUa,
        appSettings.spoofDesktopHosts,
        appSettings.spoofDesktopDisabledHosts
    ) {
        appSettings.isSpoofDesktopForHost(currentHost)
    }
    val isAppDark = LocalIsDarkTheme.current
    val useDarkCanvas = isAppDark || siteDarkEnabled
    val canvasArgb = if (useDarkCanvas) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    val activeDownloadCount = remember(sessionDownloads) {
        sessionDownloads.count { !StatusCode.isStatusCompleted(it.info.statusCode) }
    }

    val latestSettings by rememberUpdatedState(appSettings)
    val latestCosmeticIndex by rememberUpdatedState(cosmeticIndex)
    val latestScripts by rememberUpdatedState(browserScripts)

    var showBookmarks by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showVideosSheet by remember { mutableStateOf(false) }
    var videoOnlyPage by remember { mutableStateOf(false) }
    var showShieldsPopup by remember { mutableStateOf(false) }
    var editingCurrentBookmark by remember { mutableStateOf<BrowserBookmark?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var contextMenuUrl by remember { mutableStateOf<String?>(null) }
    var doubleBackPressed by remember { mutableStateOf(false) }

    val hostCssRuleCount = remember(currentHost, cosmeticIndex) {
        AdblockEngine.countCustomCssForHost(currentHost, cosmeticIndex)
    }

    val webViewPool = remember { mutableMapOf<String, BrowserWebView>() }
    val mobileUserAgents = remember { mutableMapOf<String, String>() }
    val tabThumbnails = remember { mutableStateMapOf<String, Bitmap>() }
    val browserApp = context.applicationContext as com.chandyou.downloadman.DownloadManApp
    val tabErrors = remember { mutableStateMapOf<String, String>() }
    val tabHttpsUpgradeTargets = remember { mutableStateMapOf<String, Pair<String, String>>() }
    val tabHttpsWarnings = remember { mutableStateMapOf<String, Pair<String, String>>() }
    var pendingPermission by remember { mutableStateOf<PendingWebPermission?>(null) }
    var runtimePermAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val runtimePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.all { it }
        runtimePermAction?.invoke(allGranted)
        runtimePermAction = null
    }

    val ensureAndroidPermissionsFor: (List<SitePermissionType>, (Boolean) -> Unit) -> Unit = { types, done ->
        val needed = ArrayList<String>()
        if (SitePermissionType.CAMERA in types &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (SitePermissionType.MICROPHONE in types &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (SitePermissionType.LOCATION in types &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (needed.isEmpty()) {
            done(true)
        } else {
            runtimePermAction = done
            runtimePermLauncher.launch(needed.toTypedArray())
        }
    }
    val videoOnlyExtraction by viewModel.videoOnlyExtraction.collectAsState()
    var activeWebView by remember { mutableStateOf<BrowserWebView?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(browserApp) {
        val trimListener: () -> Unit = {
            mainHandler.post { tabThumbnails.clear() }
        }
        browserApp.addTrimMemoryListener(trimListener)
        onDispose { browserApp.removeTrimMemoryListener(trimListener) }
    }
    val density = LocalDensity.current

    var urlEditorOpen by remember { mutableStateOf(false) }
    var hideUiMode by remember { mutableStateOf(false) }
    var pickerAtTop by remember { mutableStateOf(false) }
    var pickerMinimized by remember { mutableStateOf(false) }
    var barsScrollHidden by remember { mutableStateOf(false) }
    var pullRefreshOffsetPx by remember { mutableFloatStateOf(0f) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customVideoCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    LaunchedEffect(uiState.elementPickerActive) {
        if (!uiState.elementPickerActive) {
            pickerAtTop = false
            pickerMinimized = false
        }
    }

    LaunchedEffect(Unit) {
        runCatching {
            ServiceWorkerController.getInstance().setServiceWorkerClient(
                object : ServiceWorkerClient() {
                    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                        val url = request.url?.toString().orEmpty()
                        if (url.isEmpty()) return null
                        val refererUrl = request.requestHeaders?.entries
                            ?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                            ?.value
                            .orEmpty()
                        if (viewModel.shouldBlockServiceWorkerRequest(url, refererUrl)) {
                            return blockedWebResponse(url)
                        }
                        return null
                    }
                }
            )
        }
    }

    val loadTargetInTab: (String, String) -> Unit = load@{ tabId, raw ->
        val rawResolved = viewModel.resolveInputUrl(raw)
        val poolWv = webViewPool[tabId]
        if (rawResolved.isBlank()) {
            focusManager.clearFocus()
            return@load
        }
        val upgraded = resolveHttpsUpgradeTarget(
            url = rawResolved,
            httpsOnly = latestSettings.browserHttpsOnly,
            exceptionsHosts = latestSettings.httpsExceptionsHosts,
            alreadyAttemptedForUrl = false
        )
        val resolved = if (upgraded != null) {
            tabHttpsUpgradeTargets[tabId] = upgraded to rawResolved
            upgraded
        } else {
            tabHttpsUpgradeTargets.remove(tabId)
            rawResolved
        }
        doubleBackPressed = false
        barsScrollHidden = false
        tabErrors.remove(tabId)
        tabHttpsWarnings.remove(tabId)
        focusManager.clearFocus()
        val targetHost = AdblockEngine.extractHost(resolved)
        val targetDesktopUi = uiState.tabs.firstOrNull { it.id == tabId }?.isDesktopMode == true
        val targetSpoof = latestSettings.isSpoofDesktopForHost(targetHost)
        val headers = if (latestSettings.browserDoNotTrack) mapOf("DNT" to "1") else emptyMap()
        viewModel.prepareNavigation(tabId, resolved)
        poolWv?.let { wv ->
            wv.clearScheduled()
            wv.explicitNavGraceUntilMs = SystemClock.elapsedRealtime() + 6_000L
            applyDynamicSettings(wv, latestSettings, targetHost)
            val uaChanged = applyDesktopMode(
                webView = wv,
                desktopUi = targetDesktopUi,
                spoofDesktop = targetSpoof,
                mobileUserAgent = mobileUserAgents[tabId].orEmpty()
            )
            if (uaChanged) {
                // Chromium WebView reloads the committed page asynchronously when userAgentString changes;
                // stop and post loadUrl so the target URL isn't clobbered by that reload.
                wv.stopLoading()
                wv.post { wv.loadUrl(resolved, headers) }
            } else {
                wv.loadUrl(resolved, headers)
            }
        }
    }

    LaunchedEffect(initialUrl) {
        if (!initialUrl.isNullOrBlank()) {
            loadTargetInTab(activeTab.id, initialUrl)
            onInitialUrlConsumed()
        }
    }

    // Destroy pooled WebViews for closed tabs to avoid leaking memory or JS timers.
    val liveTabIds = remember(uiState.tabs) { uiState.tabs.mapTo(HashSet()) { it.id } }
    LaunchedEffect(liveTabIds) {
        val removed = webViewPool.keys.filter { it !in liveTabIds }
        removed.forEach { tabId ->
            webViewPool.remove(tabId)?.let { safeDestroyWebView(it) }
            mobileUserAgents.remove(tabId)
            tabThumbnails.remove(tabId)
            tabErrors.remove(tabId)
            tabHttpsUpgradeTargets.remove(tabId)
            tabHttpsWarnings.remove(tabId)
        }
    }

    // Apply WebSettings & CookieManager when settings change (never mutate userAgentString reactively
    // from currentHost, because changing UA mid-navigation causes Chromium to reload the previous page).
    LaunchedEffect(
        activeTab.id,
        siteDarkEnabled,
        appSettings.browserDarkModeStyle,
        appSettings.browserJavaScript,
        appSettings.browserEnableCaching,
        appSettings.browserCookies,
        appSettings.browserBlockThirdPartyCookies,
        appSettings.siteBlockThirdPartyCookiesHosts,
        appSettings.siteAllowThirdPartyCookiesHosts,
        appSettings.browserDefaultTextZoom,
        appSettings.siteTextZoomByHost,
        appSettings.browserAllowPopupWindows,
        appSettings.browserDefaultClickHijack,
        appSettings.sitePopupBlockedHosts,
        appSettings.sitePopupAllowedHosts,
        appSettings.clickHijackBlockedHosts,
        appSettings.clickHijackAllowedHosts
    ) {
        activeWebView?.let { wv ->
            wv.setBackgroundColor(canvasArgb)
            applyDynamicSettings(wv, appSettings, currentHost)
        }
    }

    // Inject batched styles, cosmetic selectors, and page protections when settings or indexed rules change.
    LaunchedEffect(
        activeTab.id,
        activeTab.url,
        siteDarkEnabled,
        appSettings.browserDarkModeStyle,
        appSettings.browserDarkModeBrightness,
        appSettings.browserDarkModeContrast,
        appSettings.adblockEnabled,
        siteAggressiveEnabled,
        appSettings.cosmeticBlockingEnabled,
        appSettings.adblockBlockCookiePopups,
        appSettings.adblockBlockAppPopups,
        appSettings.adblockPausedHosts,
        appSettings.browserDefaultTimerSkipper,
        appSettings.browserDefaultClickHijack,
        appSettings.timerSkipperHosts,
        appSettings.timerSkipperDisabledHosts,
        appSettings.clickHijackBlockedHosts,
        appSettings.clickHijackAllowedHosts,
        appSettings.browserStrictReferer,
        appSettings.siteStrictRefererHosts,
        appSettings.siteStrictRefererDisabledHosts,
        activeTab.isDesktopMode,
        siteSpoofDesktopEnabled,
        cosmeticIndex
    ) {
        activeWebView?.let { wv ->
            val onStartOrSearch = DownloadUtils.isStartOrSearchPage(
                activeTab.url,
                appSettings.browserStartPage,
                appSettings.browserSearchEngine
            )
            injectBatchPageRules(
                webView = wv,
                pageHost = currentHost,
                cosmeticIndex = cosmeticIndex,
                settings = appSettings,
                isDesktopUi = activeTab.isDesktopMode,
                darkModeOnly = onStartOrSearch
            )
        }
    }

    LaunchedEffect(uiState.elementPickerActive, activeTab.id, appSettings.browserHighlightColor) {
        val wv = activeWebView ?: return@LaunchedEffect
        val script = if (uiState.elementPickerActive) {
            AdblockEngine.buildElementPickerStartJs(appSettings.browserHighlightColor)
        } else {
            AdblockEngine.ELEMENT_PICKER_STOP_JS
        }
        wv.evaluateJavascript(script, null)
    }

    val closeAllPopups = {
        showShieldsPopup = false
        showMenu = false
        showDownloadsSheet = false
        showVideosSheet = false
        VideoPlaybackManager.collapseInlineIfActive()
    }
    val anyDockPopupOpen = showShieldsPopup || showMenu || showDownloadsSheet || showVideosSheet

    val knownIncompleteDownloadIds = remember { mutableStateMapOf<String, Boolean>() }
    var completedDownloadBanner by remember { mutableStateOf<com.chandyou.downloadman.core.model.DownloadInfo?>(null) }

    LaunchedEffect(sessionDownloads, isVisible) {
        sessionDownloads.forEach { entry ->
            val idKey = entry.info.id.toString()
            val done = StatusCode.isStatusSuccess(entry.info.statusCode)
            val wasIncomplete = knownIncompleteDownloadIds[idKey] == true
            if (!done) {
                knownIncompleteDownloadIds[idKey] = true
            } else if (wasIncomplete) {
                knownIncompleteDownloadIds.remove(idKey)
                if (isVisible) {
                    completedDownloadBanner = entry.info
                }
            }
        }
    }

    LaunchedEffect(completedDownloadBanner?.id) {
        if (completedDownloadBanner != null) {
            kotlinx.coroutines.delay(6_000L)
            completedDownloadBanner = null
        }
    }

    LaunchedEffect(isVisible, activeTab.id) {
        if (!isVisible) {
            focusManager.clearFocus()
            urlEditorOpen = false
            closeAllPopups()
            webViewPool.values.forEach { it.onPause() }
        } else {
            webViewPool.forEach { (id, wv) ->
                if (id == activeTab.id) wv.onResume() else wv.onPause()
            }
        }
    }

    val browserBackAnim = remember { Animatable(0f) }
    val backScope = rememberCoroutineScope()

    LaunchedEffect(isVisible) {
        if (isVisible) {
            browserBackAnim.snapTo(0f)
            onBackProgressChange(0f)
        } else {
            doubleBackPressed = false
        }
    }

    PredictiveBackHandler(enabled = isVisible) { progress ->
        val willReturnToDownloads = !anyDockPopupOpen &&
            !videoOnlyPage &&
            customVideoView == null &&
            !urlEditorOpen &&
            !uiState.elementPickerActive &&
            !hideUiMode &&
            activeWebView?.canGoBack() != true &&
            doubleBackPressed
        val canPreviewSwipe = willReturnToDownloads || anyDockPopupOpen || videoOnlyPage || urlEditorOpen
        try {
            progress.collect { backEvent ->
                if (canPreviewSwipe) {
                    val p = backEvent.progress.coerceIn(0f, 1f)
                    browserBackAnim.snapTo(p)
                    if (willReturnToDownloads) {
                        onBackProgressChange(p)
                    }
                }
            }
            if (willReturnToDownloads) {
                val remaining = (1f - browserBackAnim.value).coerceIn(0f, 1f)
                browserBackAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = (remaining * 180f).toInt().coerceIn(70, 180),
                        easing = FastOutSlowInEasing
                    )
                ) {
                    onBackProgressChange(value)
                }
                onBackToDownloadsFromBack()
                return@PredictiveBackHandler
            }
            browserBackAnim.snapTo(0f)
            onBackProgressChange(0f)
            if (anyDockPopupOpen) {
                closeAllPopups()
                return@PredictiveBackHandler
            }
            if (videoOnlyPage) {
                videoOnlyPage = false
                viewModel.resetVideoOnlyExtraction()
                return@PredictiveBackHandler
            }
            if (customVideoView != null) {
                runCatching { customVideoCallback?.onCustomViewHidden() }
                customVideoView = null
                customVideoCallback = null
                return@PredictiveBackHandler
            }
            if (urlEditorOpen) {
                urlEditorOpen = false
                focusManager.clearFocus()
                return@PredictiveBackHandler
            }
            if (uiState.elementPickerActive) {
                viewModel.cancelElementPicker()
                return@PredictiveBackHandler
            }
            if (hideUiMode) {
                if (doubleBackPressed) {
                    doubleBackPressed = false
                    hideUiMode = false
                } else {
                    doubleBackPressed = true
                    mainHandler.postDelayed({ doubleBackPressed = false }, 1500L)
                    Toast.makeText(context, R.string.browser_back_pressed, Toast.LENGTH_SHORT).show()
                }
                return@PredictiveBackHandler
            }
            val wv = activeWebView
            if (wv != null && wv.canGoBack()) {
                doubleBackPressed = false
                wv.goBack()
            } else if (doubleBackPressed) {
                doubleBackPressed = false
                onBackToDownloads()
            } else {
                doubleBackPressed = true
                mainHandler.postDelayed({ doubleBackPressed = false }, 1500L)
                Toast.makeText(context, R.string.browser_back_pressed, Toast.LENGTH_SHORT).show()
            }
        } catch (_: CancellationException) {
            backScope.launch {
                browserBackAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                ) {
                    if (willReturnToDownloads) {
                        onBackProgressChange(value)
                    }
                }
                browserBackAnim.snapTo(0f)
                if (willReturnToDownloads) {
                    onBackProgressChange(0f)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            webViewPool.values.forEach { safeDestroyWebView(it) }
            webViewPool.clear()
            mobileUserAgents.clear()
            tabThumbnails.clear()
            tabErrors.clear()
            activeWebView = null
        }
    }

    val shareUrlAction: (String) -> Unit = { url ->
        if (url.isNotBlank()) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
            }
            runCatching {
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_url)))
            }
        }
    }

    val copyCurrentUrlAction: () -> Unit = {
        val url = activeTab.url.ifBlank { activeTab.addressText }
        if (url.isNotBlank()) {
            runCatching {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText(url, url))
                Toast.makeText(context, R.string.text_copied_to_clipboard, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openVideoOnlyPage = {
        closeAllPopups()
        videoOnlyPage = true
        viewModel.resetVideoOnlyExtraction()
        if (activeTab.url.startsWith("http", ignoreCase = true)) {
            viewModel.startVideoOnlyExtraction(
                pageUrl = activeTab.url,
                userAgent = activeWebView?.settings?.userAgentString.orEmpty()
            )
        }
    }

    val activeTabGroup = remember(uiState.groups, activeTab.groupId) {
        uiState.groups.firstOrNull { it.id == activeTab.groupId }
    }
    val activeGroupTabs = remember(uiState.tabs, activeTabGroup) {
        if (activeTabGroup == null) uiState.tabs else uiState.tabs.filter { it.groupId == activeTabGroup.id }
    }
    val showCustomStartPage = remember(activeTab.url, appSettings.browserStartPage, appSettings.browserSearchEngine) {
        val raw = activeTab.url.trim()
        raw.isEmpty() ||
            raw.equals("about:blank", ignoreCase = true) ||
            (DownloadUtils.isStartOrSearchPage(raw, appSettings.browserStartPage, appSettings.browserSearchEngine) &&
                !raw.contains('?') && !raw.contains('#'))
    }

    val bottomChromeContent: @Composable () -> Unit = {
        BrowserBottomChrome(
            currentUrl = activeTab.url,
            host = currentHost,
            showCustomStartPage = showCustomStartPage,
            isSecure = activeTab.isSecure,
            isLoading = activeTab.isLoading,
            progress = activeTab.progress,
            canGoBack = activeTab.canGoBack || activeWebView?.canGoBack() == true,
            canGoForward = activeTab.canGoForward || activeWebView?.canGoForward() == true,
            activeDownloadCount = activeDownloadCount,
            detectedVideoCount = activeTab.detectedMedia.size,
            tabCount = uiState.tabs.size,
            blockedCount = activeTab.blockedCount,
            shieldsActive = shieldsActive,
            activeGroup = activeTabGroup,
            activeGroupTabs = activeGroupTabs,
            activeTabId = activeTab.id,
            showShieldsPopup = showShieldsPopup,
            onToggleShieldsPopup = {
                val next = !showShieldsPopup
                closeAllPopups()
                showShieldsPopup = next
            },
            showMenu = showMenu,
            onToggleMenuPopup = {
                val next = !showMenu
                closeAllPopups()
                showMenu = next
            },
            showDownloadsPopup = showDownloadsSheet,
            onToggleDownloadsPopup = {
                val next = !showDownloadsSheet
                closeAllPopups()
                showDownloadsSheet = next
            },
            showVideosPopup = showVideosSheet,
            onToggleVideosPopup = {
                val next = !showVideosSheet
                closeAllPopups()
                if (next) {
                    activeWebView?.evaluateJavascript(AdblockEngine.SCAN_DOM_VIDEOS_JS, null)
                    viewModel.triggerDeepExtraction(
                        tabId = activeTab.id,
                        pageUrl = activeTab.url,
                        userAgent = activeWebView?.settings?.userAgentString.orEmpty()
                    )
                }
                showVideosSheet = next
            },
            onOpenUrlEditor = {
                closeAllPopups()
                urlEditorOpen = true
            },
            onSelectGroupTab = { tabId ->
                val targetTab = uiState.tabs.firstOrNull { it.id == tabId }
                if (targetTab != null) {
                    activeWebView?.let { wv ->
                        captureWebViewThumbnail(wv)?.let { bmp -> tabThumbnails[activeTab.id] = bmp }
                    }
                    viewModel.selectTab(tabId)
                }
            },
            onNewTabInGroup = { _ ->
                viewModel.openChildTabFrom(activeTab.id)
            },
            onStopOrReload = {
                tabErrors.remove(activeTab.id)
                tabHttpsWarnings.remove(activeTab.id)
                if (activeTab.isLoading) activeWebView?.stopLoading() else activeWebView?.reload()
            },
            onBack = { activeWebView?.goBack() },
            onGoForward = { activeWebView?.goForward() },
            onOpenVideoOnly = openVideoOnlyPage,
            onOpenTabs = {
                closeAllPopups()
                activeWebView?.let { wv ->
                    captureWebViewThumbnail(wv)?.let { bmp ->
                        tabThumbnails[activeTab.id] = bmp
                    }
                }
                showTabsSheet = true
            },
            onOpenSettings = {
                closeAllPopups()
                onOpenSettings()
            }
        )
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hideBars = !isLandscape && (hideUiMode || (barsScrollHidden && !uiState.elementPickerActive && !urlEditorOpen && !anyDockPopupOpen))
    val barHideFraction by animateFloatAsState(
        targetValue = if (hideBars) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "browserBarsHide"
    )
    val bottomBarHeightDp = if (isLandscape) 12.dp else with(density) { bottomBarHeightPx.toDp() }
    val sideRailWidthDp = 56.dp
    val restPaddingActive = !isLandscape && !hideBars && barHideFraction <= 0.02f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val rf = revealFraction.coerceIn(0f, 1f)
                val bp = browserBackAnim.value
                val exitingToDownloads = bp > 0.001f &&
                    !anyDockPopupOpen &&
                    !videoOnlyPage &&
                    !urlEditorOpen &&
                    activeWebView?.canGoBack() != true &&
                    doubleBackPressed
                translationX = when {
                    exitingToDownloads -> size.width * bp
                    rf < 0.999f -> size.width * (1f - rf)
                    else -> 0f
                }
                alpha = if (rf <= 0.005f) 0f else 1f
            }
            .background(if (useDarkCanvas) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .padding(
                    end = if (isLandscape && !hideUiMode) sideRailWidthDp else 0.dp,
                    bottom = if (!isLandscape && restPaddingActive && !showCustomStartPage) {
                        (bottomBarHeightDp - 10.dp).coerceAtLeast(0.dp)
                    } else {
                        0.dp
                    }
                )
        ) {
            AndroidView(
                factory = { ctx -> FrameLayout(ctx).apply { setBackgroundColor(canvasArgb) } },
                update = { container ->
                    container.setBackgroundColor(canvasArgb)
                    val targetTab = uiState.activeTab ?: return@AndroidView
                    val targetId = targetTab.id
                    val tabHost = AdblockEngine.extractHost(targetTab.url)
                    val isNewWebView = !webViewPool.containsKey(targetId)
                    // Defer cold Chromium WebView creation while showing the custom start page so Browser opens instantly.
                    if (isNewWebView && showCustomStartPage) {
                        container.visibility = View.GONE
                        return@AndroidView
                    }
                    container.visibility = if ((isVisible || revealFraction > 0.02f) && !showCustomStartPage) View.VISIBLE else View.GONE
                    val targetWebView = webViewPool.getOrPut(targetId) {
                        createPooledWebView(
                            ctx = container.context,
                            tabId = targetId,
                            mainHandler = mainHandler,
                            initialSettings = latestSettings,
                            canvasColorArgb = canvasArgb,
                            hideUntilDarkCommit = useDarkCanvas,
                            getLiveSettings = { latestSettings },
                            getLiveCosmeticIndex = { latestCosmeticIndex },
                            getLiveScripts = { latestScripts },
                            getIsDesktopUi = { uiState.tabs.firstOrNull { it.id == targetId }?.isDesktopMode == true },
                            onBarsHiddenChange = { hidden ->
                                if (!hideUiMode) barsScrollHidden = hidden
                            },
                            onPullRefreshProgress = { offset -> pullRefreshOffsetPx = offset },
                            onPullRefreshTrigger = { wv ->
                                pullRefreshOffsetPx = 0f
                                tabErrors.remove(targetId)
                                wv.reload()
                            },
                            onShowCustomView = { view, callback ->
                                customVideoView = view
                                customVideoCallback = callback
                            },
                            onHideCustomView = {
                                customVideoView = null
                                customVideoCallback = null
                            },
                            viewModel = viewModel,
                            onDoubleBackReset = { doubleBackPressed = false },
                            onContextMenuUrl = { contextMenuUrl = it },
                            onSaveMobileUa = { ua -> mobileUserAgents[targetId] = ua },
                            onPageError = { errMsg ->
                                if (errMsg == null) tabErrors.remove(targetId) else tabErrors[targetId] = errMsg
                            },
                            onPageThumbnailReady = { bmp ->
                                tabThumbnails[targetId] = bmp
                            },
                            onHttpsUpgradeRequested = { upgradedUrl, originalHttpUrl ->
                                tabHttpsUpgradeTargets[targetId] = upgradedUrl to originalHttpUrl
                            },
                            onCheckHttpsUpgradeFailure = { failedUrl ->
                                val pair = tabHttpsUpgradeTargets[targetId]
                                if (pair != null && pair.first.equals(failedUrl, ignoreCase = true)) {
                                    val failedHost = AdblockEngine.extractHost(pair.second)
                                    tabHttpsWarnings[targetId] = failedHost to pair.second
                                    tabHttpsUpgradeTargets.remove(targetId)
                                    true
                                } else {
                                    false
                                }
                            },
                            onWebPermissionRequest = { req ->
                                val reqOriginHost = AdblockEngine.extractHost(req.origin?.toString().orEmpty())
                                if (reqOriginHost.isBlank()) {
                                    runCatching { req.deny() }
                                    return@createPooledWebView
                                }
                                val allowedResPairs = req.resources.orEmpty().mapNotNull { res ->
                                    when (res) {
                                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> res to SitePermissionType.CAMERA
                                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> res to SitePermissionType.MICROPHONE
                                        PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> res to SitePermissionType.PROTECTED_MEDIA
                                        else -> null
                                    }
                                }
                                val mapped = allowedResPairs.map { it.second }.distinct()
                                if (mapped.isEmpty()) {
                                    runCatching { req.deny() }
                                } else {
                                    val live = latestSettings
                                    val decisions = mapped.map { it to live.permissionForHost(reqOriginHost, it) }
                                    val grantableResources = allowedResPairs.map { it.first }.toTypedArray()
                                    when {
                                        decisions.any { it.second == SitePermissionDecision.BLOCK } -> {
                                            runCatching { req.deny() }
                                        }
                                        decisions.all { it.second == SitePermissionDecision.ALLOW } -> {
                                            ensureAndroidPermissionsFor(mapped) { ok ->
                                                if (ok) runCatching { req.grant(grantableResources) } else runCatching { req.deny() }
                                            }
                                        }
                                        else -> {
                                            pendingPermission = PendingWebPermission(
                                                host = reqOriginHost,
                                                types = mapped,
                                                webRequest = req
                                            )
                                        }
                                    }
                                }
                            },
                            onGeoPermissionRequest = { origin, cb ->
                                val reqHost = AdblockEngine.extractHost(origin)
                                if (reqHost.isBlank()) {
                                    cb.invoke(origin, false, false)
                                    return@createPooledWebView
                                }
                                when (latestSettings.permissionForHost(reqHost, SitePermissionType.LOCATION)) {
                                    SitePermissionDecision.BLOCK -> cb.invoke(origin, false, false)
                                    SitePermissionDecision.ALLOW -> {
                                        ensureAndroidPermissionsFor(listOf(SitePermissionType.LOCATION)) { ok ->
                                            cb.invoke(origin, ok, false)
                                        }
                                    }
                                    SitePermissionDecision.ASK -> {
                                        pendingPermission = PendingWebPermission(
                                            host = reqHost,
                                            types = listOf(SitePermissionType.LOCATION),
                                            geoOrigin = origin,
                                            geoCallback = cb
                                        )
                                    }
                                }
                            }
                        )
                    }
                    // Evict oldest inactive WebViews beyond 4 live instances to prevent RAM bloat & GC jank.
                    val webViewPoolMax = 4
                    if (webViewPool.size > webViewPoolMax) {
                        val toEvict = webViewPool.keys.firstOrNull { it != targetId }
                        if (toEvict != null) {
                            webViewPool.remove(toEvict)?.let { evicted ->
                                safeDestroyWebView(evicted)
                            }
                        }
                    }

                    // Swap active WebView only when active tab changes (never mutate WebSettings on progress/ad ticks).
                    val currentChild = if (container.childCount > 0) container.getChildAt(0) as? BrowserWebView else null
                    if (currentChild !== targetWebView) {
                        currentChild?.onPause()
                        targetWebView.setBackgroundColor(canvasArgb)
                        container.removeAllViews()
                        (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                        container.addView(
                            targetWebView,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                        if (isVisible) targetWebView.onResume() else targetWebView.onPause()
                        activeWebView = targetWebView
                        applyDynamicSettings(targetWebView, latestSettings, tabHost)
                        applyDesktopMode(
                            targetWebView,
                            desktopUi = targetTab.isDesktopMode,
                            spoofDesktop = latestSettings.isSpoofDesktopForHost(tabHost),
                            mobileUserAgent = mobileUserAgents[targetId].orEmpty()
                        )
                    } else if (activeWebView !== targetWebView) {
                        activeWebView = targetWebView
                    }

                    if (isNewWebView) {
                        val urlToLoad = targetTab.url.ifBlank { viewModel.startPageUrl() }
                        val isCustomHome = urlToLoad.isBlank() ||
                            urlToLoad.equals("about:blank", ignoreCase = true) ||
                            (DownloadUtils.isStartOrSearchPage(urlToLoad, appSettings.browserStartPage, appSettings.browserSearchEngine) &&
                                !urlToLoad.contains('?') && !urlToLoad.contains('#'))
                        if (isCustomHome) {
                            viewModel.setTabHost(targetId, "")
                            targetWebView.loadUrl("about:blank")
                        } else {
                            viewModel.setTabHost(targetId, urlToLoad)
                            val headers = if (appSettings.browserDoNotTrack) mapOf("DNT" to "1") else emptyMap()
                            targetWebView.loadUrl(urlToLoad, headers)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (showCustomStartPage && isVisible) {
                BrowserStartPage(
                    searchEngineTemplate = appSettings.browserSearchEngine,
                    searchEngines = appSettings.searchEngines,
                    favorites = appSettings.favoriteSites,
                    bookmarks = bookmarks,
                    bookmarkIconPaths = appSettings.bookmarkIconPaths,
                    showClipboard = appSettings.startPageShowClipboard,
                    showWidgets = appSettings.showStartWidgets,
                    showFavorites = appSettings.showStartFavorites,
                    showBookmarks = appSettings.showStartBookmarks,
                    showEngines = appSettings.startPageShowEngines,
                    blockedAdsCount = remember(uiState.tabs) { uiState.tabs.sumOf { it.blockedCount } },
                    activeDownloadsCount = activeDownloadCount,
                    bgColorArgb = appSettings.startPageBgColor,
                    fontScalePercent = appSettings.startPageFontScale,
                    onSelectSearchEngine = { template ->
                        viewModel.settingsStore.update { it.withSearchEngineSelection(template) }
                    },
                    onUpdateSearchEngines = { updated ->
                        viewModel.settingsStore.update { it.copy(searchEngines = updated) }
                    },
                    onToggleShowClipboard = { show ->
                        viewModel.settingsStore.update { it.copy(startPageShowClipboard = show) }
                    },
                    onToggleShowWidgets = { show ->
                        viewModel.settingsStore.update { it.copy(showStartWidgets = show) }
                    },
                    onToggleShowFavorites = { show ->
                        viewModel.settingsStore.update { it.copy(showStartFavorites = show) }
                    },
                    onToggleShowBookmarks = { show ->
                        viewModel.settingsStore.update { it.copy(showStartBookmarks = show) }
                    },
                    onToggleShowEngines = { show ->
                        viewModel.settingsStore.update { it.copy(startPageShowEngines = show) }
                    },
                    onUpdateBgColor = { argb ->
                        viewModel.settingsStore.update { it.copy(startPageBgColor = argb) }
                    },
                    onUpdateFontScale = { pct ->
                        viewModel.settingsStore.update { it.copy(startPageFontScale = pct.coerceIn(80, 130)) }
                    },
                    onNavigate = { target -> loadTargetInTab(activeTab.id, target) },
                    onDownloadClipboardUrl = { url ->
                        closeAllPopups()
                        viewModel.onDownloadRequested(url = url)
                    },
                    onGoToDownloads = onBackToDownloads,
                    onAddFavorite = { name, url, iconPath ->
                        viewModel.settingsStore.update { s ->
                            val clean = s.favoriteSites.filterNot { it.url.equals(url, ignoreCase = true) }
                            s.copy(favoriteSites = clean + com.chandyou.downloadman.core.settings.FavoriteSite(name, url, iconPath))
                        }
                    },
                    onUpdateFavorite = { oldFav, newFav ->
                        viewModel.settingsStore.update { s ->
                            s.copy(
                                favoriteSites = s.favoriteSites.map {
                                    if (it.url == oldFav.url && it.name == oldFav.name) newFav else it
                                }
                            )
                        }
                    },
                    onUpdateFavoriteIcon = { fav, iconPath ->
                        viewModel.settingsStore.update { s ->
                            s.copy(
                                favoriteSites = s.favoriteSites.map {
                                    if (it.url == fav.url && it.name == fav.name) it.copy(iconPath = iconPath) else it
                                }
                            )
                        }
                    },
                    onRemoveFavorite = { fav ->
                        viewModel.settingsStore.update { s ->
                            s.copy(favoriteSites = s.favoriteSites.filterNot { it == fav })
                        }
                    },
                    onUpdateBookmarkIcon = { url, iconPath ->
                        viewModel.settingsStore.update { s ->
                            s.copy(bookmarkIconPaths = s.bookmarkIconPaths + (url to iconPath))
                        }
                    },
                    onManageBookmarks = {
                        closeAllPopups()
                        showBookmarks = true
                    },
                    bottomDockPaddingDp = if (isLandscape) 16.dp else 132.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            tabHttpsWarnings[activeTab.id]?.let { (warnHost, originalHttpUrl) ->
                if (isVisible) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.https_warning_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = warnHost,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.https_warning_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        tabHttpsWarnings.remove(activeTab.id)
                                        if (activeWebView?.canGoBack() == true) {
                                            activeWebView?.goBack()
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.go_back))
                                }
                                Button(
                                    onClick = {
                                        viewModel.allowHttpException(warnHost)
                                        tabHttpsWarnings.remove(activeTab.id)
                                        tabErrors.remove(activeTab.id)
                                        activeWebView?.loadUrl(originalHttpUrl)
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.continue_to_http))
                                }
                            }
                        }
                    }
                }
            }

            tabErrors[activeTab.id]?.let { errorText ->
                if (isVisible && !tabHttpsWarnings.containsKey(activeTab.id)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                tabErrors.remove(activeTab.id)
                                activeWebView?.reload()
                            }) {
                                Text(stringResource(R.string.retry))
                            }
                            if (activeTab.url.startsWith("http", ignoreCase = true)) {
                                TextButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, activeTab.url.toUri()))
                                    }
                                }) {
                                    Text(stringResource(R.string.open_in_chrome))
                                }
                            }
                        }
                    }
                }
            }

            if (isVisible && pullRefreshOffsetPx > 6f) {
                val ptrThreshold = with(density) { 92.dp.toPx() }
                val progressFrac = (pullRefreshOffsetPx / ptrThreshold).coerceIn(0f, 1f)
                Surface(
                    shape = CircleShape,
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            translationY = (pullRefreshOffsetPx * 0.55f).coerceAtMost(with(density) { 84.dp.toPx() })
                            alpha = (progressFrac * 1.4f).coerceIn(0f, 1f)
                        }
                        .size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(
                            progress = { progressFrac },
                            strokeWidth = 2.5.dp,
                            color = if (progressFrac >= 1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (isVisible && hideBars && activeTab.isLoading) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(2.dp)
            )
        }

        AnimatedVisibility(
            visible = isVisible && anyDockPopupOpen && !urlEditorOpen,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(150))
        ) {
            val scrimInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.60f))
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClick = closeAllPopups
                    )
            )
        }

        if (isVisible && !urlEditorOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        bottom = bottomBarHeightDp,
                        start = 12.dp,
                        end = if (isLandscape) sideRailWidthDp + 12.dp else 12.dp
                    )
            ) {
                BrowserAnchoredSheet(
                    visible = showShieldsPopup,
                    onDismiss = { showShieldsPopup = false },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FloatingShieldsCard(
                        host = currentHost,
                        currentUrl = activeTab.url,
                        adblockEnabled = appSettings.adblockEnabled,
                        sitePaused = sitePaused,
                        blockedCount = activeTab.blockedCount,
                        aggressive = siteAggressiveEnabled,
                        sitePopupBlocked = appSettings.isPopupBlockedForHost(currentHost),
                        siteTimerSkipper = appSettings.isTimerSkipperEnabledForHost(currentHost),
                        siteClickHijackBlocked = appSettings.isClickHijackBlockedForHost(currentHost),
                        siteDarkEnabled = siteDarkEnabled,
                        spoofDesktop = siteSpoofDesktopEnabled,
                        hostCssRuleCount = hostCssRuleCount,
                        textZoomPercent = appSettings.textZoomForHost(currentHost),
                        thirdPartyCookiesBlocked = appSettings.isThirdPartyCookiesBlockedForHost(currentHost),
                        strictReferer = appSettings.isStrictRefererForHost(currentHost),
                        autoClearOnClose = appSettings.isAutoClearSiteDataForHost(currentHost),
                        httpsOnly = appSettings.browserHttpsOnly,
                        hostPermissions = appSettings.permissionsSummaryForHost(currentHost),
                        cookiesPreview = produceState(
                            initialValue = emptyList<Pair<String, String>>(),
                            showShieldsPopup,
                            currentHost,
                            activeTab.url
                        ) {
                            value = if (showShieldsPopup && currentHost.isNotBlank()) {
                                withContext(Dispatchers.IO) {
                                    viewModel.getCookiesPreviewForHost(activeTab.url.ifBlank { currentHost })
                                }
                            } else {
                                emptyList()
                            }
                        }.value,
                        onToggleSiteShields = {
                            if (currentHost.isNotBlank()) {
                                viewModel.toggleSiteShields(currentHost)
                                activeWebView?.reload()
                            }
                        },
                        onToggleSitePopupBlocker = { viewModel.toggleSitePopupBlocker(currentHost) },
                        onToggleAggressive = { v ->
                            viewModel.toggleSiteAggressive(currentHost, v)
                            activeWebView?.reload()
                        },
                        onToggleSiteClickHijack = { viewModel.toggleSiteClickHijackBlocker(currentHost) },
                        onToggleSiteTimerSkipper = { viewModel.toggleSiteTimerSkipper(currentHost) },
                        onToggleSiteDarkMode = { viewModel.toggleSiteDarkMode(currentHost) },
                        onToggleSpoofDesktop = {
                            val nextSpoof = !latestSettings.isSpoofDesktopForHost(currentHost)
                            viewModel.toggleSiteSpoofDesktop(currentHost)
                            viewModel.resetMediaForReload(activeTab.id)
                            activeWebView?.let { wv ->
                                applyDesktopMode(
                                    wv,
                                    desktopUi = activeTab.isDesktopMode,
                                    spoofDesktop = nextSpoof,
                                    mobileUserAgent = mobileUserAgents[activeTab.id].orEmpty()
                                )
                                wv.reload()
                            }
                        },
                        onChangeTextZoom = { nextZoom ->
                            viewModel.setHostTextZoom(currentHost, nextZoom)
                        },
                        onToggleThirdPartyCookies = {
                            viewModel.toggleThirdPartyCookiesForHost(currentHost)
                            activeWebView?.reload()
                        },
                        onToggleStrictReferer = {
                            viewModel.toggleStrictRefererForHost(currentHost)
                        },
                        onToggleAutoClearOnClose = {
                            viewModel.toggleAutoClearSiteDataForHost(currentHost)
                        },
                        onCycleSitePermission = { type ->
                            val curDec = latestSettings.permissionForHost(currentHost, type)
                            val nextDec = when (curDec) {
                                SitePermissionDecision.ASK -> SitePermissionDecision.ALLOW
                                SitePermissionDecision.ALLOW -> SitePermissionDecision.BLOCK
                                SitePermissionDecision.BLOCK -> SitePermissionDecision.ASK
                            }
                            viewModel.setHostPermission(currentHost, type, nextDec)
                        },
                        onClearCookies = {
                            if (currentHost.isNotBlank()) {
                                viewModel.clearHostCookies(activeTab.url.ifBlank { currentHost })
                                activeWebView?.reload()
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.site_cookies_cleared, currentHost),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onClearStorage = {
                            if (currentHost.isNotBlank()) {
                                viewModel.clearHostStorage(activeTab.url.ifBlank { currentHost })
                                activeWebView?.reload()
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.site_storage_cleared, currentHost),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onClearCache = {
                            if (currentHost.isNotBlank()) {
                                activeWebView?.let { wv ->
                                    wv.clearCache(true)
                                    wv.reload()
                                }
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.site_cache_cleared, currentHost),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onResetPermissions = {
                            if (currentHost.isNotBlank()) {
                                viewModel.clearHostPermissionsAndOverrides(currentHost)
                                activeWebView?.reload()
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.site_permissions_reset, currentHost),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onClearSiteData = {
                            if (currentHost.isNotBlank()) {
                                viewModel.clearHostAllData(activeTab.url.ifBlank { currentHost })
                                activeWebView?.let { wv ->
                                    wv.clearCache(true)
                                    wv.reload()
                                }
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.site_data_cleared, currentHost),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onToggleHttpsOnly = {
                            viewModel.settingsStore.update { it.copy(browserHttpsOnly = !it.browserHttpsOnly) }
                        },
                        onHideUi = {
                            closeAllPopups()
                            hideUiMode = true
                        },
                        onBlockElement = {
                            closeAllPopups()
                            viewModel.startElementPicker()
                        },
                        onClearHostBlockedElements = {
                            if (currentHost.isNotBlank()) {
                                viewModel.clearHostCssRules(currentHost)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.shields_clear_elements_done, currentHost),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }

                BrowserAnchoredSheet(
                    visible = showMenu,
                    onDismiss = { showMenu = false },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FloatingMenuCard(
                        isLoading = activeTab.isLoading,
                        isBookmarked = activeTab.isBookmarked,
                        isDesktopMode = activeTab.isDesktopMode,
                        canGoForward = activeTab.canGoForward || activeWebView?.canGoForward() == true,
                        onStopOrReload = {
                            closeAllPopups()
                            tabErrors.remove(activeTab.id)
                            if (activeTab.isLoading) activeWebView?.stopLoading() else activeWebView?.reload()
                        },
                        onToggleBookmark = {
                            closeAllPopups()
                            if (activeTab.url.isNotBlank()) {
                                val wasBookmarked = activeTab.isBookmarked
                                viewModel.toggleBookmarkCurrentPage()
                                Toast.makeText(
                                    context,
                                    if (wasBookmarked) R.string.bookmark_removed else R.string.bookmark_added,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onCopyUrl = {
                            closeAllPopups()
                            copyCurrentUrlAction()
                        },
                        onShareUrl = {
                            closeAllPopups()
                            shareUrlAction(activeTab.url.ifBlank { activeTab.addressText })
                        },
                        onNewTab = {
                            closeAllPopups()
                            viewModel.newTab()
                        },
                        onEditCurrentBookmark = {
                            closeAllPopups()
                            val url = activeTab.url
                            if (url.isNotBlank()) {
                                editingCurrentBookmark = bookmarks.firstOrNull { it.url == url }
                                    ?: BrowserBookmark(url = url, name = activeTab.title.ifBlank { url })
                            }
                        },
                        onOpenBookmarks = {
                            closeAllPopups()
                            showBookmarks = true
                        },
                        onStartElementPicker = {
                            closeAllPopups()
                            viewModel.startElementPicker()
                        },
                        onToggleDesktop = {
                            val nextDesktop = !activeTab.isDesktopMode
                            viewModel.toggleDesktopMode()
                            viewModel.resetMediaForReload(activeTab.id)
                            activeWebView?.let { wv ->
                                applyDesktopMode(
                                    wv,
                                    desktopUi = nextDesktop,
                                    spoofDesktop = latestSettings.isSpoofDesktopForHost(currentHost),
                                    mobileUserAgent = mobileUserAgents[activeTab.id].orEmpty()
                                )
                                wv.reload()
                            }
                        },
                        onGoStartPage = {
                            closeAllPopups()
                            loadTargetInTab(activeTab.id, viewModel.startPageUrl())
                        },
                        onGoForward = {
                            closeAllPopups()
                            activeWebView?.goForward()
                        },
                        onCloseBrowser = {
                            closeAllPopups()
                            VideoPlaybackManager.stopAndRelease()
                            mainHandler.removeCallbacksAndMessages(null)
                            webViewPool.values.forEach { safeDestroyWebView(it) }
                            webViewPool.clear()
                            mobileUserAgents.clear()
                            tabThumbnails.clear()
                            tabErrors.clear()
                            tabHttpsUpgradeTargets.clear()
                            tabHttpsWarnings.clear()
                            activeWebView = null
                            viewModel.closeAllTabsAndReset()
                            onFullCloseBrowser()
                        }
                    )
                }

                BrowserAnchoredSheet(
                    visible = showDownloadsSheet,
                    onDismiss = { showDownloadsSheet = false },
                    scrollable = false,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FloatingDownloadsCard(
                        downloads = sessionDownloads,
                        onPause = viewModel::pauseDownload,
                        onResume = viewModel::resumeDownload,
                        onCancel = viewModel::cancelDownload,
                        onDelete = viewModel::deleteDownload
                    )
                }

                FloatingDockPopup(
                    visible = showVideosSheet,
                    transformOrigin = TransformOrigin(0.45f, 1f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    val currentUa = activeWebView?.settings?.userAgentString.orEmpty()
                    FloatingDetectedVideosCard(
                        mediaList = activeTab.detectedMedia,
                        userAgent = currentUa,
                        playbackState = playbackState,
                        onRescan = {
                            activeWebView?.let { wv ->
                                injectYouTubeAdblock(wv, currentHost, appSettings)
                                wv.evaluateJavascript(AdblockEngine.SCAN_DOM_VIDEOS_JS, null)
                                viewModel.triggerDeepExtraction(
                                    tabId = activeTab.id,
                                    pageUrl = activeTab.url,
                                    userAgent = currentUa,
                                    force = true
                                )
                            }
                        },
                        onClearList = { viewModel.clearMediaList(activeTab.id) },
                        onRemoveFromList = { item -> viewModel.removeMediaItem(activeTab.id, item) },
                        onWatchInline = { item ->
                            activeWebView?.evaluateJavascript(
                                "document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});",
                                null
                            )
                            VideoPlaybackManager.openMedia(context, item, currentUa, inline = true)
                        },
                        onExpandFullscreen = {
                            VideoPlaybackManager.showPlayerUi()
                            closeAllPopups()
                        },
                        onStopInline = VideoPlaybackManager::stopAndRelease,
                        onTogglePagePlayPause = { item ->
                            if (item.domIndex >= 0) {
                                activeWebView?.evaluateJavascript(
                                    "(function(){var v=document.querySelectorAll('video')[${item.domIndex}];if(v){if(v.paused)v.play();else v.pause();}})();" +
                                        AdblockEngine.SCAN_DOM_VIDEOS_JS,
                                    null
                                )
                            }
                        },
                        onStopVideo = { item ->
                            activeWebView?.evaluateJavascript(
                                AdblockEngine.buildStopVideoJs(item.domIndex, item.url),
                                null
                            )
                            viewModel.stopMediaItem(activeTab.id, item)
                        },
                        onDownload = { item, selectedUrl, selectedAudio ->
                            closeAllPopups()
                            viewModel.onDownloadRequested(
                                url = selectedUrl,
                                referer = item.pageUrl.ifBlank { activeTab.url },
                                userAgent = currentUa,
                                extraHeaders = item.capturedHeaders,
                                audioUrl = selectedAudio,
                                suggestedFileName = item.title
                            )
                        },
                        onShare = { item -> shareUrlAction(item.url) },
                        onCopy = { item ->
                            runCatching {
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText(item.url, item.url))
                                Toast.makeText(context, R.string.text_copied_to_clipboard, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        if (isVisible) {
            AnimatedVisibility(
                visible = completedDownloadBanner != null,
                enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                completedDownloadBanner?.let { doneInfo ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF141417),
                        contentColor = Color.White,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tab_completed),
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.download_completed_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = doneInfo.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    completedDownloadBanner = null
                                    val app = context.applicationContext as com.chandyou.downloadman.DownloadManApp
                                    val rawUri = app.fileStorage.getFileUri(doneInfo.dirPath, doneInfo.fileName)
                                    if (rawUri != null) {
                                        val parsed = rawUri.toUri()
                                        val shareUri = if (parsed.scheme == "file") {
                                            val file = java.io.File(parsed.path.orEmpty())
                                            androidx.core.content.FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.provider",
                                                file
                                            )
                                        } else {
                                            parsed
                                        }
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(shareUri, doneInfo.mimeType)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching { context.startActivity(viewIntent) }.onFailure {
                                            Toast.makeText(context, R.string.error_no_app_to_open, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(stringResource(R.string.open), style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = { completedDownloadBanner = null },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.close),
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.elementPickerActive && pickerAtTop) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    ElementPickerBar(
                        host = currentHost,
                        selector = uiState.selectedElementSelector,
                        preview = uiState.selectedElementPreview,
                        chainSize = uiState.selectedElementChainSize,
                        depth = uiState.selectedElementDepth,
                        hasBottomBar = true,
                        isAtTop = true,
                        isMinimized = pickerMinimized,
                        onTogglePosition = { pickerAtTop = !pickerAtTop },
                        onToggleMinimized = { pickerMinimized = !pickerMinimized },
                        onDepthChange = { nextDepth ->
                            activeWebView?.evaluateJavascript(
                                "if(window.__dmPickerSetDepth)window.__dmPickerSetDepth($nextDepth);",
                                null
                            )
                        },
                        onBlockSite = { sel ->
                            viewModel.savePickedElementRule(currentHost, sel)
                        },
                        onCancel = viewModel::cancelElementPicker
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                AnimatedVisibility(
                    visible = playbackState.item != null &&
                        !playbackState.isUiVisible &&
                        !playbackState.isInlineVisible &&
                        !isInPipMode &&
                        !anyDockPopupOpen,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
                    exit = fadeOut(tween(140))
                ) {
                    ActivePlaybackMiniBar(
                        state = playbackState,
                        onOpen = VideoPlaybackManager::showPlayerUi,
                        onStop = VideoPlaybackManager::stopAndRelease,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                if (uiState.elementPickerActive && !pickerAtTop) {
                    ElementPickerBar(
                        host = currentHost,
                        selector = uiState.selectedElementSelector,
                        preview = uiState.selectedElementPreview,
                        chainSize = uiState.selectedElementChainSize,
                        depth = uiState.selectedElementDepth,
                        hasBottomBar = !hideBars,
                        isAtTop = false,
                        isMinimized = pickerMinimized,
                        onTogglePosition = { pickerAtTop = !pickerAtTop },
                        onToggleMinimized = { pickerMinimized = !pickerMinimized },
                        onDepthChange = { nextDepth ->
                            activeWebView?.evaluateJavascript(
                                "if(window.__dmPickerSetDepth)window.__dmPickerSetDepth($nextDepth);",
                                null
                            )
                        },
                        onBlockSite = { sel ->
                            viewModel.savePickedElementRule(currentHost, sel)
                        },
                        onCancel = viewModel::cancelElementPicker
                    )
                }
                if (!isLandscape) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { bottomBarHeightPx = it.height }
                            .graphicsLayer {
                                translationY = bottomBarHeightPx * barHideFraction
                                alpha = if (hideUiMode && barHideFraction > 0.98f) 0f else 1f
                            }
                    ) {
                        bottomChromeContent()
                    }
                }
            }

            if (isLandscape && !hideUiMode) {
                BrowserSideRail(
                    showCustomStartPage = showCustomStartPage,
                    isLoading = activeTab.isLoading,
                    canGoBack = activeTab.canGoBack || activeWebView?.canGoBack() == true,
                    activeDownloadCount = activeDownloadCount,
                    detectedVideoCount = activeTab.detectedMedia.size,
                    tabCount = uiState.tabs.size,
                    blockedCount = activeTab.blockedCount,
                    shieldsActive = shieldsActive,
                    showShieldsPopup = showShieldsPopup,
                    onToggleShieldsPopup = {
                        val next = !showShieldsPopup
                        closeAllPopups()
                        showShieldsPopup = next
                    },
                    showMenu = showMenu,
                    onToggleMenuPopup = {
                        val next = !showMenu
                        closeAllPopups()
                        showMenu = next
                    },
                    showDownloadsPopup = showDownloadsSheet,
                    onToggleDownloadsPopup = {
                        val next = !showDownloadsSheet
                        closeAllPopups()
                        showDownloadsSheet = next
                    },
                    showVideosPopup = showVideosSheet,
                    onToggleVideosPopup = {
                        val next = !showVideosSheet
                        closeAllPopups()
                        if (next) {
                            activeWebView?.evaluateJavascript(AdblockEngine.SCAN_DOM_VIDEOS_JS, null)
                            viewModel.triggerDeepExtraction(
                                tabId = activeTab.id,
                                pageUrl = activeTab.url,
                                userAgent = activeWebView?.settings?.userAgentString.orEmpty()
                            )
                        }
                        showVideosSheet = next
                    },
                    onOpenUrlEditor = {
                        closeAllPopups()
                        urlEditorOpen = true
                    },
                    onStopOrReload = {
                        tabErrors.remove(activeTab.id)
                        tabHttpsWarnings.remove(activeTab.id)
                        if (activeTab.isLoading) activeWebView?.stopLoading() else activeWebView?.reload()
                    },
                    onBack = { activeWebView?.goBack() },
                    onOpenVideoOnly = openVideoOnlyPage,
                    onOpenTabs = {
                        closeAllPopups()
                        activeWebView?.let { wv ->
                            captureWebViewThumbnail(wv)?.let { bmp ->
                                tabThumbnails[activeTab.id] = bmp
                            }
                        }
                        showTabsSheet = true
                    },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        FullscreenCustomVideoHost(customVideoView = customVideoView)

        if (isVisible && urlEditorOpen) {
            ChromeUrlEditorOverlay(
                currentUrl = activeTab.url,
                pageTitle = activeTab.title,
                host = currentHost,
                bookmarks = bookmarks,
                onNavigateUrl = { target ->
                    urlEditorOpen = false
                    loadTargetInTab(activeTab.id, target)
                },
                onCopyUrl = { url ->
                    if (url.isNotBlank()) {
                        runCatching {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText(url, url))
                            Toast.makeText(context, R.string.text_copied_to_clipboard, Toast.LENGTH_SHORT).show()
                        }
                    }
                    urlEditorOpen = false
                },
                onShareUrl = {
                    shareUrlAction(activeTab.url.ifBlank { activeTab.addressText })
                    urlEditorOpen = false
                },
                onDismiss = {
                    urlEditorOpen = false
                    focusManager.clearFocus()
                }
            )
        }
    }

    contextMenuUrl?.let { linkUrl ->
        ModalBottomSheet(onDismissRequest = { contextMenuUrl = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = linkUrl,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(stringResource(R.string.open_in_new_tab)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_tabs), contentDescription = null) },
                    modifier = Modifier.combinedClickable(onClick = {
                        contextMenuUrl = null
                        viewModel.openChildTabFrom(sourceTabId = activeTab.id, url = linkUrl)
                    })
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.download_from_link)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
                    modifier = Modifier.combinedClickable(onClick = {
                        contextMenuUrl = null
                        viewModel.onDownloadRequested(
                            url = linkUrl,
                            referer = activeTab.url,
                            userAgent = activeWebView?.settings?.userAgentString.orEmpty()
                        )
                    })
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.share_url)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_share), contentDescription = null) },
                    modifier = Modifier.combinedClickable(onClick = {
                        contextMenuUrl = null
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, linkUrl)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_url)))
                        }
                    })
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.copy)) },
                    leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    modifier = Modifier.combinedClickable(onClick = {
                        contextMenuUrl = null
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText(linkUrl, linkUrl))
                        Toast.makeText(context, R.string.text_copied_to_clipboard, Toast.LENGTH_SHORT).show()
                    })
                )
            }
        }
    }

    if (videoOnlyPage) {
        val currentUa = activeWebView?.settings?.userAgentString.orEmpty()
        val requestedUrl = videoOnlyExtraction.requestUrl
        val pageMedia = if (requestedUrl.isBlank() || requestedUrl.equals(activeTab.url, ignoreCase = true)) {
            activeTab.detectedMedia
        } else {
            emptyList()
        }
        val videoOnlyMedia = remember(pageMedia, videoOnlyExtraction.media) {
            (pageMedia + videoOnlyExtraction.media)
                .distinctBy { "${it.sourceType}|${VideoExtractor.mediaSessionKey(it.url)}" }
        }
        VideoOnlyPlayerPage(
            initialUrl = requestedUrl.ifBlank { activeTab.url },
            mediaList = videoOnlyMedia,
            extraction = videoOnlyExtraction,
            userAgent = currentUa,
            onLoadUrl = { raw ->
                viewModel.startVideoOnlyExtraction(viewModel.resolveInputUrl(raw), currentUa)
            },
            onBack = {
                videoOnlyPage = false
                viewModel.resetVideoOnlyExtraction()
            }
        )
    }

    if (playbackState.item != null && playbackState.isUiVisible && !isInPipMode) {
        val currentUa = activeWebView?.settings?.userAgentString.orEmpty()
        CinemaVideoPlayerDialog(
            state = playbackState,
            pipSupported = pipSupported,
            onRequestPip = onRequestPip,
            onMinimizeToAudio = VideoPlaybackManager::minimizeToBackground,
            onDownload = { chosenUrl, chosenAudio ->
                val item = playbackState.item ?: return@CinemaVideoPlayerDialog
                VideoPlaybackManager.minimizeToBackground()
                viewModel.onDownloadRequested(
                    url = chosenUrl,
                    referer = item.pageUrl.ifBlank { activeTab.url },
                    userAgent = currentUa,
                    extraHeaders = item.capturedHeaders,
                    audioUrl = chosenAudio,
                    suggestedFileName = item.title
                )
            },
            onOpenExternal = {
                val u = playbackState.playUrl
                if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) {
                    VideoPlaybackManager.stopAndRelease()
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, u.toUri())) }
                }
            },
            onCloseStop = VideoPlaybackManager::stopAndRelease
        )
    }

    pendingPermission?.let { req ->
        ModalBottomSheet(onDismissRequest = {
            req.webRequest?.let { runCatching { it.deny() } }
            req.geoCallback?.invoke(req.geoOrigin, false, false)
            pendingPermission = null
        }) {
            val typeNames = req.types.joinToString(", ") { t ->
                when (t) {
                    SitePermissionType.CAMERA -> context.getString(R.string.perm_camera)
                    SitePermissionType.MICROPHONE -> context.getString(R.string.perm_microphone)
                    SitePermissionType.LOCATION -> context.getString(R.string.perm_location)
                    SitePermissionType.CLIPBOARD -> context.getString(R.string.perm_clipboard)
                    SitePermissionType.PROTECTED_MEDIA -> context.getString(R.string.perm_protected_media)
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    text = req.host,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${stringResource(R.string.site_permissions)}: $typeNames",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            req.types.forEach { t ->
                                viewModel.setHostPermission(req.host, t, SitePermissionDecision.BLOCK)
                            }
                            req.webRequest?.let { runCatching { it.deny() } }
                            req.geoCallback?.invoke(req.geoOrigin, false, false)
                            pendingPermission = null
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.perm_block), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            ensureAndroidPermissionsFor(req.types) { ok ->
                                if (ok) {
                                    req.webRequest?.let { runCatching { it.grant(it.resources) } }
                                    req.geoCallback?.invoke(req.geoOrigin, true, false)
                                } else {
                                    req.webRequest?.let { runCatching { it.deny() } }
                                    req.geoCallback?.invoke(req.geoOrigin, false, false)
                                }
                            }
                            pendingPermission = null
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.allow_once), maxLines = 1)
                    }
                    Button(
                        onClick = {
                            req.types.forEach { t ->
                                viewModel.setHostPermission(req.host, t, SitePermissionDecision.ALLOW)
                            }
                            ensureAndroidPermissionsFor(req.types) { ok ->
                                if (ok) {
                                    req.webRequest?.let { runCatching { it.grant(it.resources) } }
                                    req.geoCallback?.invoke(req.geoOrigin, true, false)
                                } else {
                                    req.webRequest?.let { runCatching { it.deny() } }
                                    req.geoCallback?.invoke(req.geoOrigin, false, false)
                                }
                            }
                            pendingPermission = null
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.always_allow), maxLines = 1)
                    }
                }
            }
        }
    }

    if (showTabsSheet) {
        ModernTabsOverlay(
            tabs = uiState.tabs,
            activeTabId = uiState.activeTabId,
            groups = uiState.groups,
            thumbnails = tabThumbnails,
            hasClosedTabToReopen = uiState.recentlyClosedTabs.isNotEmpty(),
            onSelectTab = { tabId ->
                viewModel.selectTab(tabId)
                showTabsSheet = false
            },
            onNewTab = { groupId ->
                viewModel.newTab(groupId = groupId, select = true)
                showTabsSheet = false
            },
            onCloseTab = viewModel::closeTab,
            onReopenClosedTab = {
                if (viewModel.reopenClosedTab() != null) {
                    showTabsSheet = false
                }
            },
            onCreateGroup = { name, tabId, colorArgb ->
                val gid = viewModel.createGroup(name, tabId)
                if (gid != null) {
                    viewModel.setGroupColor(gid, colorArgb)
                }
            },
            onRenameGroup = viewModel::renameGroup,
            onSetGroupColor = viewModel::setGroupColor,
            onAssignTabToGroup = viewModel::assignTabToGroup,
            onGroupTabsTogether = { srcId, dstId -> viewModel.groupTabsTogether(srcId, dstId) },
            onDeleteGroup = viewModel::deleteGroup,
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showBookmarks) {
        BookmarksBottomSheet(
            bookmarks = bookmarks,
            onOpen = { bookmark ->
                showBookmarks = false
                loadTargetInTab(activeTab.id, bookmark.url)
            },
            onUpdate = viewModel::updateBookmark,
            onShare = { targets ->
                val text = targets.joinToString("\n") { it.url }
                if (text.isNotBlank()) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_url)))
                    }
                }
            },
            onDelete = viewModel::deleteBookmarks,
            onDismiss = { showBookmarks = false }
        )
    }

    editingCurrentBookmark?.let { target ->
        EditBookmarkDialog(
            bookmark = target,
            onSave = { name, url ->
                viewModel.updateBookmark(target, name, url)
                editingCurrentBookmark = null
            },
            onDismiss = { editingCurrentBookmark = null }
        )
    }

    uiState.pendingDownload?.let { pending ->
        val addViewModel: AddDownloadViewModel = viewModel()
        AddDownloadSheet(
            viewModel = addViewModel,
            initialUrl = pending.url,
            initialReferer = pending.referer,
            initialUserAgent = pending.userAgent,
            initialExtraHeaders = pending.extraHeaders,
            initialAudioUrl = pending.audioUrl,
            initialSuggestedFileName = pending.suggestedFileName,
            onDismiss = viewModel::consumePendingDownload
        )
    }
}

private fun safeDestroyWebView(webView: WebView) {
    runCatching {
        (webView as? BrowserWebView)?.clearScheduled()
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.onPause()
        webView.removeJavascriptInterface("DownloadManBridge")
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }
}

private val TRANSPARENT_1X1_GIF: ByteArray = byteArrayOf(
    0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00, 0x80.toByte(),
    0x00, 0x00, 0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
    0x21, 0xF9.toByte(), 0x04, 0x01, 0x00, 0x00, 0x00, 0x00, 0x2C, 0x00,
    0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x02, 0x02, 0x44, 0x01, 0x00, 0x3B
)

private fun blockedWebResponse(url: String): WebResourceResponse {
    val lower = url.lowercase()
    val path = lower.substringBefore('?').substringBefore('#')
    val headers = mapOf("Access-Control-Allow-Origin" to "*")
    return when {
        path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
            path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".avif") -> {
            WebResourceResponse(
                "image/gif",
                null,
                200,
                "OK",
                headers,
                ByteArrayInputStream(TRANSPARENT_1X1_GIF)
            )
        }
        path.endsWith(".svg") -> {
            WebResourceResponse("image/svg+xml", "utf-8", 200, "OK", headers, ByteArrayInputStream(ByteArray(0)))
        }
        path.endsWith(".html") || path.endsWith(".htm") -> {
            WebResourceResponse("text/html", "utf-8", 200, "OK", headers, ByteArrayInputStream(ByteArray(0)))
        }
        path.endsWith(".xml") || "vast" in lower || "vmap" in lower -> {
            WebResourceResponse(
                "text/xml",
                "utf-8",
                200,
                "OK",
                headers,
                ByteArrayInputStream("<VAST version=\"3.0\"></VAST>".toByteArray(Charsets.UTF_8))
            )
        }
        path.endsWith(".json") || "alt=json" in lower || "/graphql" in path -> {
            WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                headers,
                ByteArrayInputStream("{}".toByteArray(Charsets.UTF_8))
            )
        }
        path.endsWith(".js") || path.endsWith(".mjs") -> {
            WebResourceResponse(
                "application/javascript",
                "utf-8",
                200,
                "OK",
                headers,
                ByteArrayInputStream("/* blocked */".toByteArray(Charsets.UTF_8))
            )
        }
        path.endsWith(".css") -> {
            WebResourceResponse("text/css", "utf-8", 200, "OK", headers, ByteArrayInputStream(ByteArray(0)))
        }
        else -> {
            WebResourceResponse("text/plain", "utf-8", 204, "No Content", headers, ByteArrayInputStream(ByteArray(0)))
        }
    }
}

private fun installDocumentStartHooks(webView: WebView): Boolean {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
    return runCatching {
        WebViewCompat.addDocumentStartJavaScript(
            webView,
            AdblockEngine.ADBLOCK_DOC_START_JS,
            setOf("*")
        )
        WebViewCompat.addDocumentStartJavaScript(
            webView,
            AdblockEngine.TIMER_SKIPPER_DOC_START_JS,
            setOf("*")
        )
        WebViewCompat.addDocumentStartJavaScript(
            webView,
            AdblockEngine.YOUTUBE_DOC_START_ADBLOCK_JS,
            setOf("https://*.youtube.com", "https://youtube.com", "https://*.youtu.be", "https://*.youtube-nocookie.com")
        )
        WebViewCompat.addDocumentStartJavaScript(
            webView,
            AdblockEngine.INSTALL_MEDIA_SNIFFER_JS,
            setOf("*")
        )
        WebViewCompat.addDocumentStartJavaScript(
            webView,
            AdblockEngine.FIRST_PARTY_AD_SCRIPTLET_JS,
            setOf("*")
        )
        true
    }.getOrDefault(false)
}

private val DEFAULT_VIDEO_POSTER_BMP: Bitmap by lazy {
    Bitmap.createBitmap(1, 1, Bitmap.Config.RGB_565)
}

internal val VIDEO_THUMB_CACHE = android.util.LruCache<String, Bitmap>(40)

private fun captureWebViewThumbnail(webView: WebView): Bitmap? = runCatching {
    if (webView.width <= 0 || webView.height <= 0) return@runCatching null
    val targetW = 320
    val ratio = webView.height.toFloat() / webView.width.toFloat()
    val targetH = (targetW * ratio).toInt().coerceIn(180, 512)
    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
    val canvas = AndroidCanvas(bmp)
    val scale = targetW.toFloat() / webView.width.toFloat()
    canvas.scale(scale, scale)
    webView.draw(canvas)
    bmp
}.getOrNull()

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
private fun createPooledWebView(
    ctx: Context,
    tabId: String,
    mainHandler: Handler,
    initialSettings: AppSettings,
    canvasColorArgb: Int,
    hideUntilDarkCommit: Boolean,
    getLiveSettings: () -> AppSettings,
    getLiveCosmeticIndex: () -> AdblockEngine.IndexedCosmeticRules,
    getLiveScripts: () -> List<BrowserScript>,
    getIsDesktopUi: () -> Boolean,
    onBarsHiddenChange: (Boolean) -> Unit,
    onPullRefreshProgress: (Float) -> Unit,
    onPullRefreshTrigger: (BrowserWebView) -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
    viewModel: BrowserViewModel,
    onDoubleBackReset: () -> Unit,
    onContextMenuUrl: (String) -> Unit,
    onSaveMobileUa: (String) -> Unit,
    onPageError: (String?) -> Unit,
    onPageThumbnailReady: (Bitmap) -> Unit,
    onHttpsUpgradeRequested: (upgradedUrl: String, originalHttpUrl: String) -> Unit,
    onCheckHttpsUpgradeFailure: (failedUrl: String) -> Boolean,
    onWebPermissionRequest: (PermissionRequest) -> Unit,
    onGeoPermissionRequest: (origin: String, callback: GeolocationPermissions.Callback) -> Unit
): BrowserWebView = BrowserWebView(ctx).apply {
    setBackgroundColor(canvasColorArgb)
    if (hideUntilDarkCommit) {
        alpha = 0f
        postDelayed({ if (alpha < 1f) alpha = 1f }, 450L)
    }
    configureWebViewSettings(this, initialSettings)
    val defaultMobileUa = settings.userAgentString
    onSaveMobileUa(defaultMobileUa)
    addJavascriptInterface(
        ElementPickerBridge(
            mainHandler = mainHandler,
            onPicked = { selector, preview, chainSize, depth ->
                viewModel.onElementPicked(selector, preview, chainSize, depth)
            },
            onJsBlockedEvent = {
                viewModel.incrementBlockedCount(tabId)
            },
            onVideosScanned = { json ->
                viewModel.updateDomVideos(tabId, json)
            },
            onMediaExtracted = { json ->
                viewModel.addExtractedMedia(tabId, json)
            },
            onYouTubePlayerJsonFound = { json ->
                viewModel.onYouTubePlayerJson(tabId, json)
            },
            onEmbedUrlsFound = { json ->
                viewModel.extractFromEmbeds(tabId, json, settings.userAgentString)
            },
            onDrmFound = { url ->
                viewModel.onDrmDetected(tabId, url)
            }
        ),
        "DownloadManBridge"
    )
    val documentStartMediaHooksInstalled = installDocumentStartHooks(this)

    val densityPx = ctx.resources.displayMetrics.density
    val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat().coerceAtLeast(8f)
    val ptrCommitThresholdPx = 92f * densityPx
    val hideTriggerPx = 80f * densityPx
    val showTriggerPx = 64f * densityPx
    var scrollAccumY = 0f
    var lastBarToggleMs = 0L
    var currentBarsHidden = false

    onRootScrollDelta = { curScrollY, dy, canScrollLongPage ->
        val now = SystemClock.elapsedRealtime()
        if (curScrollY <= 12) {
            scrollAccumY = 0f
            if (currentBarsHidden) {
                currentBarsHidden = false
                lastBarToggleMs = now
                onBarsHiddenChange(false)
            }
        } else if (canScrollLongPage) {
            if ((dy > 0 && scrollAccumY < 0f) || (dy < 0 && scrollAccumY > 0f)) {
                scrollAccumY = 0f
            }
            scrollAccumY += dy
            if (now - lastBarToggleMs >= 420L) {
                if (!currentBarsHidden && curScrollY > hideTriggerPx && scrollAccumY > hideTriggerPx) {
                    currentBarsHidden = true
                    scrollAccumY = 0f
                    lastBarToggleMs = now
                    onBarsHiddenChange(true)
                } else if (currentBarsHidden && scrollAccumY < -showTriggerPx) {
                    currentBarsHidden = false
                    scrollAccumY = 0f
                    lastBarToggleMs = now
                    onBarsHiddenChange(false)
                }
            }
        }
    }

    var touchStartX = 0f
    var touchStartY = 0f
    var pullOffsetPx = 0f
    var ptrHapticFired = false
    var ptrDomGateChecked = false
    setOnTouchListener { _, ev ->
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = ev.x
                touchStartY = ev.y
                pullOffsetPx = 0f
                ptrHapticFired = false
                ptrDomGateChecked = false
                topOverscrollConfirmed = false
                ptrStartedAtRootTop = scrollY <= 2 && !canScrollVertically(-1)
                ptrTouchLockedByDom = !ptrStartedAtRootTop
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - touchStartX)
                val dy = ev.y - touchStartY
                if (ptrStartedAtRootTop && !ptrDomGateChecked && dy > touchSlop && dy > dx * 1.2f) {
                    ptrDomGateChecked = true
                    evaluateJavascript(AdblockEngine.buildTouchScrollGateJs(touchStartX, touchStartY)) { res ->
                        if (res?.contains("LOCK") == true) {
                            ptrTouchLockedByDom = true
                            pullOffsetPx = 0f
                            onPullRefreshProgress(0f)
                        }
                    }
                }
                val isCleanDownwardPull = topOverscrollConfirmed &&
                    ptrStartedAtRootTop &&
                    !ptrTouchLockedByDom &&
                    !canScrollVertically(-1) &&
                    dy > touchSlop * 2f &&
                    dy > dx * 1.4f
                if (isCleanDownwardPull) {
                    pullOffsetPx = ((dy - touchSlop * 2f) * 0.55f).coerceIn(0f, ptrCommitThresholdPx * 1.4f)
                    onPullRefreshProgress(pullOffsetPx)
                    if (!ptrHapticFired && pullOffsetPx >= ptrCommitThresholdPx) {
                        ptrHapticFired = true
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                } else if (pullOffsetPx > 0f) {
                    pullOffsetPx = 0f
                    onPullRefreshProgress(0f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val shouldRefresh = ev.actionMasked == MotionEvent.ACTION_UP &&
                    pullOffsetPx >= ptrCommitThresholdPx &&
                    topOverscrollConfirmed &&
                    !ptrTouchLockedByDom
                pullOffsetPx = 0f
                ptrHapticFired = false
                topOverscrollConfirmed = false
                ptrStartedAtRootTop = false
                if (shouldRefresh) {
                    onPullRefreshTrigger(this)
                } else {
                    onPullRefreshProgress(0f)
                }
            }
        }
        false
    }

    isLongClickable = true
    setOnLongClickListener {
        val hit = hitTestResult
        when (hit.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE,
            WebView.HitTestResult.IMAGE_TYPE -> {
                val url = hit.extra
                if (!url.isNullOrBlank()) {
                    onContextMenuUrl(url)
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }
    webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url?.toString().orEmpty()
            if (url.isEmpty()) return null
            val refererUrl = request.requestHeaders?.entries
                ?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                ?.value
                .orEmpty()
            if (viewModel.shouldBlockRequest(tabId, url, request.isForMainFrame, refererUrl)) {
                return blockedWebResponse(url)
            }
            if (!request.isForMainFrame) {
                val navGen = viewModel.currentNavGeneration(tabId)
                viewModel.recordNetworkMedia(
                    tabId = tabId,
                    url = url,
                    requestHeaders = request.requestHeaders,
                    expectedGeneration = navGen
                )
            }
            return null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!view.isAttachedToWindow) return false
            val target = request.url?.toString().orEmpty()
            val scheme = request.url?.scheme?.lowercase()
            if (scheme == "http" || scheme == "https") {
                val live = getLiveSettings()
                val currentPageHost = AdblockEngine.extractHost(view.url.orEmpty())
                val inUserNavGrace = (view as? BrowserWebView)?.explicitNavGraceUntilMs
                    ?.let { it > SystemClock.elapsedRealtime() } == true
                val redirectBlocked = AdblockEngine.shouldBlockNavigationRedirect(
                    currentPageHost = currentPageHost,
                    targetUrl = target,
                    isMainFrame = request.isForMainFrame,
                    hasGesture = request.hasGesture() || inUserNavGrace,
                    isRedirect = request.isRedirect,
                    clickHijackBlocked = live.isClickHijackBlockedForHost(currentPageHost),
                    adblockEnabled = live.adblockEnabled,
                    pausedHosts = live.adblockPausedHosts,
                    customDomainRules = viewModel.currentCustomDomainRules()
                )
                if (redirectBlocked) {
                    viewModel.incrementBlockedCount(tabId)
                    return true
                }
                if (request.isForMainFrame) {
                    val upgraded = resolveHttpsUpgradeTarget(
                        url = target,
                        httpsOnly = live.browserHttpsOnly,
                        exceptionsHosts = live.httpsExceptionsHosts,
                        alreadyAttemptedForUrl = false
                    )
                    if (upgraded != null) {
                        onHttpsUpgradeRequested(upgraded, target)
                        viewModel.setTabHost(tabId, upgraded)
                        view.post { view.loadUrl(upgraded) }
                        return true
                    }
                    viewModel.setTabHost(tabId, target)
                    val targetHost = AdblockEngine.extractHost(target)
                    val uaChanged = if (targetHost.isNotEmpty() && targetHost != currentPageHost && !request.isRedirect) {
                        applyDesktopMode(
                            webView = view,
                            desktopUi = getIsDesktopUi(),
                            spoofDesktop = live.isSpoofDesktopForHost(targetHost),
                            mobileUserAgent = defaultMobileUa
                        )
                    } else {
                        false
                    }
                    if (uaChanged) {
                        view.stopLoading()
                        view.post { view.loadUrl(target) }
                        return true
                    }
                }
                // Let Chromium handle HTTP redirects, POSTs, and normal frame loads natively
                // instead of canceling and restarting with view.loadUrl(..., DNT).
                return false
            }
            return !(scheme == "about" || scheme == "data" || scheme == "blob")
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            super.doUpdateVisitedHistory(view, url, isReload)
            viewModel.onNavigationHistoryUpdated(tabId, url, isReload, view.canGoBack(), view.canGoForward())
            val live = getLiveSettings()
            val onStartOrSearch = DownloadUtils.isStartOrSearchPage(url, live.browserStartPage, live.browserSearchEngine)
            val host = AdblockEngine.extractHost(url)
            // Stage 1: dark mode + adblock/cosmetic rules (skip heavy adblock rules on homepage/search).
            injectBatchPageRules(
                webView = view,
                pageHost = host,
                cosmeticIndex = getLiveCosmeticIndex(),
                settings = live,
                isDesktopUi = getIsDesktopUi(),
                scripts = if (onStartOrSearch) emptyList() else getLiveScripts(),
                darkModeOnly = onStartOrSearch
            )
            if (onStartOrSearch) return
            // Stage 2: defer video detector scan so navigation stays responsive.
            val bView = view as? BrowserWebView
            bView?.clearScheduled()
            val stage2 = Runnable {
                if (view.url == url) {
                    view.evaluateJavascript(AdblockEngine.SCAN_DOM_VIDEOS_JS, null)
                    if (isReload && VideoExtractor.shouldAutoDeepExtract(url)) {
                        val ua = view.settings.userAgentString
                        bView?.scheduleDelayed(mainHandler, 350L) {
                            if (view.url == url) {
                                viewModel.triggerDeepExtraction(tabId, url, ua, force = true)
                            }
                        }
                    }
                }
            }
            if (bView != null) {
                bView.scheduleDelayed(mainHandler, 550L, stage2)
            } else {
                mainHandler.postDelayed(stage2, 550L)
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            (view as? BrowserWebView)?.clearScheduled()
            onDoubleBackReset()
            onPageError(null)
            val host = AdblockEngine.extractHost(url)
            val live = getLiveSettings()
            val onStartOrSearch = DownloadUtils.isStartOrSearchPage(url, live.browserStartPage, live.browserSearchEngine)
            if (!documentStartMediaHooksInstalled && !onStartOrSearch) {
                view.evaluateJavascript(AdblockEngine.TIMER_SKIPPER_DOC_START_JS, null)
                view.evaluateJavascript(AdblockEngine.FIRST_PARTY_AD_SCRIPTLET_JS, null)
            }
            injectBatchPageRules(
                webView = view,
                pageHost = host,
                cosmeticIndex = getLiveCosmeticIndex(),
                settings = live,
                isDesktopUi = getIsDesktopUi(),
                darkModeOnly = onStartOrSearch
            )
            viewModel.onPageStarted(tabId, url, view.canGoBack(), view.canGoForward())
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            val host = AdblockEngine.extractHost(url)
            val live = getLiveSettings()
            val onStartOrSearch = DownloadUtils.isStartOrSearchPage(url, live.browserStartPage, live.browserSearchEngine)
            injectBatchPageRules(
                webView = view,
                pageHost = host,
                cosmeticIndex = getLiveCosmeticIndex(),
                settings = live,
                isDesktopUi = getIsDesktopUi(),
                darkModeOnly = onStartOrSearch
            )
            if (view.alpha < 1f) {
                view.animate().alpha(1f).setDuration(80L).start()
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            val host = AdblockEngine.extractHost(url)
            val live = getLiveSettings()
            val onStartOrSearch = DownloadUtils.isStartOrSearchPage(url, live.browserStartPage, live.browserSearchEngine)
            // Stage 1: ensure adblock + dark mode + scripts are settled on real pages.
            injectBatchPageRules(
                webView = view,
                pageHost = host,
                cosmeticIndex = getLiveCosmeticIndex(),
                settings = live,
                isDesktopUi = getIsDesktopUi(),
                scripts = if (onStartOrSearch) emptyList() else getLiveScripts(),
                darkModeOnly = onStartOrSearch
            )
            if (view.alpha < 1f) view.alpha = 1f
            viewModel.onPageFinished(tabId, url, view.title, view.canGoBack(), view.canGoForward())
            val bView = view as? BrowserWebView
            val thumbTask = Runnable {
                if (view.isAttachedToWindow) {
                    captureWebViewThumbnail(view)?.let(onPageThumbnailReady)
                }
            }
            if (bView != null) {
                bView.scheduleDelayed(mainHandler, 250L, thumbTask)
            } else {
                mainHandler.postDelayed(thumbTask, 250L)
            }
            if (onStartOrSearch) return
            // Stage 2: lazily load video detector hooks, scan DOM videos, then deep-extract sequentially.
            val stage2VideoTask = Runnable {
                if (view.url == url) {
                    if (!documentStartMediaHooksInstalled) {
                        view.evaluateJavascript(AdblockEngine.INSTALL_MEDIA_SNIFFER_JS, null)
                    }
                    view.evaluateJavascript(AdblockEngine.SCAN_DOM_VIDEOS_JS, null)
                    if (VideoExtractor.shouldAutoDeepExtract(url)) {
                        val ua = view.settings.userAgentString
                        bView?.scheduleDelayed(mainHandler, 350L) {
                            if (view.url == url) {
                                viewModel.triggerDeepExtraction(tabId, url, ua)
                            }
                        }
                    }
                }
            }
            if (bView != null) {
                bView.scheduleDelayed(mainHandler, 550L, stage2VideoTask)
            } else {
                mainHandler.postDelayed(stage2VideoTask, 550L)
            }
        }

        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            error: SslError
        ) {
            handler.cancel()
            val failedUrl = error.url.orEmpty().ifBlank { view.url.orEmpty() }
            Log.w("WEBVIEW", "SSL error code=${error.primaryError} on $failedUrl")
            if (!onCheckHttpsUpgradeFailure(failedUrl)) {
                onPageError(ctx.getString(R.string.unsafe_site))
            }
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            if (!request.isForMainFrame) return
            val failedUrl = request.url?.toString().orEmpty()
            if (onCheckHttpsUpgradeFailure(failedUrl)) return
            val code = error.errorCode
            val desc = error.description?.toString().orEmpty()
            Log.w("WEBVIEW", "Main-frame error code=$code desc='$desc' url='$failedUrl'")
            val message = when (code) {
                ERROR_TIMEOUT, ERROR_CONNECT, ERROR_HOST_LOOKUP ->
                    ctx.getString(R.string.connection_timed_out)
                else -> desc.ifBlank { ctx.getString(R.string.connection_timed_out) }
            }
            onPageError(message)
        }

        override fun onRenderProcessGone(
            view: WebView,
            detail: android.webkit.RenderProcessGoneDetail
        ): Boolean {
            Log.e("WEBVIEW", "Render process gone didCrash=${detail.didCrash()} url='${view.url}'")
            onPageError(ctx.getString(R.string.connection_timed_out))
            runCatching {
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            return true
        }
    }
    webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            if (consoleMessage != null) {
                val msg = consoleMessage.message().orEmpty()
                val level = consoleMessage.messageLevel()
                val isMediaError = msg.contains("MEDIA_ERR", ignoreCase = true) ||
                    msg.contains("DECODER_ERROR", ignoreCase = true) ||
                    msg.contains("VideoPlayerError", ignoreCase = true) ||
                    (level == ConsoleMessage.MessageLevel.ERROR &&
                        (msg.contains("video", ignoreCase = true) ||
                            msg.contains("codec", ignoreCase = true) ||
                            msg.contains("m3u8", ignoreCase = true) ||
                            msg.contains("hls", ignoreCase = true)))
                if (isMediaError) {
                    val src = consoleMessage.sourceId().orEmpty().take(120)
                    Log.w("WEB_VIDEO", "${level?.name}: ${msg.take(260)} ($src)")
                }
            }
            return super.onConsoleMessage(consoleMessage)
        }

        override fun getDefaultVideoPoster(): Bitmap = DEFAULT_VIDEO_POSTER_BMP

        override fun onPermissionRequest(request: PermissionRequest?) {
            if (request == null) return
            onWebPermissionRequest(request)
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?
        ) {
            if (origin != null && callback != null) {
                onGeoPermissionRequest(origin, callback)
            } else {
                callback?.invoke(origin, false, false)
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view != null) {
                onShowCustomView(view, callback)
            } else {
                callback?.onCustomViewHidden()
            }
        }

        override fun onHideCustomView() {
            onHideCustomView()
        }

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            viewModel.onProgressChanged(tabId, newProgress, view.canGoBack(), view.canGoForward())
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            val live = getLiveSettings()
            val currentPageHost = AdblockEngine.extractHost(view.url.orEmpty())
            if (live.isPopupBlockedForHost(currentPageHost) || live.isClickHijackBlockedForHost(currentPageHost)) {
                viewModel.incrementBlockedCount(tabId)
                return false
            }
            val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
            return runCatching {
                val popup = WebView(view.context).apply {
                    settings.javaScriptEnabled = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            popupView: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            val target = request.url?.toString().orEmpty()
                            val lower = target.lowercase()
                            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                                val upgraded = resolveHttpsUpgradeTarget(
                                    url = target,
                                    httpsOnly = getLiveSettings().browserHttpsOnly,
                                    exceptionsHosts = getLiveSettings().httpsExceptionsHosts,
                                    alreadyAttemptedForUrl = false
                                ) ?: target
                                viewModel.openChildTabFrom(sourceTabId = tabId, url = upgraded)
                            }
                            popupView.post { runCatching { popupView.destroy() } }
                            return true
                        }

                        override fun onPageFinished(popupView: WebView, url: String?) {
                            popupView.post { runCatching { popupView.destroy() } }
                        }

                        override fun onReceivedError(
                            popupView: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError
                        ) {
                            popupView.post { runCatching { popupView.destroy() } }
                        }
                    }
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                true
            }.getOrDefault(false)
        }
    }
    setDownloadListener { url, userAgent, _, _, _ ->
        val lower = url.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            viewModel.onDownloadRequested(
                url = url,
                referer = this.url.orEmpty(),
                userAgent = userAgent.ifBlank { settings.userAgentString }
            )
        }
    }
}

private fun injectBatchPageRules(
    webView: WebView,
    pageHost: String,
    cosmeticIndex: AdblockEngine.IndexedCosmeticRules,
    settings: AppSettings,
    isDesktopUi: Boolean,
    scripts: List<BrowserScript> = emptyList(),
    darkModeOnly: Boolean = false
) {
    val darkScript = AdblockEngine.buildDarkModeScript(
        enable = settings.isDarkModeEnabledForHost(pageHost),
        style = settings.browserDarkModeStyle,
        brightness = settings.browserDarkModeBrightness,
        contrast = settings.browserDarkModeContrast,
        skipNativeDark = true
    )
    if (darkModeOnly) {
        val payloadKey = "dark|$pageHost|${darkScript.hashCode()}"
        if (webView.tag == payloadKey) return
        webView.tag = payloadKey
        webView.evaluateJavascript(darkScript, null)
        return
    }
    val cosmeticCss = AdblockEngine.buildCosmeticCssFromIndex(
        pageHost = pageHost,
        index = cosmeticIndex,
        adblockEnabled = settings.adblockEnabled,
        cosmeticEnabled = settings.cosmeticBlockingEnabled,
        aggressive = settings.isAggressiveEnabledForHost(pageHost),
        pausedHosts = settings.adblockPausedHosts,
        blockCookiePopups = settings.adblockBlockCookiePopups,
        blockAppPopups = settings.adblockBlockAppPopups
    )
    val cosmeticScript = AdblockEngine.buildCssInjectionScript(AdblockEngine.COSMETIC_STYLE_ID, cosmeticCss)
    val timerScript = AdblockEngine.buildTimerSkipperScript(settings.isTimerSkipperEnabledForHost(pageHost))
    val hijackScript = AdblockEngine.buildClickHijackScript(settings.isClickHijackBlockedForHost(pageHost))
    val desktopScript = AdblockEngine.buildDesktopSpoofScript(isDesktopUi || settings.isSpoofDesktopForHost(pageHost))
    val strictRefScript = AdblockEngine.buildStrictRefererScript(settings.isStrictRefererForHost(pageHost))
    val shieldsOn = settings.adblockEnabled &&
        !AdblockEngine.isSitePaused(pageHost, settings.adblockPausedHosts)
    val cookieBlockingOn = shieldsOn && settings.cosmeticBlockingEnabled && settings.adblockBlockCookiePopups
    val appBannerBlockingOn = shieldsOn && settings.cosmeticBlockingEnabled && settings.adblockBlockAppPopups
    val ytActive = shieldsOn && AdblockEngine.isYouTubeHost(pageHost)
    val ytScript = AdblockEngine.buildYouTubeAdblockScript(ytActive)
    val firstPartyAdScript = AdblockEngine.buildFirstPartyAdScript(shieldsOn)
    val userscript = if (scripts.isNotEmpty()) AdblockEngine.buildUserscriptsPayload(pageHost, scripts).orEmpty() else ""

    val combined = buildString(darkScript.length + cosmeticScript.length + timerScript.length + firstPartyAdScript.length + 1024) {
        append("window.__dmEarlyActive=").append(shieldsOn).append(";\n")
        append("window.__dmBlockCookies=").append(cookieBlockingOn).append(";\n")
        append("window.__dmBlockAppBanners=").append(appBannerBlockingOn).append(";\n")
        if (!cookieBlockingOn) {
            append("(function(){var e=document.getElementById('").append(AdblockEngine.COOKIE_STYLE_ID).append("');if(e&&e.parentNode)e.parentNode.removeChild(e);})();\n")
        }
        if (!appBannerBlockingOn) {
            append("(function(){var e=document.getElementById('").append(AdblockEngine.APP_BANNER_STYLE_ID).append("');if(e&&e.parentNode)e.parentNode.removeChild(e);})();\n")
        }
        append(darkScript).append('\n')
        append(cosmeticScript).append('\n')
        append(timerScript).append('\n')
        append(hijackScript).append('\n')
        append(desktopScript).append('\n')
        append(strictRefScript).append('\n')
        append(firstPartyAdScript).append('\n')
        append(ytScript)
        if (userscript.isNotEmpty()) {
            append('\n').append(userscript)
        }
    }
    val payloadKey = "$pageHost|${combined.hashCode()}"
    if (webView.tag == payloadKey) return
    webView.tag = payloadKey
    webView.evaluateJavascript(combined, null)
}

private fun injectYouTubeAdblock(
    webView: WebView,
    pageHost: String,
    settings: AppSettings
) {
    val active = settings.adblockEnabled &&
        !AdblockEngine.isSitePaused(pageHost, settings.adblockPausedHosts) &&
        AdblockEngine.isYouTubeHost(pageHost)
    webView.evaluateJavascript(AdblockEngine.buildYouTubeAdblockScript(active), null)
}


@SuppressLint("SetJavaScriptEnabled")
private fun configureWebViewSettings(webView: WebView, settings: AppSettings) {
    webView.settings.apply {
        allowFileAccess = false
        allowContentAccess = false
        layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        mixedContentMode = if (settings.browserHttpsOnly) {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        } else {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        domStorageEnabled = true
        loadsImagesAutomatically = true
        mediaPlaybackRequiresUserGesture = false
        // Only the visible pooled WebView is rendered. Pre-rasterizing every
        // tab keeps large GPU/CPU buffers alive and is expensive on media pages.
        offscreenPreRaster = false
        userAgentString = userAgentString.replace("; wv", "")
    }
    applyDynamicSettings(webView, settings, pageHost = "")
}

@SuppressLint("SetJavaScriptEnabled")
private fun applyDynamicSettings(webView: WebView, settings: AppSettings, pageHost: String) {
    val allowPopups = !settings.isPopupBlockedForHost(pageHost) && !settings.isClickHijackBlockedForHost(pageHost)
    webView.settings.apply {
        javaScriptEnabled = settings.browserJavaScript
        setSupportMultipleWindows(allowPopups)
        javaScriptCanOpenWindowsAutomatically = allowPopups
        textZoom = settings.textZoomForHost(pageHost)
        mixedContentMode = if (settings.browserHttpsOnly) {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        } else {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        // Custom CSS dark-mode injection handles dark styling without WebView algorithmic double-darkening.
        isAlgorithmicDarkeningAllowed = false
        cacheMode = if (settings.browserEnableCaching) {
            WebSettings.LOAD_DEFAULT
        } else {
            WebSettings.LOAD_NO_CACHE
        }
    }
    val cookieMgr = CookieManager.getInstance()
    cookieMgr.setAcceptCookie(settings.browserCookies)
    val allowThirdParty = settings.browserCookies && !settings.isThirdPartyCookiesBlockedForHost(pageHost)
    cookieMgr.setAcceptThirdPartyCookies(webView, allowThirdParty)
}

private fun applyDesktopMode(
    webView: WebView,
    desktopUi: Boolean,
    spoofDesktop: Boolean,
    mobileUserAgent: String
): Boolean {
    val sendDesktopUa = desktopUi || spoofDesktop
    var uaChanged = false
    webView.settings.apply {
        val desiredUa = if (sendDesktopUa) {
            desktopUserAgentFor(mobileUserAgent.ifBlank { userAgentString })
        } else {
            mobileUserAgent.ifBlank { userAgentString.replace("X11; Linux x86_64", "Linux; Android 13; Mobile") }
        }
        if (userAgentString != desiredUa) {
            userAgentString = desiredUa
            uaChanged = true
        }
        if (useWideViewPort != desktopUi) {
            useWideViewPort = desktopUi
        }
        if (loadWithOverviewMode != desktopUi) {
            loadWithOverviewMode = desktopUi
        }
    }
    return uaChanged
}
