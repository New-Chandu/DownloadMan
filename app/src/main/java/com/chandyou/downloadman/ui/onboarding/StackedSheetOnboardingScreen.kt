package com.chandyou.downloadman.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.ThemeMode
import com.chandyou.downloadman.ui.components.ModernSwitch
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.details.ReceiptMorphMath
import com.chandyou.downloadman.ui.theme.BrandFontFamily
import com.chandyou.downloadman.ui.theme.DisplayFontFamily
import com.chandyou.downloadman.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SmoothSheetEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private val ExitSheetEasing = CubicBezierEasing(0.55f, 0.0f, 0.78f, 0.15f)

private val DarkSplashCanvasColor = Color(0xFF000000)
private val DarkEmptySheetOneColor = Color(0xFF1A1A1A)
private val DarkEmptySheetTwoColor = Color(0xFF111111)
private val DarkOnboardingSurfaceColor = Color(0xFF000000)
private val DarkCardColor = Color(0xFF111111)
private val DarkHairline = Color(0xFF1F1F1F)
private val DarkPrimaryText = Color(0xFFFFFFFF)
private val DarkMutedText = Color(0xFF8A8A8A)

private val LightSplashCanvasColor = Color(0xFFFFFFFF)
private val LightEmptySheetOneColor = Color(0xFFE4E4E4)
private val LightEmptySheetTwoColor = Color(0xFFF0F0F0)
private val LightOnboardingSurfaceColor = Color(0xFFFFFFFF)
private val LightCardColor = Color(0xFFF2F2F2)
private val LightHairline = Color(0xFFE2E2E2)
private val LightPrimaryText = Color(0xFF000000)
private val LightMutedText = Color(0xFF6E6E6E)

/**
 * Staggered 3-layer bottom-sheet onboarding flow:
 *  - Enter: Empty Sheet 1 rises from bottom -> Sheet 2 rises with slight delay ->
 *           main monochrome Set up page rises over both.
 *  - Exit:  Main page slides down first -> Sheet 2 -> Sheet 1, then calls [onFinished].
 */
@Composable
fun StackedSheetOnboardingScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    isColdStartSplash: Boolean = false,
    onSheetsCovered: () -> Unit = {},
    staggerMillis: Long = 130L,
    slideDurationMillis: Int = 560,
) {
    val context = LocalContext.current
    val app = context.applicationContext as DownloadManApp
    val settings by app.settingsStore.settings.collectAsState()
    val storage = app.fileStorage
    val isDark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()

    val splashCanvasColor by animateColorAsState(
        targetValue = if (isDark) DarkSplashCanvasColor else LightSplashCanvasColor,
        animationSpec = tween(260),
        label = "onbCanvas"
    )
    val sheetOneColor by animateColorAsState(
        targetValue = if (isDark) DarkEmptySheetOneColor else LightEmptySheetOneColor,
        animationSpec = tween(260),
        label = "onbSheet1"
    )
    val sheetTwoColor by animateColorAsState(
        targetValue = if (isDark) DarkEmptySheetTwoColor else LightEmptySheetTwoColor,
        animationSpec = tween(260),
        label = "onbSheet2"
    )
    val mainSheetColor by animateColorAsState(
        targetValue = if (isDark) DarkOnboardingSurfaceColor else LightOnboardingSurfaceColor,
        animationSpec = tween(260),
        label = "onbSheet3"
    )
    val cardColor by animateColorAsState(
        targetValue = if (isDark) DarkCardColor else LightCardColor,
        animationSpec = tween(220),
        label = "onbCard"
    )
    val primaryText = if (isDark) DarkPrimaryText else LightPrimaryText
    val mutedText = if (isDark) DarkMutedText else LightMutedText
    val hairlineColor = if (isDark) DarkHairline else LightHairline
    val dockBg = if (isDark) Color.White else Color.Black
    val dockFg = if (isDark) Color.Black else Color.White

    val dirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            storage.takePersistableTreePermission(uri)
            app.settingsStore.update { it.copy(defaultSaveDir = uri.toString()) }
        }
    }
    val currentDirPath = settings.defaultSaveDir.ifBlank { storage.getDefaultDownloadDirUri() }
    val currentDirLabel = remember(currentDirPath) {
        ReceiptMorphMath.shortFolderName(storage.getDirDisplayName(currentDirPath))
    }

    val sheetOneOffset = remember { Animatable(1f) }
    val sheetTwoOffset = remember { Animatable(1f) }
    val sheetThreeOffset = remember { Animatable(1f) }
    var isDismissing by remember { mutableStateOf(false) }
    var pendingHighThreads by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        launch {
            sheetOneOffset.animateTo(
                targetValue = 0f,
                animationSpec = tween(slideDurationMillis, easing = SmoothSheetEasing),
            )
        }
        delay(staggerMillis)
        launch {
            sheetTwoOffset.animateTo(
                targetValue = 0f,
                animationSpec = tween(slideDurationMillis, easing = SmoothSheetEasing),
            )
        }
        delay(staggerMillis)
        sheetThreeOffset.animateTo(
            targetValue = 0f,
            animationSpec = tween(slideDurationMillis, easing = SmoothSheetEasing),
        )
        onSheetsCovered()
    }

    fun dismissOnboarding() {
        if (isDismissing) return
        isDismissing = true
        onSheetsCovered()
        scope.launch {
            val exitDuration = (slideDurationMillis * 0.85f).toInt()
            val exitStagger = (staggerMillis * 0.75f).toLong()

            launch {
                sheetThreeOffset.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(exitDuration, easing = ExitSheetEasing),
                )
            }
            delay(exitStagger)
            launch {
                sheetTwoOffset.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(exitDuration, easing = ExitSheetEasing),
                )
            }
            delay(exitStagger)
            sheetOneOffset.animateTo(
                targetValue = 1f,
                animationSpec = tween(exitDuration, easing = ExitSheetEasing),
            )
            onFinished()
        }
    }

    BackHandler(enabled = true) {
        dismissOnboarding()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (isColdStartSplash) Color.Transparent else splashCanvasColor),
    ) {
        val fullHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val sheetCorner = 30.dp

        EmptySheetLayer(
            color = sheetOneColor,
            hairlineColor = hairlineColor,
            topMargin = 54.dp,
            cornerRadius = sheetCorner,
            elevation = 4.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = sheetOneOffset.value * fullHeightPx
                },
        )

        EmptySheetLayer(
            color = sheetTwoColor,
            hairlineColor = hairlineColor,
            topMargin = 70.dp,
            cornerRadius = sheetCorner,
            elevation = 8.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = sheetTwoOffset.value * fullHeightPx
                },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 86.dp)
                .graphicsLayer {
                    translationY = sheetThreeOffset.value * fullHeightPx
                }
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner),
                )
                .clip(RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner))
                .background(mainSheetColor)
                .border(
                    width = 0.8.dp,
                    color = hairlineColor,
                    shape = RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 24.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    // Top header row: DownloadMan + Skip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontFamily = BrandFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = primaryText,
                        )
                        Text(
                            text = stringResource(R.string.skip),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = mutedText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !isDismissing) { dismissOnboarding() }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // Big bold Set up headline
                    Text(
                        text = stringResource(R.string.set_up),
                        fontFamily = DisplayFontFamily,
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                        color = primaryText,
                    )

                    Spacer(modifier = Modifier.height(26.dp))

                    // Download location section
                    SetupSectionLabel(
                        text = stringResource(R.string.download_location),
                        color = mutedText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClickable(shape = RoundedCornerShape(16.dp)) {
                                dirPicker.launch(null)
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                            Text(
                                text = currentDirLabel,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            )
                            Text(
                                text = stringResource(R.string.browse),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = mutedText,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // App theme section (monochrome segmented pill)
                    SetupSectionLabel(
                        text = stringResource(R.string.app_theme),
                        color = mutedText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = cardColor,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                        ) {
                            val options = listOf(
                                ThemeMode.SYSTEM to R.string.theme_system,
                                ThemeMode.LIGHT to R.string.theme_light,
                                ThemeMode.DARK to R.string.theme_dark,
                            )
                            options.forEach { (mode, labelRes) ->
                                val selected = settings.themeMode == mode
                                val segBg by animateColorAsState(
                                    targetValue = if (selected) dockBg else Color.Transparent,
                                    animationSpec = tween(200),
                                    label = "onbThemeBg_${mode.name}"
                                )
                                val segFg by animateColorAsState(
                                    targetValue = if (selected) dockFg else mutedText,
                                    animationSpec = tween(200),
                                    label = "onbThemeFg_${mode.name}"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(segBg)
                                        .clickable {
                                            app.settingsStore.update {
                                                it.copy(
                                                    themeMode = mode,
                                                    browserForceDarkMode = if (mode == ThemeMode.DARK) true else it.browserForceDarkMode
                                                )
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = segFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Max threads section (16 / 32 / 64 / 128)
                    SetupSectionLabel(
                        text = stringResource(R.string.max_threads),
                        color = mutedText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = cardColor,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                        ) {
                            AppSettings.VALID_MAX_THREADS.forEach { count ->
                                val selected = settings.maxThreads == count
                                val segBg by animateColorAsState(
                                    targetValue = if (selected) dockBg else Color.Transparent,
                                    animationSpec = tween(200),
                                    label = "onbThreadsBg_$count"
                                )
                                val segFg by animateColorAsState(
                                    targetValue = if (selected) dockFg else mutedText,
                                    animationSpec = tween(200),
                                    label = "onbThreadsFg_$count"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(segBg)
                                        .clickable {
                                            if (count > 16) {
                                                pendingHighThreads = count
                                            } else {
                                                app.settingsStore.update {
                                                    it.copy(
                                                        maxThreads = count,
                                                        lastNumPieces = it.lastNumPieces.coerceIn(1, count)
                                                    )
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                ) {
                                    Text(
                                        text = count.toString(),
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = segFg,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Browser section
                    SetupSectionLabel(
                        text = stringResource(R.string.browser),
                        color = mutedText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val showInToolbar = !settings.browserHideMenuIcon
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        app.settingsStore.update {
                                            it.copy(browserHideMenuIcon = showInToolbar)
                                        }
                                    }
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.browser_toolbar_icon),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primaryText,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                )
                                ModernSwitch(
                                    checked = showInToolbar,
                                    onCheckedChange = { enabled ->
                                        app.settingsStore.update {
                                            it.copy(browserHideMenuIcon = !enabled)
                                        }
                                    },
                                )
                            }
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = hairlineColor,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                            val systemLinksEnabled = !settings.browserDisableFromSystem
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val nextDisabled = systemLinksEnabled
                                        app.settingsStore.update {
                                            it.copy(browserDisableFromSystem = nextDisabled)
                                        }
                                        DownloadManApp.syncBrowserComponents(
                                            app,
                                            nextDisabled,
                                            settings.browserLauncherIcon,
                                        )
                                    }
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.browser_system_links),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primaryText,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                )
                                ModernSwitch(
                                    checked = systemLinksEnabled,
                                    onCheckedChange = { enabled ->
                                        val nextDisabled = !enabled
                                        app.settingsStore.update {
                                            it.copy(browserDisableFromSystem = nextDisabled)
                                        }
                                        DownloadManApp.syncBrowserComponents(
                                            app,
                                            nextDisabled,
                                            settings.browserLauncherIcon,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Bottom pinned white dock: "Get started" + black circular arrow button
                Surface(
                    shape = CircleShape,
                    color = dockBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .bounceClickable(shape = CircleShape) {
                            if (!isDismissing) dismissOnboarding()
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 24.dp, end = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.get_started),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = dockFg,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(dockFg),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.get_started),
                                tint = dockBg,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    pendingHighThreads?.let { chosen ->
        AlertDialog(
            onDismissRequest = { pendingHighThreads = null },
            containerColor = mainSheetColor,
            titleContentColor = primaryText,
            textContentColor = mutedText,
            title = { Text(stringResource(R.string.high_threads_warning_title)) },
            text = { Text(stringResource(R.string.high_threads_warning_message, chosen)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        app.settingsStore.update { it.copy(maxThreads = chosen) }
                        pendingHighThreads = null
                    }
                ) {
                    Text(stringResource(R.string.use_anyway), color = primaryText)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingHighThreads = null }) {
                    Text(stringResource(R.string.cancel), color = mutedText)
                }
            }
        )
    }
}

@Composable
private fun SetupSectionLabel(
    text: String,
    color: Color,
) {
    Text(
        text = text,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun EmptySheetLayer(
    color: Color,
    hairlineColor: Color,
    topMargin: Dp,
    cornerRadius: Dp,
    elevation: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(top = topMargin)
            .shadow(
                elevation = elevation,
                shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
            )
            .clip(RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius))
            .background(color)
            .border(
                width = 0.8.dp,
                color = hairlineColor,
                shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
            ),
    )
}
