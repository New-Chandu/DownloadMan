package com.chandyou.downloadman.ui.settings

import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockEngine
import com.chandyou.downloadman.core.browser.AdblockListSyncer
import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.AdblockSource
import com.chandyou.downloadman.core.security.BiometricLockHelper
import com.chandyou.downloadman.core.security.PinSecurityHelper
import com.chandyou.downloadman.core.settings.AppLockMethod
import com.chandyou.downloadman.core.settings.AppPinSource
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.ThemeMode
import com.chandyou.downloadman.ui.components.ModernSectionCard
import com.chandyou.downloadman.ui.components.ModernSwitch
import com.chandyou.downloadman.ui.components.appleRubberBandOverscroll
import com.chandyou.downloadman.ui.security.PinSetupDialog
import com.chandyou.downloadman.ui.theme.BrandFontFamily
import com.chandyou.downloadman.ui.theme.DisplayFontFamily
import com.chandyou.downloadman.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsCategory {
    APPEARANCE, DOWNLOADING_BEHAVIOR, DOWNLOADING_LIMITS, STORAGE, BROWSER, ADBLOCK, PRIVACY_SECURITY, ABOUT
}

private fun parentOf(category: SettingsCategory?): SettingsCategory? = null

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    embeddedInPager: Boolean = false,
    clearCategoryTrigger: Int = 0,
    onSubcategoryChange: (Boolean) -> Unit = {},
    onCategoryTitleChange: (String?) -> Unit = {},
    onShowOnboarding: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as DownloadManApp
    val settings by app.settingsStore.settings.collectAsState()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var showSpeedLimitDialog by remember { mutableStateOf(false) }
    var showStartPageDialog by remember { mutableStateOf(false) }
    var showAdblockRulesDialog by remember { mutableStateOf(false) }
    var showAdblockSourcesDialog by remember { mutableStateOf(false) }
    var showBrowserScriptsDialog by remember { mutableStateOf(false) }
    var privacyPickerDialog by remember { mutableStateOf<String?>(null) }
    val adblockRuleCount by if (activeCategory == SettingsCategory.ADBLOCK || showAdblockRulesDialog) {
        app.repository.observeAdblockRuleCount().collectAsState(initial = 0)
    } else {
        remember { mutableStateOf(0) }
    }
    val adblockSources by if (activeCategory == SettingsCategory.ADBLOCK || showAdblockSourcesDialog) {
        app.repository.observeAdblockSources().collectAsState(initial = emptyList())
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val browserScripts by if (activeCategory == SettingsCategory.ADBLOCK || showBrowserScriptsDialog) {
        app.repository.observeBrowserScripts().collectAsState(initial = emptyList())
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val storage = app.fileStorage
    val scope = rememberCoroutineScope()

    val notifyConstraintChange: () -> Unit = {
        app.engine.pauseActiveForConstraints()
        scope.launch {
            app.pauseActiveForNetworkConstraints()
            app.engine.rescheduleWaitingDownloads()
        }
    }
    var numericDialogKind by remember { mutableStateOf<String?>(null) }
    var pendingSecurityAuth by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pinSetupLength by remember { mutableStateOf<Int?>(null) }
    var pendingPinSetupCommit by remember { mutableStateOf<((String) -> Unit)?>(null) }

    val screenTitleRes = when (activeCategory) {
        SettingsCategory.APPEARANCE -> R.string.settings_appearance
        SettingsCategory.DOWNLOADING_BEHAVIOR -> R.string.settings_behavior
        SettingsCategory.DOWNLOADING_LIMITS -> R.string.settings_limits
        SettingsCategory.STORAGE -> R.string.settings_storage
        SettingsCategory.BROWSER -> R.string.settings_browser
        SettingsCategory.ADBLOCK -> R.string.settings_adblock
        SettingsCategory.PRIVACY_SECURITY -> R.string.settings_privacy_security
        SettingsCategory.ABOUT -> R.string.about
        null -> R.string.settings
    }
    val resolvedTitle = stringResource(screenTitleRes)

    val subBackAnim = remember { Animatable(0f) }
    var subDismissedByBack by remember { mutableStateOf(false) }
    var lastSubCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    if (activeCategory != null) {
        lastSubCategory = activeCategory
    }
    val fastDecelEasing = remember { CubicBezierEasing(0.2f, 0f, 0f, 1f) }
    val subReveal by animateFloatAsState(
        targetValue = if (activeCategory != null) 1f else 0f,
        animationSpec = if (subDismissedByBack && activeCategory == null) {
            snap()
        } else {
            tween(durationMillis = 200, easing = fastDecelEasing)
        },
        label = "settingsSubReveal"
    )
    val subShiftProvider: () -> Float = { (subReveal * (1f - subBackAnim.value)).coerceIn(0f, 1f) }

    PredictiveBackHandler(enabled = !isLandscape && activeCategory != null) { progress ->
        try {
            progress.collect { backEvent ->
                subBackAnim.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            val remaining = (1f - subBackAnim.value).coerceIn(0f, 1f)
            subBackAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (remaining * 160f).toInt().coerceIn(60, 160),
                    easing = FastOutSlowInEasing
                )
            )
            subDismissedByBack = true
            activeCategory = parentOf(activeCategory)
        } catch (_: CancellationException) {
            scope.launch {
                subBackAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                )
                subBackAnim.snapTo(0f)
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(clearCategoryTrigger) {
        if (clearCategoryTrigger > 0) {
            subDismissedByBack = false
            subBackAnim.snapTo(0f)
            activeCategory = parentOf(activeCategory)
        }
    }
    androidx.compose.runtime.LaunchedEffect(isLandscape) {
        if (isLandscape && activeCategory == null) {
            activeCategory = SettingsCategory.DOWNLOADING_BEHAVIOR
        }
    }
    androidx.compose.runtime.LaunchedEffect(activeCategory, resolvedTitle) {
        if (activeCategory != null) {
            subDismissedByBack = false
            subBackAnim.snapTo(0f)
        }
        onSubcategoryChange(activeCategory != null)
        onCategoryTitleChange(if (activeCategory != null) resolvedTitle else null)
    }

    var pendingHighThreads by remember { mutableStateOf<Int?>(null) }
    val dirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            storage.takePersistableTreePermission(uri)
            app.settingsStore.update { it.copy(defaultSaveDir = uri.toString()) }
        }
    }
    val moveDirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            storage.takePersistableTreePermission(uri)
            app.settingsStore.update { it.copy(moveAfterDownloadDir = uri.toString()) }
        }
    }

    val currentDirPath = settings.defaultSaveDir.ifBlank { storage.getDefaultDownloadDirUri() }
    val moveDirPath = settings.moveAfterDownloadDir.ifBlank { storage.getDefaultDownloadDirUri() }
    val currentDirName by androidx.compose.runtime.produceState(
        initialValue = currentDirPath.substringAfterLast('/'),
        key1 = currentDirPath,
        key2 = activeCategory
    ) {
        if (activeCategory == SettingsCategory.STORAGE) {
            value = withContext(Dispatchers.IO) { storage.getDirDisplayName(currentDirPath) }
        }
    }
    val moveDirName by androidx.compose.runtime.produceState(
        initialValue = moveDirPath.substringAfterLast('/'),
        key1 = moveDirPath,
        key2 = activeCategory
    ) {
        if (activeCategory == SettingsCategory.STORAGE) {
            value = withContext(Dispatchers.IO) { storage.getDirDisplayName(moveDirPath) }
        }
    }

    val rootCategoryContent: @Composable (Modifier) -> Unit = { rootModifier ->
        Column(
            modifier = rootModifier
                .fillMaxSize()
                .appleRubberBandOverscroll()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = if (embeddedInPager) 100.dp else 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ModernSectionCard {
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_sliders_two,
                    title = stringResource(R.string.settings_behavior),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.DOWNLOADING_BEHAVIOR,
                    onClick = { activeCategory = SettingsCategory.DOWNLOADING_BEHAVIOR }
                )
                SettingsHairlineDivider()
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_download,
                    title = stringResource(R.string.settings_limits),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.DOWNLOADING_LIMITS,
                    onClick = { activeCategory = SettingsCategory.DOWNLOADING_LIMITS }
                )
                SettingsHairlineDivider()
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_settings_storage,
                    title = stringResource(R.string.settings_storage),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.STORAGE,
                    onClick = { activeCategory = SettingsCategory.STORAGE }
                )
            }

            ModernSectionCard {
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_settings_browsing,
                    title = stringResource(R.string.settings_browser),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.BROWSER,
                    onClick = { activeCategory = SettingsCategory.BROWSER }
                )
                SettingsHairlineDivider()
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_settings_adblock,
                    title = stringResource(R.string.settings_adblock),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.ADBLOCK,
                    onClick = { activeCategory = SettingsCategory.ADBLOCK }
                )
            }

            ModernSectionCard {
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_settings_appearance,
                    title = stringResource(R.string.settings_appearance),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.APPEARANCE,
                    onClick = { activeCategory = SettingsCategory.APPEARANCE }
                )
                SettingsHairlineDivider()
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_settings_privacy,
                    title = stringResource(R.string.settings_privacy_security),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.PRIVACY_SECURITY,
                    onClick = { activeCategory = SettingsCategory.PRIVACY_SECURITY }
                )
            }

            ModernSectionCard {
                SettingsCategoryItem(
                    iconRes = R.drawable.ic_error,
                    title = stringResource(R.string.about),
                    showChevron = false,
                    selected = isLandscape && activeCategory == SettingsCategory.ABOUT,
                    onClick = { activeCategory = SettingsCategory.ABOUT }
                )
            }
        }
    }

    val subCategoryContent: @Composable (SettingsCategory, Modifier) -> Unit = { currentCat, subModifier ->
        Column(
            modifier = subModifier.fillMaxWidth()
        ) {
            when (currentCat) {

                SettingsCategory.APPEARANCE -> {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        ModernSegmentedSelector(
                            options = ThemeMode.entries.map { it to stringResource(themeLabelRes(it)) },
                            selected = settings.themeMode,
                            onSelect = { mode ->
                                app.settingsStore.update {
                                    it.copy(
                                        themeMode = mode,
                                        browserForceDarkMode = if (mode == ThemeMode.DARK) true else it.browserForceDarkMode
                                    )
                                }
                            }
                        )
                    }
                    SettingsHairlineDivider()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.downloads_layout),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ModernSegmentedSelector(
                            options = listOf(
                                false to stringResource(R.string.layout_list),
                                true to stringResource(R.string.layout_grid)
                            ),
                            selected = settings.downloadGridView,
                            onSelect = { isGrid ->
                                app.settingsStore.update { it.copy(downloadGridView = isGrid) }
                            }
                        )
                    }
                    SettingsHairlineDivider()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.download_icons),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ModernSegmentedSelector(
                            options = listOf(
                                false to stringResource(R.string.icons_stock),
                                true to stringResource(R.string.icons_thumbnails)
                            ),
                            selected = settings.downloadShowThumbnails,
                            onSelect = { showThumbs ->
                                app.settingsStore.update { it.copy(downloadShowThumbnails = showThumbs) }
                            }
                        )
                    }
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.notify_progress),
                        checked = settings.progressNotify,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(progressNotify = v) } }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.notify_finish),
                        checked = settings.finishNotify,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(finishNotify = v) } }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.notify_pending),
                        checked = settings.pendingNotify,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(pendingNotify = v) } }
                    )
                    SettingsHairlineDivider()
                    SettingsActionRow(
                        label = stringResource(R.string.system_notification_settings),
                        onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }

                SettingsCategory.DOWNLOADING_BEHAVIOR -> {
                    Box(modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 2.dp)) {
                        SettingsSectionHeader(stringResource(R.string.behavior_network))
                    }
                    SettingsSwitchRow(
                        label = stringResource(R.string.unmetered_only),
                        checked = settings.defaultUnmeteredOnly,
                        onCheckedChange = { v ->
                            app.settingsStore.update {
                                it.copy(defaultUnmeteredOnly = v, lastUnmeteredOnly = v)
                            }
                            notifyConstraintChange()
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.enable_roaming),
                        checked = settings.enableRoaming,
                        onCheckedChange = { v ->
                            app.settingsStore.update { it.copy(enableRoaming = v) }
                            notifyConstraintChange()
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.auto_connect),
                        checked = settings.autoConnect,
                        onCheckedChange = { v ->
                            app.settingsStore.update { it.copy(autoConnect = v) }
                            notifyConstraintChange()
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.autostart),
                        checked = settings.autostart,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(autostart = v) } }
                    )

                    SettingsHairlineDivider()
                    Box(modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 2.dp)) {
                        SettingsSectionHeader(stringResource(R.string.behavior_power))
                    }
                    SettingsSwitchRow(
                        label = stringResource(R.string.cpu_do_not_sleep),
                        checked = settings.cpuDoNotSleep,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(cpuDoNotSleep = v) } }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.only_charging),
                        checked = settings.onlyCharging,
                        onCheckedChange = { v ->
                            app.settingsStore.update { it.copy(onlyCharging = v) }
                            notifyConstraintChange()
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.battery_control),
                        checked = settings.batteryControl,
                        enabled = !settings.onlyCharging,
                        onCheckedChange = { v ->
                            app.settingsStore.update { it.copy(batteryControl = v) }
                            notifyConstraintChange()
                        }
                    )
                    if (settings.batteryControl && !settings.onlyCharging) {
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.custom_battery_control),
                            checked = settings.customBatteryControl,
                            onCheckedChange = { v ->
                                app.settingsStore.update { it.copy(customBatteryControl = v) }
                                notifyConstraintChange()
                            }
                        )
                        if (settings.customBatteryControl) {
                            SettingsHairlineDivider()
                            SettingsSegmentedBarRow(
                                label = stringResource(R.string.battery_threshold),
                                valueText = "${settings.customBatteryControlValue}%",
                                value = settings.customBatteryControlValue,
                                minValue = 10,
                                maxValue = 80,
                                segments = 12,
                                onValueChange = { v ->
                                    app.settingsStore.update { it.copy(customBatteryControlValue = v) }
                                    notifyConstraintChange()
                                }
                            )
                        }
                    }

                    SettingsHairlineDivider()
                    Box(modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 2.dp)) {
                        SettingsSectionHeader(stringResource(R.string.behavior_files))
                    }
                    SettingsSwitchRow(
                        label = stringResource(R.string.retry_on_error),
                        checked = settings.defaultRetry,
                        onCheckedChange = { v ->
                            app.settingsStore.update {
                                it.copy(defaultRetry = v, lastRetryOnError = v)
                            }
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.replace_existing_file),
                        checked = settings.lastReplaceExisting,
                        onCheckedChange = { v ->
                            app.settingsStore.update { it.copy(lastReplaceExisting = v) }
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.uncompress_zip),
                        checked = settings.lastUncompressArchive,
                        onCheckedChange = { v ->
                            app.settingsStore.update { it.copy(lastUncompressArchive = v) }
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.auto_paste_clipboard_link),
                        checked = settings.pasteLinkAutoPaste,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(pasteLinkAutoPaste = v) } }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitchRow(
                        label = stringResource(R.string.replace_duplicate_urls),
                        checked = settings.replaceDuplicateDownloads,
                        onCheckedChange = { v -> app.settingsStore.update { it.copy(replaceDuplicateDownloads = v) } }
                    )
                    SettingsHairlineDivider()
                    SettingsSegmentedBarRow(
                        label = stringResource(R.string.timeout_seconds_label),
                        valueText = "${settings.timeoutSeconds} s",
                        value = settings.timeoutSeconds,
                        minValue = 5,
                        maxValue = 120,
                        segments = 12,
                        onValueClick = { numericDialogKind = "timeout" },
                        onValueChange = { v -> app.settingsStore.update { it.copy(timeoutSeconds = v) } }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                SettingsCategory.DOWNLOADING_LIMITS -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.max_threads),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            ModernSegmentedSelector(
                                options = AppSettings.VALID_MAX_THREADS.map { it to it.toString() },
                                selected = settings.maxThreads,
                                onSelect = { chosen ->
                                    if (chosen > 16) {
                                        pendingHighThreads = chosen
                                    } else {
                                        app.settingsStore.update {
                                            it.copy(
                                                maxThreads = chosen,
                                                lastNumPieces = it.lastNumPieces.coerceIn(1, chosen)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                        SettingsHairlineDivider()
                        SettingsSegmentedBarRow(
                            label = stringResource(R.string.max_active_downloads),
                            valueText = "${settings.maxActiveDownloads}",
                            value = settings.maxActiveDownloads,
                            minValue = 1,
                            maxValue = 10,
                            segments = 10,
                            onValueClick = { numericDialogKind = "max_active" },
                            onValueChange = { v -> app.settingsStore.update { it.copy(maxActiveDownloads = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSegmentedBarRow(
                            label = stringResource(R.string.max_retries),
                            valueText = "${settings.maxRetries}",
                            value = settings.maxRetries,
                            minValue = 0,
                            maxValue = 20,
                            segments = 11,
                            onValueClick = { numericDialogKind = "max_retries" },
                            onValueChange = { v -> app.settingsStore.update { it.copy(maxRetries = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsValueRow(
                            label = stringResource(R.string.speed_limit_kbps),
                            value = if (settings.speedLimitKbps == 0) {
                                stringResource(R.string.unlimited)
                            } else {
                                "${settings.speedLimitKbps} KB/s"
                            },
                            onClick = { showSpeedLimitDialog = true }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.delete_file_on_error),
                            checked = settings.deleteFileIfError,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(deleteFileIfError = v) } }
                        )
                }

                SettingsCategory.STORAGE -> {
                        SettingsDirectoryRow(
                            dirName = currentDirName,
                            showReset = settings.defaultSaveDir.isNotBlank(),
                            onReset = { app.settingsStore.update { it.copy(defaultSaveDir = "") } },
                            onBrowse = { dirPicker.launch(null) }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.preallocate_disk_space),
                            checked = settings.preallocateDiskSpace,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(preallocateDiskSpace = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.move_after_download),
                            checked = settings.moveAfterDownload,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(moveAfterDownload = v) } }
                        )
                        if (settings.moveAfterDownload) {
                            SettingsHairlineDivider()
                            SettingsDirectoryRow(
                                dirName = moveDirName,
                                showReset = settings.moveAfterDownloadDir.isNotBlank(),
                                onReset = { app.settingsStore.update { it.copy(moveAfterDownloadDir = "") } },
                                onBrowse = { moveDirPicker.launch(null) }
                            )
                        }
                }

                SettingsCategory.BROWSER -> {
                        val defaultStartLabel = stringResource(R.string.start_page_default)
                        val startPageDisplay = if (AppSettings.isDefaultStartPage(settings.browserStartPage)) {
                            defaultStartLabel
                        } else {
                            settings.browserStartPage
                        }
                        SettingsValueRow(
                            label = stringResource(R.string.browser_start_page),
                            value = startPageDisplay,
                            onClick = { showStartPageDialog = true }
                        )
                    SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_dark_mode),
                            checked = settings.browserForceDarkMode,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserForceDarkMode = v) } }
                        )
                        if (settings.browserForceDarkMode) {
                            SettingsHairlineDivider()
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.browser_dark_mode_style),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ModernSegmentedSelector(
                                    options = listOf(
                                        AppSettings.DARK_STYLE_SMART to stringResource(R.string.dark_style_smart),
                                        AppSettings.DARK_STYLE_HIGH_CONTRAST to stringResource(R.string.dark_style_oled),
                                        AppSettings.DARK_STYLE_INVERT to stringResource(R.string.dark_style_invert)
                                    ),
                                    selected = settings.browserDarkModeStyle,
                                    onSelect = { key -> app.settingsStore.update { it.copy(browserDarkModeStyle = key) } }
                                )
                            }
                            SettingsHairlineDivider()
                            SettingsSegmentedBarRow(
                                label = stringResource(R.string.dark_brightness),
                                valueText = "${settings.browserDarkModeBrightness}%",
                                value = settings.browserDarkModeBrightness,
                                minValue = 70,
                                maxValue = 120,
                                segments = 11,
                                onValueChange = { v -> app.settingsStore.update { it.copy(browserDarkModeBrightness = v) } }
                            )
                            SettingsHairlineDivider()
                            SettingsSegmentedBarRow(
                                label = stringResource(R.string.dark_contrast),
                                valueText = "${settings.browserDarkModeContrast}%",
                                value = settings.browserDarkModeContrast,
                                minValue = 80,
                                maxValue = 130,
                                segments = 11,
                                onValueChange = { v -> app.settingsStore.update { it.copy(browserDarkModeContrast = v) } }
                            )
                        }
                    SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_javascript),
                            checked = settings.browserJavaScript,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserJavaScript = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_block_popups),
                            checked = !settings.browserAllowPopupWindows,
                            onCheckedChange = { block -> app.settingsStore.update { it.copy(browserAllowPopupWindows = !block) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_enable_caching),
                            checked = settings.browserEnableCaching,
                            onCheckedChange = { v ->
                                app.settingsStore.update { it.copy(browserEnableCaching = v) }
                                if (!v) WebStorage.getInstance().deleteAllData()
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsActionRow(
                            label = stringResource(R.string.browser_clear_cache),
                            onClick = {
                                WebStorage.getInstance().deleteAllData()
                                Toast.makeText(context, R.string.browser_clear_cache_done, Toast.LENGTH_SHORT).show()
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_cookies),
                            checked = settings.browserCookies,
                            onCheckedChange = { v ->
                                app.settingsStore.update { it.copy(browserCookies = v) }
                                if (!v) {
                                    CookieManager.getInstance().removeAllCookies(null)
                                    CookieManager.getInstance().flush()
                                }
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsActionRow(
                            label = stringResource(R.string.browser_delete_cookies),
                            onClick = {
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                Toast.makeText(context, R.string.browser_delete_cookies_done, Toast.LENGTH_SHORT).show()
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_dnt),
                            checked = settings.browserDoNotTrack,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserDoNotTrack = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_hide_menu_icon),
                            checked = settings.browserHideMenuIcon,
                            onCheckedChange = { v ->
                                app.settingsStore.update {
                                    it.copy(
                                        browserHideMenuIcon = v,
                                        browserDisabledPromptCount = if (!v) 0 else it.browserDisabledPromptCount
                                    )
                                }
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_disable_system),
                            checked = settings.browserDisableFromSystem,
                            onCheckedChange = { v ->
                                app.settingsStore.update { it.copy(browserDisableFromSystem = v) }
                                DownloadManApp.syncBrowserComponents(app, v, settings.browserLauncherIcon)
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.browser_launcher_icon),
                            checked = settings.browserLauncherIcon,
                            onCheckedChange = { v ->
                                app.settingsStore.update { it.copy(browserLauncherIcon = v) }
                                DownloadManApp.syncBrowserComponents(app, settings.browserDisableFromSystem, v)
                            }
                        )
                    SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.https_only_mode),
                            checked = settings.browserHttpsOnly,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserHttpsOnly = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSegmentedBarRow(
                            label = stringResource(R.string.text_size_label),
                            valueText = "${settings.browserDefaultTextZoom}%",
                            value = settings.browserDefaultTextZoom,
                            minValue = 50,
                            maxValue = 200,
                            segments = 16,
                            snapStep = 10,
                            onValueChange = { v ->
                                app.settingsStore.update { it.copy(browserDefaultTextZoom = v) }
                            }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.block_third_party_cookies),
                            checked = settings.browserBlockThirdPartyCookies,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserBlockThirdPartyCookies = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.strict_referer_policy),
                            checked = settings.browserStrictReferer,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserStrictReferer = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.auto_clear_on_tab_close),
                            checked = settings.browserClearSiteDataOnTabClose,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(browserClearSiteDataOnTabClose = v) } }
                        )
                }

                SettingsCategory.ADBLOCK -> {
                        SettingsSwitchRow(
                            label = stringResource(R.string.adblock_enabled),
                            checked = settings.adblockEnabled,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(adblockEnabled = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.adblock_aggressive),
                            checked = settings.adblockAggressive,
                            enabled = settings.adblockEnabled,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(adblockAggressive = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.adblock_cosmetic),
                            checked = settings.cosmeticBlockingEnabled,
                            enabled = settings.adblockEnabled,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(cosmeticBlockingEnabled = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.adblock_block_cookies),
                            checked = settings.adblockBlockCookiePopups,
                            enabled = settings.adblockEnabled && settings.cosmeticBlockingEnabled,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(adblockBlockCookiePopups = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.adblock_block_app_popups),
                            checked = settings.adblockBlockAppPopups,
                            enabled = settings.adblockEnabled && settings.cosmeticBlockingEnabled,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(adblockBlockAppPopups = v) } }
                        )
                        SettingsHairlineDivider()
                        SettingsSwitchRow(
                            label = stringResource(R.string.adblock_auto_update),
                            checked = settings.adblockAutoUpdate,
                            enabled = settings.adblockEnabled,
                            onCheckedChange = { v -> app.settingsStore.update { it.copy(adblockAutoUpdate = v) } }
                        )
                    SettingsHairlineDivider()
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.shields_highlight_color),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppSettings.HIGHLIGHT_COLORS.forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .then(
                                                if (argb == settings.browserHighlightColor) {
                                                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable { app.settingsStore.update { it.copy(browserHighlightColor = argb) } }
                                    )
                                }
                            }
                        }
                        SettingsHairlineDivider()
                        SettingsValueRow(
                            label = stringResource(R.string.adblock_sources),
                            value = adblockSources.size.toString(),
                            onClick = { showAdblockSourcesDialog = true }
                        )
                        SettingsHairlineDivider()
                        SettingsValueRow(
                            label = stringResource(R.string.adblock_manage_rules),
                            value = adblockRuleCount.toString(),
                            onClick = { showAdblockRulesDialog = true }
                        )
                    SettingsHairlineDivider()
                    Box(modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 2.dp)) {
                        SettingsSectionHeader(stringResource(R.string.browser_scripts))
                    }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showBrowserScriptsDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.browser_script_add),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface,
                                contentColor = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    text = browserScripts.size.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        browserScripts.forEach { script ->
                            SettingsHairlineDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                ModernSwitch(
                                    checked = script.enabled,
                                    onCheckedChange = {
                                        scope.launch(Dispatchers.IO) {
                                            app.repository.saveBrowserScript(script.copy(enabled = !script.enabled))
                                        }
                                    }
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Text(script.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        script.hostPattern,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { showBrowserScriptsDialog = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit))
                                }
                                IconButton(onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        app.repository.deleteBrowserScript(script)
                                    }
                                }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete))
                                }
                            }
                        }
                }

                SettingsCategory.PRIVACY_SECURITY -> {
                    val launchAppPinSetup: (targetLength: Int, onSaved: (String) -> Unit) -> Unit = { targetLen, onSaved ->
                        pinSetupLength = targetLen
                        pendingPinSetupCommit = onSaved
                    }
                    SettingsSwitchRow(
                        label = stringResource(R.string.biometric_app_lock),
                        checked = settings.biometricAppLock,
                        onCheckedChange = { enable ->
                            if (!enable) {
                                app.settingsStore.update { it.copy(biometricAppLock = false) }
                            } else if (settings.appPinSource == AppPinSource.DEVICE_PIN) {
                                if (!BiometricLockHelper.canAuthenticateDeviceCredential(context)) {
                                    Toast.makeText(context, R.string.device_pin_required, Toast.LENGTH_SHORT).show()
                                } else {
                                    app.settingsStore.update { it.copy(biometricAppLock = true) }
                                }
                            } else if (settings.appPinHash.isNotBlank()) {
                                app.settingsStore.update { it.copy(biometricAppLock = true) }
                            } else {
                                launchAppPinSetup(settings.appPinLength) { pin ->
                                    val hash = PinSecurityHelper.hashPin(pin)
                                    app.settingsStore.update {
                                        it.copy(
                                            biometricAppLock = true,
                                            appPinHash = hash
                                        )
                                    }
                                }
                            }
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsValueRow(
                        label = stringResource(R.string.lock_method_label),
                        value = stringResource(
                            if (settings.appLockMethod == AppLockMethod.FINGERPRINT_AND_PIN) {
                                R.string.lock_method_fingerprint_pin
                            } else {
                                R.string.lock_method_pin_only
                            }
                        ),
                        onClick = { privacyPickerDialog = "unlock_method" }
                    )
                    SettingsHairlineDivider()
                    SettingsValueRow(
                        label = stringResource(R.string.pin_source_label),
                        value = stringResource(
                            if (settings.appPinSource == AppPinSource.DEVICE_PIN) {
                                R.string.pin_source_device
                            } else {
                                R.string.pin_source_app
                            }
                        ),
                        onClick = { privacyPickerDialog = "pin_mode" }
                    )
                    if (settings.appPinSource == AppPinSource.APP_PIN) {
                        SettingsHairlineDivider()
                        SettingsValueRow(
                            label = stringResource(R.string.pin_length_label),
                            value = stringResource(
                                if (settings.appPinLength == 6) R.string.pin_digits_6 else R.string.pin_digits_4
                            ),
                            onClick = { privacyPickerDialog = "pin_length" }
                        )
                        SettingsHairlineDivider()
                        SettingsActionRow(
                            label = stringResource(
                                if (settings.appPinHash.isBlank()) R.string.set_pin else R.string.change_pin
                            ),
                            onClick = {
                                val startChange = {
                                    launchAppPinSetup(settings.appPinLength) { pin ->
                                        val hash = PinSecurityHelper.hashPin(pin)
                                        app.settingsStore.update { it.copy(appPinHash = hash) }
                                    }
                                }
                                if (settings.appPinHash.isNotBlank()) {
                                    pendingSecurityAuth = startChange
                                } else {
                                    startChange()
                                }
                            }
                        )
                    }
                    SettingsHairlineDivider()
                    val relockLabel = when (settings.appLockTimeoutMs) {
                        60_000L -> stringResource(R.string.relock_1_min)
                        300_000L -> stringResource(R.string.relock_5_min)
                        600_000L -> stringResource(R.string.relock_10_min)
                        900_000L -> stringResource(R.string.relock_15_min)
                        else -> stringResource(R.string.relock_instant)
                    }
                    SettingsValueRow(
                        label = stringResource(R.string.relock_timing_label),
                        value = relockLabel,
                        onClick = { privacyPickerDialog = "lock_after" }
                    )
                }

                SettingsCategory.ABOUT -> {
                    val versionName = remember(context) {
                        runCatching {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "v0.2.0"
                        }.getOrDefault("v0.2.0")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontFamily = BrandFontFamily,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = versionName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingsHairlineDivider()
                    SettingsActionRow(
                        label = stringResource(R.string.about_github_repo),
                        onClick = {
                            val repoIntent = Intent(
                                Intent.ACTION_VIEW,
                                "https://github.com/New-Chandu/DownloadMan".toUri()
                            )
                            runCatching { context.startActivity(repoIntent) }
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsActionRow(
                        label = stringResource(R.string.about_check_updates),
                        onClick = {
                            Toast.makeText(context, R.string.about_update_placeholder, Toast.LENGTH_SHORT).show()
                        }
                    )
                    SettingsHairlineDivider()
                    SettingsActionRow(
                        label = stringResource(R.string.onboarding),
                        onClick = onShowOnboarding
                    )
                }
            }
        }
    }

    val isDark = LocalIsDarkTheme.current
    val pageBg = if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
    val sheetBg = if (isDark) Color(0xFF111111) else Color(0xFFF2F2F2)
    val primaryText = if (isDark) Color.White else Color.Black

    if (isLandscape && !embeddedInPager) {
        val selectedCat = activeCategory ?: SettingsCategory.DOWNLOADING_BEHAVIOR
        val subTitleRes = when (selectedCat) {
            SettingsCategory.APPEARANCE -> R.string.settings_appearance
            SettingsCategory.DOWNLOADING_BEHAVIOR -> R.string.settings_behavior
            SettingsCategory.DOWNLOADING_LIMITS -> R.string.settings_limits
            SettingsCategory.STORAGE -> R.string.settings_storage
            SettingsCategory.BROWSER -> R.string.settings_browser
            SettingsCategory.ADBLOCK -> R.string.settings_adblock
            SettingsCategory.PRIVACY_SECURITY -> R.string.settings_privacy_security
            SettingsCategory.ABOUT -> R.string.about
        }
        val heroWord = when (selectedCat) {
            SettingsCategory.PRIVACY_SECURITY -> stringResource(
                if (settings.biometricAppLock) R.string.locked else R.string.settings_privacy_hero
            )
            else -> stringResource(subTitleRes)
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg)
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .width(280.dp)
                    .fillMaxHeight()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                            tint = primaryText
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings),
                        fontFamily = DisplayFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                }
                rootCategoryContent(Modifier.weight(1f))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = 16.dp, top = 10.dp)
            ) {
                Text(
                    text = heroWord,
                    fontFamily = DisplayFontFamily,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
                )
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = sheetBg,
                    contentColor = primaryText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .appleRubberBandOverscroll()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(top = 10.dp, bottom = 24.dp)
                    ) {
                        subCategoryContent(selectedCat, Modifier)
                    }
                }
            }
        }
    } else {
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Base layer stays rendered underneath so predictive back on sub-pages reveals root Settings live.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shift = subShiftProvider()
                    translationX = if (shift > 0.001f) -size.width * 0.22f * shift else 0f
                }
        ) {
            if (embeddedInPager) {
                rootCategoryContent(Modifier)
            } else {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.settings),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        painterResource(R.drawable.ic_back),
                                        contentDescription = stringResource(R.string.back)
                                    )
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    rootCategoryContent(Modifier.padding(innerPadding))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.24f * subShiftProvider() }
                    .background(Color.Black)
            )
        }

        // Top overlay: full sub-page (including its TopAppBar) slides smoothly right-to-left & reveals root on predictive back.
        AnimatedVisibility(
            visible = activeCategory != null,
            enter = slideInHorizontally(tween(200, easing = fastDecelEasing)) { it },
            exit = if (subDismissedByBack) {
                ExitTransition.None
            } else {
                slideOutHorizontally(tween(170, easing = fastDecelEasing)) { it }
            }
        ) {
            val shownCategory = activeCategory ?: lastSubCategory
            if (shownCategory != null) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = subBackAnim.value
                            translationX = if (p > 0.001f) size.width * p else 0f
                        }
                ) {
                    if (embeddedInPager) {
                        subCategoryContent(shownCategory, Modifier)
                    } else {
                        val subTitleRes = when (shownCategory) {
                            SettingsCategory.APPEARANCE -> R.string.settings_appearance
                            SettingsCategory.DOWNLOADING_BEHAVIOR -> R.string.settings_behavior
                            SettingsCategory.DOWNLOADING_LIMITS -> R.string.settings_limits
                            SettingsCategory.STORAGE -> R.string.settings_storage
                            SettingsCategory.BROWSER -> R.string.settings_browser
                            SettingsCategory.ADBLOCK -> R.string.settings_adblock
                            SettingsCategory.PRIVACY_SECURITY -> R.string.settings_privacy_security
                            SettingsCategory.ABOUT -> R.string.about
                        }
                        val heroWord = when (shownCategory) {
                            SettingsCategory.PRIVACY_SECURITY -> stringResource(
                                if (settings.biometricAppLock) {
                                    R.string.locked
                                } else {
                                    R.string.settings_privacy_hero
                                }
                            )
                            else -> stringResource(subTitleRes)
                        }
                        SettingsHeroSubPage(
                            heroTitle = heroWord,
                            onBack = {
                                subDismissedByBack = false
                                scope.launch { subBackAnim.snapTo(0f) }
                                activeCategory = parentOf(shownCategory)
                            }
                        ) {
                            subCategoryContent(shownCategory, Modifier)
                        }
                    }
                }
            }
        }
    }
    }

    pinSetupLength?.let { targetLen ->
        PinSetupDialog(
            pinLength = targetLen,
            onPinConfirmed = { pin ->
                pendingPinSetupCommit?.invoke(pin)
                pinSetupLength = null
                pendingPinSetupCommit = null
            },
            onDismiss = {
                pinSetupLength = null
                pendingPinSetupCommit = null
            }
        )
    }

    when (privacyPickerDialog) {
        "unlock_method" -> {
            SettingsChoiceDialog(
                title = stringResource(R.string.lock_method_label),
                options = listOf(
                    AppLockMethod.PIN_ONLY to stringResource(R.string.lock_method_pin_only),
                    AppLockMethod.FINGERPRINT_AND_PIN to stringResource(R.string.lock_method_fingerprint_pin)
                ),
                selected = settings.appLockMethod,
                onSelect = { nextMethod ->
                    if (nextMethod == AppLockMethod.PIN_ONLY) {
                        app.settingsStore.update { it.copy(appLockMethod = AppLockMethod.PIN_ONLY) }
                    } else if (!BiometricLockHelper.canAuthenticateBiometric(context)) {
                        Toast.makeText(context, R.string.fingerprint_not_enrolled, Toast.LENGTH_SHORT).show()
                    } else if (settings.appPinSource == AppPinSource.APP_PIN && settings.appPinHash.isBlank()) {
                        pinSetupLength = settings.appPinLength
                        pendingPinSetupCommit = { pin ->
                            val hash = PinSecurityHelper.hashPin(pin)
                            app.settingsStore.update {
                                it.copy(
                                    appLockMethod = AppLockMethod.FINGERPRINT_AND_PIN,
                                    appPinHash = hash
                                )
                            }
                        }
                    } else if (settings.appPinSource == AppPinSource.DEVICE_PIN &&
                        !BiometricLockHelper.canAuthenticateDeviceCredential(context)
                    ) {
                        Toast.makeText(context, R.string.device_pin_required, Toast.LENGTH_SHORT).show()
                    } else {
                        app.settingsStore.update { it.copy(appLockMethod = AppLockMethod.FINGERPRINT_AND_PIN) }
                    }
                },
                onDismiss = { privacyPickerDialog = null }
            )
        }
        "pin_mode" -> {
            SettingsChoiceDialog(
                title = stringResource(R.string.pin_source_label),
                options = listOf(
                    AppPinSource.APP_PIN to stringResource(R.string.pin_source_app),
                    AppPinSource.DEVICE_PIN to stringResource(R.string.pin_source_device)
                ),
                selected = settings.appPinSource,
                onSelect = { nextSource ->
                    when (nextSource) {
                        AppPinSource.DEVICE_PIN -> {
                            if (!BiometricLockHelper.canAuthenticateDeviceCredential(context)) {
                                Toast.makeText(context, R.string.device_pin_required, Toast.LENGTH_SHORT).show()
                            } else {
                                app.settingsStore.update { it.copy(appPinSource = AppPinSource.DEVICE_PIN) }
                            }
                        }
                        AppPinSource.APP_PIN -> {
                            if (settings.appPinHash.isNotBlank()) {
                                app.settingsStore.update { it.copy(appPinSource = AppPinSource.APP_PIN) }
                            } else {
                                pinSetupLength = settings.appPinLength
                                pendingPinSetupCommit = { pin ->
                                    val hash = PinSecurityHelper.hashPin(pin)
                                    app.settingsStore.update {
                                        it.copy(
                                            appPinSource = AppPinSource.APP_PIN,
                                            appPinHash = hash
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                onDismiss = { privacyPickerDialog = null }
            )
        }
        "pin_length" -> {
            SettingsChoiceDialog(
                title = stringResource(R.string.pin_length_label),
                options = listOf(
                    4 to stringResource(R.string.pin_digits_4),
                    6 to stringResource(R.string.pin_digits_6)
                ),
                selected = settings.appPinLength,
                onSelect = { targetLen ->
                    if (targetLen != settings.appPinLength) {
                        if (settings.appPinHash.isNotBlank()) {
                            pinSetupLength = targetLen
                            pendingPinSetupCommit = { pin ->
                                val hash = PinSecurityHelper.hashPin(pin)
                                app.settingsStore.update {
                                    it.copy(
                                        appPinLength = targetLen,
                                        appPinHash = hash
                                    )
                                }
                            }
                        } else {
                            app.settingsStore.update { it.copy(appPinLength = targetLen) }
                        }
                    }
                },
                onDismiss = { privacyPickerDialog = null }
            )
        }
        "lock_after" -> {
            SettingsChoiceDialog(
                title = stringResource(R.string.relock_timing_label),
                options = listOf(
                    0L to stringResource(R.string.relock_instant),
                    60_000L to stringResource(R.string.relock_1_min),
                    300_000L to stringResource(R.string.relock_5_min),
                    600_000L to stringResource(R.string.relock_10_min),
                    900_000L to stringResource(R.string.relock_15_min)
                ),
                selected = settings.appLockTimeoutMs,
                onSelect = { delayMs ->
                    app.settingsStore.update { it.copy(appLockTimeoutMs = delayMs) }
                },
                onDismiss = { privacyPickerDialog = null }
            )
        }
    }

    if (showSpeedLimitDialog) {
        var input by remember { mutableStateOf(settings.speedLimitKbps.toString()) }
        AlertDialog(
            onDismissRequest = { showSpeedLimitDialog = false },
            title = { Text(stringResource(R.string.speed_limit_kbps)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { ch -> input = ch.filter { it.isDigit() } },
                    label = { Text(stringResource(R.string.speed_limit_unit_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = input.toIntOrNull() ?: 0
                    app.settingsStore.update { it.copy(speedLimitKbps = value) }
                    showSpeedLimitDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpeedLimitDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showStartPageDialog) {
        val initialText = if (AppSettings.isDefaultStartPage(settings.browserStartPage)) "" else settings.browserStartPage
        var startInput by remember(settings.browserStartPage) { mutableStateOf(initialText) }
        AlertDialog(
            onDismissRequest = { showStartPageDialog = false },
            title = { Text(stringResource(R.string.browser_start_page)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startInput,
                        onValueChange = { startInput = it },
                        label = { Text(stringResource(R.string.url_label)) },
                        placeholder = { Text(stringResource(R.string.start_page_default)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            app.settingsStore.update { it.copy(browserStartPage = AppSettings.DEFAULT_START_PAGE) }
                            showStartPageDialog = false
                        }
                    ) {
                        Text(stringResource(R.string.start_page_default))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val next = startInput.trim().ifBlank { AppSettings.DEFAULT_START_PAGE }
                    app.settingsStore.update { it.copy(browserStartPage = next) }
                    showStartPageDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartPageDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    numericDialogKind?.let { kind ->
        val (titleRes, initialVal) = when (kind) {
            "timeout" -> R.string.timeout_seconds_label to settings.timeoutSeconds
            "max_active" -> R.string.max_active_downloads to settings.maxActiveDownloads
            else -> R.string.max_retries to settings.maxRetries
        }
        var numInput by remember(kind) { mutableStateOf(initialVal.toString()) }
        AlertDialog(
            onDismissRequest = { numericDialogKind = null },
            title = { Text(stringResource(titleRes)) },
            text = {
                OutlinedTextField(
                    value = numInput,
                    onValueChange = { ch -> numInput = ch.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = numInput.toIntOrNull()
                    if (value != null) {
                        app.settingsStore.update {
                            when (kind) {
                                "timeout" -> it.copy(timeoutSeconds = value)
                                "max_active" -> it.copy(maxActiveDownloads = value)
                                else -> it.copy(maxRetries = value)
                            }
                        }
                    }
                    numericDialogKind = null
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { numericDialogKind = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pendingHighThreads?.let { chosen ->
        AlertDialog(
            onDismissRequest = { pendingHighThreads = null },
            title = { Text(stringResource(R.string.high_threads_warning_title)) },
            text = { Text(stringResource(R.string.high_threads_warning_message, chosen)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        app.settingsStore.update { it.copy(maxThreads = chosen) }
                        pendingHighThreads = null
                    }
                ) {
                    Text(stringResource(R.string.use_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingHighThreads = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAdblockRulesDialog) {
        val dialogRules by app.repository.observeAdblockRules().collectAsState(initial = emptyList())
        AdblockRulesDialog(
            rules = dialogRules,
            onAddRule = { host, type, pattern ->
                scope.launch(Dispatchers.IO) {
                    app.repository.addAdblockRule(
                        AdblockRule(
                            host = host.ifBlank { AdblockRule.HOST_ALL }.lowercase(),
                            ruleType = type,
                            pattern = pattern.trim()
                        )
                    )
                }
            },
            onImportFilterList = { rawText ->
                scope.launch(Dispatchers.IO) {
                    val parsed = AdblockEngine.parseFilterLines(rawText)
                    if (parsed.isNotEmpty()) {
                        app.repository.addAdblockRules(parsed)
                    }
                    launch(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adblock_imported_count, parsed.size),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onToggleRule = { rule ->
                scope.launch(Dispatchers.IO) {
                    app.repository.updateAdblockRule(rule.copy(enabled = !rule.enabled))
                }
            },
            onDeleteRule = { rule ->
                scope.launch(Dispatchers.IO) {
                    app.repository.deleteAdblockRule(rule)
                }
            },
            onClearAll = {
                scope.launch(Dispatchers.IO) {
                    app.repository.clearAdblockRules()
                }
            },
            onDismiss = { showAdblockRulesDialog = false }
        )
    }

    if (showAdblockSourcesDialog) {
        AdblockSourcesDialog(
            sources = adblockSources,
            onAddAndSync = { name, url ->
                scope.launch {
                    val insertedId = withContext(Dispatchers.IO) {
                        app.repository.addAdblockSource(AdblockSource(name = name, url = url))
                    }
                    if (insertedId > 0L) {
                        val added = AdblockSource(id = insertedId, name = name, url = url)
                        AdblockListSyncer.syncSource(app.repository, added)
                            .onSuccess { count ->
                                Toast.makeText(context, context.getString(R.string.adblock_sync_done, count), Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.adblock_sync_failed, err.message ?: err.javaClass.simpleName),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adblock_sync_failed, "Source URL already exists"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onSyncSource = { source ->
                scope.launch {
                    AdblockListSyncer.syncSource(app.repository, source)
                        .onSuccess { count ->
                            Toast.makeText(context, context.getString(R.string.adblock_sync_done, count), Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(
                                context,
                                context.getString(R.string.adblock_sync_failed, err.message ?: err.javaClass.simpleName),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            },
            onSyncAll = {
                scope.launch {
                    val summary = AdblockListSyncer.syncEnabledSources(app.repository)
                    if (summary.syncedSources > 0) {
                        app.settingsStore.update { it.copy(adblockLastAutoUpdateMs = System.currentTimeMillis()) }
                    }
                    if (summary.failures.isNotEmpty()) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.adblock_sync_failed, summary.failures.joinToString("; ")),
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(context, context.getString(R.string.adblock_sync_done, summary.totalRules), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onToggleSource = { source ->
                scope.launch(Dispatchers.IO) {
                    app.repository.updateAdblockSource(source.copy(enabled = !source.enabled))
                }
            },
            onDeleteSource = { source ->
                scope.launch(Dispatchers.IO) {
                    app.repository.deleteAdblockSource(source)
                }
            },
            onDismiss = { showAdblockSourcesDialog = false }
        )
    }

    if (showBrowserScriptsDialog) {
        BrowserScriptsDialog(
            scripts = browserScripts,
            onSaveScript = { script ->
                scope.launch(Dispatchers.IO) {
                    app.repository.saveBrowserScript(script)
                }
            },
            onToggleScript = { script ->
                scope.launch(Dispatchers.IO) {
                    app.repository.saveBrowserScript(script.copy(enabled = !script.enabled))
                }
            },
            onDeleteScript = { script ->
                scope.launch(Dispatchers.IO) {
                    app.repository.deleteBrowserScript(script)
                }
            },
            onDismiss = { showBrowserScriptsDialog = false }
        )
    }

    pendingSecurityAuth?.let { action ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { pendingSecurityAuth = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.chandyou.downloadman.ui.security.AppLockGateOverlay(
                settings = settings,
                unlockNonce = action.hashCode(),
                onUnlocked = {
                    pendingSecurityAuth = null
                    action()
                }
            )
        }
    }
}
