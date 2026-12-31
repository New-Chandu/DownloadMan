package com.chandyou.downloadman

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.chandyou.downloadman.core.crash.CrashLogger
import com.chandyou.downloadman.core.security.PinSecurityHelper
import com.chandyou.downloadman.service.VideoPlaybackManager
import com.chandyou.downloadman.service.VideoPlaybackService
import com.chandyou.downloadman.ui.browser.ActivePlaybackMiniBar
import com.chandyou.downloadman.ui.browser.BrowserScreen
import com.chandyou.downloadman.ui.browser.BrowserViewModel
import com.chandyou.downloadman.ui.browser.VideoPipController
import com.chandyou.downloadman.ui.main.DownloadsViewModel
import com.chandyou.downloadman.ui.main.MainDownloadsScreen
import com.chandyou.downloadman.ui.navigation.AppNavTokens
import com.chandyou.downloadman.ui.navigation.AppScreen
import com.chandyou.downloadman.ui.navigation.NavParallaxUnderlay
import com.chandyou.downloadman.ui.navigation.NavSlideOverlay
import com.chandyou.downloadman.ui.onboarding.StackedSheetOnboardingScreen
import com.chandyou.downloadman.ui.security.AppLockGateOverlay
import com.chandyou.downloadman.ui.settings.SettingsScreen
import com.chandyou.downloadman.ui.theme.DownloadManTheme

class MainActivity : ComponentActivity() {
    private var pendingExternalUrl by mutableStateOf<String?>(null)
    private var pendingBrowserUrl by mutableStateOf<String?>(null)
    private var openAddDownloadTrigger by mutableIntStateOf(0)
    private var openBrowserTrigger by mutableIntStateOf(0)
    private var settingsReturnScreen by mutableStateOf(AppScreen.DOWNLOADS)
    private var isInPipMode by mutableStateOf(false)
    private var isAppUnlocked by mutableStateOf(false)
    private var lockVerified by mutableStateOf(false)
    private var lockReverseEntry by mutableStateOf(false)
    private var lockGateNonce by mutableIntStateOf(0)
    private var lastStoppedAtMs: Long = 0L
    private var pendingSplashView by mutableStateOf<android.window.SplashScreenView?>(null)
    private var coldStartOnboardingActive by mutableStateOf(false)
    @Volatile
    private var currentScreenLabel: String = "DOWNLOADS"

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialApp = application as DownloadManApp
        val needsOnboarding = !initialApp.settingsStore.settings.value.onboardingCompleted
        coldStartOnboardingActive = needsOnboarding
        isAppUnlocked = !initialApp.settingsStore.settings.value.biometricAppLock
        lockVerified = isAppUnlocked
        lockReverseEntry = false
        if (needsOnboarding) {
            splashScreen.setOnExitAnimationListener { splashView ->
                pendingSplashView = splashView
            }
        }
        handleIncomingIntent(intent)
        enableEdgeToEdge()
        setContent {
            val app = application as DownloadManApp
            val settings by app.settingsStore.settings.collectAsState()
            var currentScreen by rememberSaveable {
                mutableStateOf(if (openBrowserTrigger > 0) AppScreen.BROWSER else AppScreen.DOWNLOADS)
            }
            var hasEnteredBrowser by rememberSaveable { mutableStateOf(openBrowserTrigger > 0) }
            LaunchedEffect(openBrowserTrigger) {
                if (openBrowserTrigger > 0) {
                    hasEnteredBrowser = true
                    currentScreen = AppScreen.BROWSER
                }
            }
            LaunchedEffect(openAddDownloadTrigger, pendingExternalUrl) {
                if (openAddDownloadTrigger > 0 || !pendingExternalUrl.isNullOrBlank()) {
                    currentScreen = AppScreen.DOWNLOADS
                }
            }
            LaunchedEffect(currentScreen) {
                if (currentScreen == AppScreen.BROWSER) {
                    hasEnteredBrowser = true
                }
            }

            val isLockGateVisible = settings.biometricAppLock && !isAppUnlocked && !isInPipMode
            var lockUnlockProgress by remember {
                mutableFloatStateOf(if (isLockGateVisible) 0f else 1f)
            }
            LaunchedEffect(isLockGateVisible) {
                if (!isLockGateVisible) {
                    lockUnlockProgress = 1f
                    lockVerified = true
                    lockReverseEntry = false
                } else if (!lockReverseEntry && !lockVerified) {
                    lockUnlockProgress = 0f
                }
            }
            LaunchedEffect(isLockGateVisible) {
                if (isLockGateVisible) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val loadedCrash by produceState<String?>(initialValue = null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    CrashLogger.getPendingCrashReport(this@MainActivity)
                }
            }
            var crashDismissed by remember { mutableStateOf(false) }
            var showOnboarding by rememberSaveable { mutableStateOf(!initialApp.settingsStore.settings.value.onboardingCompleted) }
            var notificationPrompted by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(showOnboarding, isLockGateVisible, currentScreen) {
                if (!notificationPrompted && !showOnboarding && !isLockGateVisible && currentScreen == AppScreen.DOWNLOADS) {
                    notificationPrompted = true
                    requestNotificationsIfNeeded()
                }
            }
            val crashReport = if (crashDismissed) null else loadedCrash
            val powerManager = remember { getSystemService(PowerManager::class.java) }
            val ignoringBatteryOpt by produceState(initialValue = true, settings.askDisableBatteryOptimization) {
                value = if (!settings.askDisableBatteryOptimization) {
                    true
                } else {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        powerManager?.isIgnoringBatteryOptimizations(packageName) != false
                    }
                }
            }
            val needsBatteryOptPrompt = settings.askDisableBatteryOptimization && !ignoringBatteryOpt
            var showBatteryDialog by remember(needsBatteryOptPrompt) { mutableStateOf(needsBatteryOptPrompt) }

            DownloadManTheme(
                themeMode = settings.themeMode,
                browserForceDarkMode = settings.browserForceDarkMode
            ) {
                val rootBg = MaterialTheme.colorScheme.background
                val uiScope = rememberCoroutineScope()
                var settingsDismissedByBack by remember { mutableStateOf(false) }
                var browserDismissedByBack by remember { mutableStateOf(false) }
                val browserPresence by animateFloatAsState(
                    targetValue = if (currentScreen == AppScreen.BROWSER ||
                        (currentScreen == AppScreen.SETTINGS && settingsReturnScreen == AppScreen.BROWSER)
                    ) 1f else 0f,
                    animationSpec = if (browserDismissedByBack && currentScreen != AppScreen.BROWSER) {
                        snap()
                    } else {
                        tween(durationMillis = AppNavTokens.EnterDurationMs, easing = AppNavTokens.DecelEasing)
                    },
                    label = "browserPresence"
                )
                val settingsPresence by animateFloatAsState(
                    targetValue = if (currentScreen == AppScreen.SETTINGS) 1f else 0f,
                    animationSpec = if (settingsDismissedByBack && currentScreen != AppScreen.SETTINGS) {
                        snap()
                    } else {
                        tween(durationMillis = AppNavTokens.EnterDurationMs, easing = AppNavTokens.DecelEasing)
                    },
                    label = "settingsPresence"
                )
                val settingsBackAnim = remember { Animatable(0f) }
                var browserBackProgress by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(currentScreen) {
                    currentScreenLabel = currentScreen.name
                    if (currentScreen == AppScreen.SETTINGS) {
                        settingsDismissedByBack = false
                        settingsBackAnim.snapTo(0f)
                    }
                    if (currentScreen == AppScreen.BROWSER) {
                        browserDismissedByBack = false
                        browserBackProgress = 0f
                    }
                }

                val mainShiftProvider: () -> Float = {
                    maxOf(
                        browserPresence * (1f - browserBackProgress),
                        settingsPresence * (1f - settingsBackAnim.value)
                    ).coerceIn(0f, 1f)
                }
                val browserBehindSettingsProvider: () -> Float = {
                    if (settingsReturnScreen == AppScreen.BROWSER) {
                        (settingsPresence * (1f - settingsBackAnim.value)).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                }

                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    // App content stays hidden (alpha 0) until PIN/biometric is verified; then fades & scales 0.96 -> 1.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(rootBg)
                            .graphicsLayer {
                                if (isLockGateVisible) {
                                    val reveal = if (lockVerified || lockReverseEntry) {
                                        lockUnlockProgress.coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    alpha = reveal
                                    val s = 0.96f + 0.04f * reveal
                                    scaleX = s
                                    scaleY = s
                                } else {
                                    alpha = 1f
                                    scaleX = 1f
                                    scaleY = 1f
                                }
                            }
                    ) {
                    // Bottom layer: Main screen stays rendered underneath so predictive back reveals it live.
                    if (!isInPipMode && !coldStartOnboardingActive) {
                        NavParallaxUnderlay(shiftProvider = mainShiftProvider) {
                            Surface(modifier = Modifier.fillMaxSize()) {
                                val downloadsViewModel: DownloadsViewModel = viewModel()
                                MainDownloadsScreen(
                                    viewModel = downloadsViewModel,
                                    pendingExternalUrl = pendingExternalUrl,
                                    openAddDownloadTrigger = openAddDownloadTrigger,
                                    hideBrowserIcon = settings.browserHideMenuIcon,
                                    browserDisabledPromptCount = settings.browserDisabledPromptCount,
                                    pasteLinkAutoPaste = settings.pasteLinkAutoPaste,
                                    showThumbnails = settings.downloadShowThumbnails,
                                    gridView = settings.downloadGridView,
                                    onExternalUrlConsumed = { pendingExternalUrl = null },
                                    onAddDownloadTriggerConsumed = { openAddDownloadTrigger = 0 },
                                    onOpenBrowser = {
                                        browserDismissedByBack = false
                                        browserBackProgress = 0f
                                        hasEnteredBrowser = true
                                        currentScreen = AppScreen.BROWSER
                                    },
                                    onEnableBrowserFromPrompt = {
                                        app.settingsStore.update {
                                            it.copy(
                                                browserHideMenuIcon = false,
                                                browserDisabledPromptCount = 0
                                            )
                                        }
                                        browserDismissedByBack = false
                                        browserBackProgress = 0f
                                        hasEnteredBrowser = true
                                        currentScreen = AppScreen.BROWSER
                                    },
                                    onBrowserDisabledPromptShown = {
                                        app.settingsStore.update {
                                            it.copy(
                                                browserDisabledPromptCount = (it.browserDisabledPromptCount + 1).coerceAtMost(2)
                                            )
                                        }
                                    },
                                    onOpenSettings = {
                                        settingsDismissedByBack = false
                                        uiScope.launch { settingsBackAnim.snapTo(0f) }
                                        settingsReturnScreen = AppScreen.DOWNLOADS
                                        currentScreen = AppScreen.SETTINGS
                                    },
                                    onShutdown = { finish() }
                                )
                            }
                        }
                    }

                    // Middle layer: Browser slides in right-to-left over Main screen.
                    if (hasEnteredBrowser) {
                        val browserVmOwner = remember {
                            object : ViewModelStoreOwner {
                                override val viewModelStore = ViewModelStore()
                            }
                        }
                        val browserViewModel = remember(browserVmOwner) {
                            ViewModelProvider(
                                browserVmOwner,
                                ViewModelProvider.AndroidViewModelFactory.getInstance(application)
                            )[BrowserViewModel::class.java]
                        }
                        DisposableEffect(browserVmOwner) {
                            onDispose { browserVmOwner.viewModelStore.clear() }
                        }
                        val pipSupported = remember { VideoPipController.isSupported(this@MainActivity) }
                        NavParallaxUnderlay(shiftProvider = browserBehindSettingsProvider) {
                            BrowserScreen(
                                viewModel = browserViewModel,
                                isVisible = currentScreen == AppScreen.BROWSER,
                                revealFraction = browserPresence,
                                isInPipMode = isInPipMode,
                                pipSupported = pipSupported,
                                onRequestPip = { VideoPipController.enter(this@MainActivity) },
                                initialUrl = pendingBrowserUrl,
                                onInitialUrlConsumed = { pendingBrowserUrl = null },
                                onOpenSettings = {
                                    settingsDismissedByBack = false
                                    uiScope.launch { settingsBackAnim.snapTo(0f) }
                                    settingsReturnScreen = AppScreen.BROWSER
                                    currentScreen = AppScreen.SETTINGS
                                },
                                onBackProgressChange = { progress -> browserBackProgress = progress },
                                onBackToDownloads = {
                                    browserDismissedByBack = false
                                    browserBackProgress = 0f
                                    currentScreen = AppScreen.DOWNLOADS
                                },
                                onBackToDownloadsFromBack = {
                                    browserDismissedByBack = true
                                    currentScreen = AppScreen.DOWNLOADS
                                },
                                onFullCloseBrowser = {
                                    browserDismissedByBack = false
                                    browserBackProgress = 0f
                                    hasEnteredBrowser = false
                                    currentScreen = AppScreen.DOWNLOADS
                                }
                            )
                        }
                    }

                    // Top layer: Settings slides in right-to-left and reveals the screen underneath on predictive back.
                    NavSlideOverlay(
                        visible = currentScreen == AppScreen.SETTINGS && !isInPipMode,
                        dismissedByBack = settingsDismissedByBack
                    ) {
                        PredictiveBackHandler(enabled = currentScreen == AppScreen.SETTINGS) { progress ->
                            try {
                                progress.collect { backEvent ->
                                    settingsBackAnim.snapTo(backEvent.progress.coerceIn(0f, 1f))
                                }
                                val remaining = (1f - settingsBackAnim.value).coerceIn(0f, 1f)
                                settingsBackAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = (remaining * 180f).toInt().coerceIn(70, 180),
                                        easing = FastOutSlowInEasing
                                    )
                                )
                                settingsDismissedByBack = true
                                currentScreen = settingsReturnScreen
                            } catch (_: CancellationException) {
                                uiScope.launch {
                                    settingsBackAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                                    )
                                    settingsBackAnim.snapTo(0f)
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = settingsBackAnim.value
                                    translationX = if (p > 0.001f) size.width * p else 0f
                                }
                        ) {
                            SettingsScreen(
                                onBack = {
                                    settingsDismissedByBack = false
                                    uiScope.launch { settingsBackAnim.snapTo(0f) }
                                    currentScreen = settingsReturnScreen
                                },
                                onShowOnboarding = { showOnboarding = true }
                            )
                        }
                    }
                    ScopedPlaybackMiniBar(
                        showAllowed = currentScreen != AppScreen.BROWSER && !isInPipMode,
                        onOpen = {
                            hasEnteredBrowser = true
                            currentScreen = AppScreen.BROWSER
                            VideoPlaybackManager.showPlayerUi()
                        },
                        onStop = VideoPlaybackManager::stopAndRelease,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 16.dp, end = 16.dp, bottom = 86.dp)
                    )
                    }
                }

                if (!showOnboarding && !isLockGateVisible) {
                    crashReport?.let { report ->
                        CrashReportDialog(
                        report = report,
                        onCopy = {
                            val cb = getSystemService(ClipboardManager::class.java)
                            cb?.setPrimaryClip(ClipData.newPlainText("Crash report", report))
                            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
                        },
                        onShare = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            startActivity(Intent.createChooser(shareIntent, getString(R.string.crash_report_title)))
                        },
                        onDismiss = {
                            CrashLogger.clearPendingCrashReport(this)
                            crashDismissed = true
                        }
                    )
                    }
                }

                if (!showOnboarding && !isLockGateVisible && crashReport == null && showBatteryDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showBatteryDialog = false
                            app.settingsStore.update { it.copy(askDisableBatteryOptimization = false) }
                        },
                        title = { Text(stringResource(R.string.battery_optimization)) },
                        text = { Text(stringResource(R.string.disable_battery_optimization_summary)) },
                        confirmButton = {
                            TextButton(onClick = {
                                showBatteryDialog = false
                                app.settingsStore.update { it.copy(askDisableBatteryOptimization = false) }
                                val settingsIntent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null)
                                )
                                runCatching { startActivity(settingsIntent) }
                            }) {
                                Text(stringResource(R.string.disable))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showBatteryDialog = false
                                app.settingsStore.update { it.copy(askDisableBatteryOptimization = false) }
                            }) {
                                Text(stringResource(R.string.no))
                            }
                        }
                    )
                }

                if (showOnboarding && !isInPipMode && !(settings.biometricAppLock && !isAppUnlocked)) {
                    StackedSheetOnboardingScreen(
                        isColdStartSplash = coldStartOnboardingActive,
                        onSheetsCovered = {
                            if (coldStartOnboardingActive) {
                                pendingSplashView?.let { sv ->
                                    runCatching { sv.remove() }
                                }
                                pendingSplashView = null
                                coldStartOnboardingActive = false
                            }
                        },
                        onFinished = {
                            pendingSplashView?.let { sv ->
                                runCatching { sv.remove() }
                            }
                            pendingSplashView = null
                            coldStartOnboardingActive = false
                            showOnboarding = false
                            if (!settings.onboardingCompleted) {
                                app.settingsStore.update { it.copy(onboardingCompleted = true) }
                            }
                        }
                    )
                }

                if (settings.biometricAppLock && !isAppUnlocked && !isInPipMode) {
                    AppLockGateOverlay(
                        settings = settings,
                        unlockNonce = lockGateNonce,
                        shrinkToDock = currentScreen == AppScreen.DOWNLOADS && !showOnboarding,
                        playReverseEntry = lockReverseEntry,
                        onUnlockProgressChanged = { p -> lockUnlockProgress = p },
                        onVerified = { lockVerified = true },
                        onUnlocked = {
                            lockVerified = true
                            lockReverseEntry = false
                            lockUnlockProgress = 1f
                            isAppUnlocked = true
                            lastStoppedAtMs = 0L
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val app = application as DownloadManApp
        val s = app.settingsStore.settings.value
        if (PinSecurityHelper.shouldRelockAfterStop(
                lockEnabled = s.biometricAppLock,
                lastStoppedAtMs = lastStoppedAtMs,
                nowMs = SystemClock.elapsedRealtime(),
                timeoutMs = s.appLockTimeoutMs,
                isInPipMode = isInPipMode
            )
        ) {
            lockReverseEntry = true
            lockVerified = false
            isAppUnlocked = false
            lockGateNonce++
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            lastStoppedAtMs = SystemClock.elapsedRealtime()
            VideoPipController.disableAutoEnter(this)
        }
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            VideoPlaybackManager.stopAndRelease()
        }
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (VideoPipController.shouldEnterOnUserLeave(VideoPlaybackManager.state.value)) {
            VideoPipController.enter(this)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        VideoPipController.handleModeChanged(this, isInPictureInPictureMode)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(VideoPlaybackService.EXTRA_OPEN_VIDEO_PLAYER, false)) {
            openBrowserTrigger++
            VideoPlaybackManager.showPlayerUi()
            return
        }
        val componentName = intent.component?.className.orEmpty()
        if (componentName.endsWith(".BrowserIconAlias")) {
            openBrowserTrigger++
            return
        }
        if (componentName.endsWith(".BrowserAlias") && intent.action == Intent.ACTION_VIEW) {
            val raw = intent.dataString
            if (raw != null && (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true))) {
                pendingBrowserUrl = raw
                openBrowserTrigger++
            }
            return
        }
        when (intent.action) {
            ACTION_SHORTCUT_ADD_DOWNLOAD -> openAddDownloadTrigger++
            ACTION_SHORTCUT_OPEN_BROWSER -> openBrowserTrigger++
            Intent.ACTION_VIEW -> intent.dataString?.let { pendingExternalUrl = it }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { pendingExternalUrl = it }
        }
    }

    private fun requestNotificationsIfNeeded() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        private const val ACTION_SHORTCUT_ADD_DOWNLOAD = "com.chandyou.downloadman.action.SHORTCUT_ADD_DOWNLOAD"
        private const val ACTION_SHORTCUT_OPEN_BROWSER = "com.chandyou.downloadman.action.SHORTCUT_OPEN_BROWSER"
    }
}

@Composable
private fun ScopedPlaybackMiniBar(
    showAllowed: Boolean,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playbackState by VideoPlaybackManager.state.collectAsState()
    AnimatedVisibility(
        visible = showAllowed &&
            playbackState.item != null &&
            !playbackState.isUiVisible &&
            !playbackState.isInlineVisible,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(140)),
        modifier = modifier
    ) {
        ActivePlaybackMiniBar(
            state = playbackState,
            onOpen = onOpen,
            onStop = onStop
        )
    }
}

@Composable
private fun CrashReportDialog(
    report: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.crash_report_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectionContainer {
                    Text(
                        text = report,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onCopy) {
                        Text(stringResource(R.string.copy))
                    }
                    TextButton(onClick = onShare) {
                        Text(stringResource(R.string.share_file))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dismiss))
            }
        }
    )
}
