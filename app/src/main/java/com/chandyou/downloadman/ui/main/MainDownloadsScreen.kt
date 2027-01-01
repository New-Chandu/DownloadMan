package com.chandyou.downloadman.ui.main

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.core.utils.MimeCategory
import com.chandyou.downloadman.ui.adddownload.AddDownloadSheetContent
import com.chandyou.downloadman.ui.adddownload.AddDownloadViewModel
import com.chandyou.downloadman.ui.components.appleRubberBandOverscroll
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.details.DetailDockState
import com.chandyou.downloadman.ui.details.DownloadDetailsScreen
import com.chandyou.downloadman.ui.details.DownloadDetailsViewModel
import com.chandyou.downloadman.ui.details.ReceiptMorphSource
import com.chandyou.downloadman.ui.details.ReceiptSpringClose
import com.chandyou.downloadman.ui.details.ReceiptSpringOpen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private const val DOUBLE_BACK_WINDOW_MS = 2_000L

@Composable
fun MainDownloadsScreen(
    viewModel: DownloadsViewModel,
    pendingExternalUrl: String? = null,
    openAddDownloadTrigger: Int = 0,
    hideBrowserIcon: Boolean = false,
    browserDisabledPromptCount: Int = 0,
    pasteLinkAutoPaste: Boolean = true,
    showThumbnails: Boolean = false,
    gridView: Boolean = false,
    onExternalUrlConsumed: () -> Unit = {},
    onAddDownloadTriggerConsumed: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onEnableBrowserFromPrompt: () -> Unit = {},
    onBrowserDisabledPromptShown: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onShutdown: () -> Unit = {}
) {
    val downloadingItems by viewModel.downloadingItems.collectAsState()
    val finishedItems by viewModel.finishedItems.collectAsState()
    val filterState by viewModel.filterState.collectAsState()
    val activeSpeedBytesPerSec by viewModel.activeSpeedBytesPerSec.collectAsState()
    val hasRunningDownloads by viewModel.hasRunningDownloads.collectAsState()
    val freeStorageBytes by viewModel.freeStorageBytes.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val reduceAnimations = rememberReduceAnimations()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenHeightDp = configuration.screenHeightDp.dp
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }

    val dockMorph = remember { Animatable(0f) }
    val dockSquashAnim = remember { Animatable(1f) }
    var morphAnimJob by remember { mutableStateOf<Job?>(null) }
    var dragSnapJob by remember { mutableStateOf<Job?>(null) }
    var sheetActive by remember { mutableStateOf(false) }
    var sheetContentMounted by remember { mutableStateOf(false) }
    var sheetItemsVisible by remember { mutableStateOf(false) }
    var isDraggingPastTop by remember { mutableStateOf(false) }
    var crossedSnapHaptic by remember { mutableStateOf(false) }
    var measuredSheetHeightPx by remember { mutableFloatStateOf(0f) }
    val pasteInteraction = remember { MutableInteractionSource() }
    val isDockPressed by pasteInteraction.collectIsPressedAsState()
    val dockPressScale by animateFloatAsState(
        targetValue = if (isDockPressed && !sheetActive) 0.97f else 1f,
        animationSpec = if (reduceAnimations) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessHigh
        ),
        label = "dockPressSquish"
    )
    var addSheetInitialUrl by remember { mutableStateOf<String?>(null) }
    var clipboardFetchToken by remember { mutableLongStateOf(0L) }
    var searchOpen by remember { mutableStateOf(false) }
    val searchMorph = remember { Animatable(0f) }
    var searchAnimJob by remember { mutableStateOf<Job?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val openSearch: () -> Unit = {
        searchAnimJob?.cancel()
        val wasOpen = searchOpen
        searchOpen = true
        if (!wasOpen) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        searchAnimJob = scope.launch {
            if (reduceAnimations) {
                searchMorph.snapTo(1f)
            } else {
                searchMorph.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f)
                )
            }
        }
    }
    val closeSearch: () -> Unit = {
        searchAnimJob?.cancel()
        searchOpen = false
        focusManager.clearFocus()
        keyboardController?.hide()
        viewModel.setSearchQuery("")
        searchAnimJob = scope.launch {
            if (reduceAnimations) {
                searchMorph.snapTo(0f)
            } else {
                searchMorph.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 540f)
                )
            }
        }
    }
    var detailsDownloadId by remember { mutableStateOf<UUID?>(null) }
    val detailsMorph = remember { Animatable(0f) }
    var detailsAnimJob by remember { mutableStateOf<Job?>(null) }
    var activeMorphSource by remember { mutableStateOf<ReceiptMorphSource?>(null) }
    var detailDockState by remember { mutableStateOf<DetailDockState?>(null) }
    val rowBoundsMap = remember { mutableMapOf<UUID, Rect>() }
    var deleteTargets by remember { mutableStateOf<List<DownloadInfo>?>(null) }
    var multiSelectActive by remember { mutableStateOf(false) }
    var showQuitDialog by remember { mutableStateOf(false) }
    var showEnableBrowserDialog by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val inSelectionMode = multiSelectActive || selectedIds.isNotEmpty()
    val isDetailsOpen = detailsDownloadId != null
    val easeOutEasing = remember { CubicBezierEasing(0f, 0f, 0.2f, 1f) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val collapseRangePx = with(density) { 80.dp.toPx() }
    val canScrollList by remember(gridView) {
        derivedStateOf {
            if (gridView) {
                gridState.canScrollForward ||
                    gridState.firstVisibleItemIndex > 0 ||
                    gridState.firstVisibleItemScrollOffset > 0
            } else {
                listState.canScrollForward ||
                    listState.firstVisibleItemIndex > 0 ||
                    listState.firstVisibleItemScrollOffset > 0
            }
        }
    }
    val headerCollapseProvider: () -> Float = {
        if (isLandscape || !canScrollList || collapseRangePx <= 0f) {
            0f
        } else if (gridView) {
            if (gridState.firstVisibleItemIndex > 0) 1f
            else (gridState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        } else if (listState.firstVisibleItemIndex > 0) {
            1f
        } else {
            (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }
    var dockCollapsed by remember { mutableStateOf(false) }
    LaunchedEffect(listState, gridState, gridView, canScrollList, isLandscape) {
        if (isLandscape || !canScrollList) {
            dockCollapsed = false
            return@LaunchedEffect
        }
        var prevIndex = if (gridView) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
        var prevOffset = if (gridView) gridState.firstVisibleItemScrollOffset else listState.firstVisibleItemScrollOffset
        snapshotFlow {
            if (gridView) {
                gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            } else {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }
        }
            .collect { (idx, off) ->
                val delta = (idx - prevIndex) * 10000 + (off - prevOffset)
                if (idx == 0 && off <= 8) {
                    dockCollapsed = false
                } else if (delta > 6) {
                    dockCollapsed = true
                } else if (delta < -6) {
                    dockCollapsed = false
                }
                prevIndex = idx
                prevOffset = off
            }
    }
    val dockShrink by animateFloatAsState(
        targetValue = if (dockCollapsed && !sheetActive && canScrollList) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = easeOutEasing),
        label = "dockShrink"
    )

    val updateMorphThresholds: (Float, Boolean) -> Unit = { p, fromDrag ->
        if (fromDrag) {
            val nowAbove = p >= DockMorphMath.SNAP_THRESHOLD
            if (nowAbove != crossedSnapHaptic) {
                crossedSnapHaptic = nowAbove
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        val shouldShowItems = sheetContentMounted && p >= DockMorphMath.ITEMS_REVEAL_THRESHOLD
        if (shouldShowItems != sheetItemsVisible) {
            sheetItemsVisible = shouldShowItems
        }
    }

    val snapDockMorph: (Float) -> Unit = { target ->
        morphAnimJob?.cancel()
        dragSnapJob?.cancel()
        isDraggingPastTop = target > 1f
        updateMorphThresholds(target, true)
        dragSnapJob = scope.launch { dockMorph.snapTo(target) }
    }

    val animateOpenSheet: (Float) -> Unit = { initialVelocity ->
        morphAnimJob?.cancel()
        dragSnapJob?.cancel()
        isDraggingPastTop = false
        sheetActive = true
        sheetContentMounted = true
        if (reduceAnimations) {
            sheetItemsVisible = true
            crossedSnapHaptic = true
            morphAnimJob = scope.launch {
                dockMorph.snapTo(1f)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else {
            if (isLandscape || dockMorph.value >= DockMorphMath.ITEMS_REVEAL_THRESHOLD) {
                sheetItemsVisible = true
            }
            morphAnimJob = scope.launch {
                dockMorph.animateTo(
                    targetValue = 1f,
                    initialVelocity = initialVelocity,
                    animationSpec = spring(
                        dampingRatio = if (isLandscape) 0.80f else 0.75f,
                        stiffness = 380f
                    )
                ) {
                    if (value >= DockMorphMath.ITEMS_REVEAL_THRESHOLD && !sheetItemsVisible) {
                        sheetItemsVisible = true
                    }
                }
                crossedSnapHaptic = true
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    val collapseAddSheetWithVelocity: (Float) -> Unit = { initialVelocity ->
        morphAnimJob?.cancel()
        dragSnapJob?.cancel()
        isDraggingPastTop = false
        focusManager.clearFocus()
        val startValue = dockMorph.value
        sheetItemsVisible = false
        if (reduceAnimations) {
            morphAnimJob = scope.launch {
                dockMorph.snapTo(0f)
                sheetActive = false
                sheetContentMounted = false
                addSheetInitialUrl = null
                crossedSnapHaptic = false
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else {
            morphAnimJob = scope.launch {
                if (!isLandscape && startValue > 0.75f) {
                    delay(85L)
                }
                dockMorph.animateTo(
                    targetValue = 0f,
                    initialVelocity = initialVelocity,
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 520f)
                )
                sheetActive = false
                sheetContentMounted = false
                addSheetInitialUrl = null
                crossedSnapHaptic = false
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (!isLandscape) {
                    dockSquashAnim.animateTo(
                        targetValue = 0.94f,
                        animationSpec = tween(durationMillis = 55)
                    )
                    dockSquashAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 550f)
                    )
                }
            }
        }
    }

    LaunchedEffect(clipboardFetchToken) {
        if (clipboardFetchToken > 0L && pasteLinkAutoPaste) {
            val clipUrl = withContext(Dispatchers.IO) { readClipboardHttpUrl(context) }
            if (sheetActive && addSheetInitialUrl.isNullOrBlank() && !clipUrl.isNullOrBlank()) {
                addSheetInitialUrl = clipUrl
            }
        }
    }

    val expandAddSheet: (String?) -> Unit = { initialUrl ->
        addSheetInitialUrl = initialUrl
        animateOpenSheet(0f)
    }
    val collapseAddSheet: () -> Unit = {
        collapseAddSheetWithVelocity(0f)
    }

    val openDetails: (InfoAndPieces, Boolean) -> Unit = { item, completed ->
        morphAnimJob?.cancel()
        dragSnapJob?.cancel()
        if (sheetActive || dockMorph.value > 0.001f) {
            sheetActive = false
            sheetContentMounted = false
            sheetItemsVisible = false
            scope.launch { dockMorph.snapTo(0f) }
        }
        val bounds = rowBoundsMap[item.info.id] ?: Rect(
            left = with(density) { 16.dp.toPx() },
            top = with(density) { 180.dp.toPx() },
            right = screenWidthPx - with(density) { 16.dp.toPx() },
            bottom = with(density) { 264.dp.toPx() }
        )
        activeMorphSource = ReceiptMorphSource(
            id = item.info.id,
            boundsInRoot = bounds,
            fileName = item.info.fileName,
            isCompleted = completed,
            progressFraction = item.progressFraction,
            downloadedBytes = item.downloadedBytes,
            totalBytes = item.info.totalBytes,
            mimeType = item.info.mimeType,
            dateAdded = item.info.dateAdded,
            url = item.info.url
        )
        detailsDownloadId = item.info.id
        detailsAnimJob?.cancel()
        detailsAnimJob = scope.launch {
            if (reduceAnimations) {
                detailsMorph.snapTo(1f)
            } else {
                detailsMorph.animateTo(1f, ReceiptSpringOpen)
            }
        }
    }
    val closeDetails: () -> Unit = {
        detailsAnimJob?.cancel()
        detailsAnimJob = scope.launch {
            if (reduceAnimations) {
                detailsMorph.snapTo(0f)
            } else {
                detailsMorph.animateTo(0f, ReceiptSpringClose)
            }
            detailsDownloadId = null
            activeMorphSource = null
            detailDockState = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshFreeStorage()
    }

    LaunchedEffect(finishedItems.isEmpty()) {
        if (finishedItems.isEmpty() && multiSelectActive) {
            multiSelectActive = false
            viewModel.clearSelection()
        }
    }

    LaunchedEffect(pendingExternalUrl) {
        if (!pendingExternalUrl.isNullOrBlank()) {
            expandAddSheet(pendingExternalUrl)
            onExternalUrlConsumed()
        }
    }

    LaunchedEffect(openAddDownloadTrigger) {
        if (openAddDownloadTrigger > 0) {
            expandAddSheet(null)
            onAddDownloadTriggerConsumed()
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDarkTheme) Color.Black else Color(0xFF0A0A0A))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val hasLocalBackAction = !isDetailsOpen && (
                sheetActive ||
                    searchOpen ||
                    filterState.query.isNotEmpty() ||
                    inSelectionMode ||
                    (!showQuitDialog && !showEnableBrowserDialog)
                )
            PredictiveBackHandler(enabled = hasLocalBackAction) { progress ->
                if (sheetActive) {
                    try {
                        morphAnimJob?.cancel()
                        dragSnapJob?.cancel()
                        progress.collect { backEvent ->
                            val next = (1f - backEvent.progress).coerceIn(0f, 1f)
                            updateMorphThresholds(next, true)
                            dockMorph.snapTo(next)
                        }
                        collapseAddSheetWithVelocity(-2.2f)
                    } catch (_: CancellationException) {
                        animateOpenSheet(0f)
                    }
                } else if (searchOpen || filterState.query.isNotEmpty()) {
                    try {
                        searchAnimJob?.cancel()
                        progress.collect { backEvent ->
                            searchMorph.snapTo((1f - backEvent.progress).coerceIn(0f, 1f))
                        }
                        closeSearch()
                    } catch (_: CancellationException) {
                        openSearch()
                    }
                } else {
                    try {
                        progress.collect { }
                        when {
                            inSelectionMode -> {
                                multiSelectActive = false
                                viewModel.clearSelection()
                            }
                            !showQuitDialog && !showEnableBrowserDialog -> {
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastBackPressMs <= DOUBLE_BACK_WINDOW_MS) {
                                    lastBackPressMs = 0L
                                    showQuitDialog = true
                                } else {
                                    lastBackPressMs = now
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        // Gesture cancelled; keep current screen state unchanged.
                    }
                }
            }

            val headerBlock: @Composable () -> Unit = {
                FluidStatsHeader(
                    hasRunningDownloads = hasRunningDownloads,
                    activeSpeedBytesPerSec = activeSpeedBytesPerSec,
                    freeStorageBytes = freeStorageBytes,
                    searchOpen = searchOpen,
                    query = filterState.query,
                    searchMorphProvider = { searchMorph.value },
                    collapseProgressProvider = headerCollapseProvider,
                    reduceAnimations = reduceAnimations,
                    onOpenSearch = openSearch,
                    onCloseSearch = closeSearch,
                    onQueryChange = viewModel::setSearchQuery,
                    onOpenSettings = {
                        morphAnimJob?.cancel()
                        dragSnapJob?.cancel()
                        sheetActive = false
                        sheetContentMounted = false
                        sheetItemsVisible = false
                        scope.launch { dockMorph.snapTo(0f) }
                        onOpenSettings()
                    }
                )
            }

            val itemsBottomPadding = if (isLandscape) 28.dp else 114.dp
            val downloadsPane: @Composable (Modifier) -> Unit = { paneModifier ->
                if (gridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isLandscape) 3 else 2),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = paneModifier
                            .fillMaxSize()
                            .appleRubberBandOverscroll(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = itemsBottomPadding
                        )
                    ) {
                        if (downloadingItems.isNotEmpty()) {
                            item(
                                key = "downloading_header_grid",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "section_header"
                            ) {
                                Box(modifier = Modifier.animateItem()) {
                                    DownloadingSectionHeader(
                                        hasRunning = hasRunningDownloads,
                                        onPauseAll = viewModel::pauseAll,
                                        onResumeAll = viewModel::resumeAll
                                    )
                                }
                            }
                            gridItemsIndexed(
                                items = downloadingItems,
                                key = { _, item -> "dl_${item.info.id}" },
                                contentType = { _, _ -> "downloading_grid" }
                            ) { _, item ->
                                val rowInteraction = remember { MutableInteractionSource() }
                                val isRowPressed by rowInteraction.collectIsPressedAsState()
                                val rowPressScale by animateFloatAsState(
                                    targetValue = if (isRowPressed && !isDetailsOpen) 0.97f else 1f,
                                    animationSpec = if (reduceAnimations) snap() else spring(
                                        dampingRatio = 0.72f,
                                        stiffness = Spring.StiffnessHigh
                                    ),
                                    label = "dlGridPress"
                                )
                                DownloadRowCard(
                                    modifier = Modifier
                                        .animateItem()
                                        .onGloballyPositioned { coords ->
                                            rowBoundsMap[item.info.id] = coords.boundsInRoot()
                                        }
                                        .graphicsLayer {
                                            scaleX = rowPressScale
                                            scaleY = rowPressScale
                                            val isHidden = detailsDownloadId == item.info.id && detailsMorph.value > 0.02f
                                            alpha = if (isHidden) 0f else 1f
                                        }
                                ) {
                                    ActiveDownloadGridTile(
                                        item = item,
                                        showThumbnails = showThumbnails,
                                        interactionSource = rowInteraction,
                                        onClick = { openDetails(item, false) },
                                        onSmartAction = {
                                            if (StatusCode.isStatusError(item.info.statusCode)) {
                                                viewModel.retryDownload(item.info)
                                            } else {
                                                viewModel.togglePauseResume(item.info)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (finishedItems.isNotEmpty()) {
                            item(
                                key = "downloads_header_grid",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "section_header"
                            ) {
                                Box(
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(top = if (downloadingItems.isNotEmpty()) 12.dp else 0.dp)
                                ) {
                                    DownloadsSectionHeader(
                                        inSelectionMode = inSelectionMode,
                                        selectedCount = selectedIds.size,
                                        onToggleSelectionMode = {
                                            if (inSelectionMode) {
                                                multiSelectActive = false
                                                viewModel.clearSelection()
                                            } else {
                                                multiSelectActive = true
                                            }
                                        },
                                        onSelectAll = { viewModel.selectAll(DownloadTab.FINISHED) },
                                        onShareSelected = {
                                            val targets = finishedItems
                                                .filter { it.info.id in selectedIds }
                                                .map { it.info }
                                            if (targets.isNotEmpty()) {
                                                shareDownloadedFiles(context, viewModel, targets)
                                            }
                                        },
                                        onDeleteSelected = {
                                            val targets = finishedItems
                                                .filter { it.info.id in selectedIds }
                                                .map { it.info }
                                            if (targets.isNotEmpty()) {
                                                deleteTargets = targets
                                            }
                                        }
                                    )
                                }
                            }
                            gridItemsIndexed(
                                items = finishedItems,
                                key = { _, item -> "fin_${item.info.id}" },
                                contentType = { _, _ -> "finished_grid" }
                            ) { _, item ->
                                val isSelected = item.info.id in selectedIds
                                val rowInteraction = remember { MutableInteractionSource() }
                                val isRowPressed by rowInteraction.collectIsPressedAsState()
                                val rowPressScale by animateFloatAsState(
                                    targetValue = if (isRowPressed && !isDetailsOpen) 0.97f else 1f,
                                    animationSpec = if (reduceAnimations) snap() else spring(
                                        dampingRatio = 0.72f,
                                        stiffness = Spring.StiffnessHigh
                                    ),
                                    label = "finGridPress"
                                )
                                DownloadRowCard(
                                    modifier = Modifier
                                        .animateItem()
                                        .onGloballyPositioned { coords ->
                                            rowBoundsMap[item.info.id] = coords.boundsInRoot()
                                        }
                                        .graphicsLayer {
                                            scaleX = rowPressScale
                                            scaleY = rowPressScale
                                            val isHidden = detailsDownloadId == item.info.id && detailsMorph.value > 0.02f
                                            alpha = if (isHidden) 0f else 1f
                                        }
                                ) {
                                    FinishedDownloadGridTile(
                                        item = item,
                                        showThumbnails = showThumbnails,
                                        inSelectionMode = inSelectionMode,
                                        isSelected = isSelected,
                                        interactionSource = rowInteraction,
                                        onClick = {
                                            if (inSelectionMode) {
                                                viewModel.toggleSelection(item.info.id)
                                            } else {
                                                openDetails(item, true)
                                            }
                                        },
                                        onLongClick = {
                                            multiSelectActive = true
                                            viewModel.toggleSelection(item.info.id)
                                        }
                                    )
                                }
                            }
                        } else if (downloadingItems.isEmpty()) {
                            item(
                                key = "empty_all_grid",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "empty_state"
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 100.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.empty_finished),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = paneModifier
                            .fillMaxSize()
                            .appleRubberBandOverscroll(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = itemsBottomPadding
                        )
                    ) {
                        if (downloadingItems.isNotEmpty()) {
                            item(key = "downloading_header", contentType = "section_header") {
                                Box(
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(bottom = 10.dp)
                                ) {
                                    DownloadingSectionHeader(
                                        hasRunning = hasRunningDownloads,
                                        onPauseAll = viewModel::pauseAll,
                                        onResumeAll = viewModel::resumeAll
                                    )
                                }
                            }
                            itemsIndexed(
                                items = downloadingItems,
                                key = { _, item -> "dl_${item.info.id}" },
                                contentType = { _, _ -> "downloading_row" }
                            ) { index, item ->
                                val rowInteraction = remember { MutableInteractionSource() }
                                val isRowPressed by rowInteraction.collectIsPressedAsState()
                                val rowPressScale by animateFloatAsState(
                                    targetValue = if (isRowPressed && !isDetailsOpen) 0.97f else 1f,
                                    animationSpec = if (reduceAnimations) snap() else spring(
                                        dampingRatio = 0.72f,
                                        stiffness = Spring.StiffnessHigh
                                    ),
                                    label = "dlRowPress"
                                )
                                DownloadRowCard(
                                    modifier = Modifier
                                        .animateItem()
                                        .onGloballyPositioned { coords ->
                                            rowBoundsMap[item.info.id] = coords.boundsInRoot()
                                        }
                                        .graphicsLayer {
                                            scaleX = rowPressScale
                                            scaleY = rowPressScale
                                            val isHidden = detailsDownloadId == item.info.id && detailsMorph.value > 0.02f
                                            alpha = if (isHidden) 0f else 1f
                                        }
                                        .padding(bottom = if (index < downloadingItems.lastIndex) 10.dp else 0.dp)
                                ) {
                                    ActiveDownloadRow(
                                        item = item,
                                        showThumbnails = showThumbnails,
                                        interactionSource = rowInteraction,
                                        onClick = { openDetails(item, false) },
                                        onSmartAction = {
                                            if (StatusCode.isStatusError(item.info.statusCode)) {
                                                viewModel.retryDownload(item.info)
                                            } else {
                                                viewModel.togglePauseResume(item.info)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (finishedItems.isNotEmpty()) {
                            item(key = "downloads_header", contentType = "section_header") {
                                Box(
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(
                                            top = if (downloadingItems.isNotEmpty()) 22.dp else 0.dp,
                                            bottom = 10.dp
                                        )
                                ) {
                                    DownloadsSectionHeader(
                                        inSelectionMode = inSelectionMode,
                                        selectedCount = selectedIds.size,
                                        onToggleSelectionMode = {
                                            if (inSelectionMode) {
                                                multiSelectActive = false
                                                viewModel.clearSelection()
                                            } else {
                                                multiSelectActive = true
                                            }
                                        },
                                        onSelectAll = { viewModel.selectAll(DownloadTab.FINISHED) },
                                        onShareSelected = {
                                            val targets = finishedItems
                                                .filter { it.info.id in selectedIds }
                                                .map { it.info }
                                            if (targets.isNotEmpty()) {
                                                shareDownloadedFiles(context, viewModel, targets)
                                            }
                                        },
                                        onDeleteSelected = {
                                            val targets = finishedItems
                                                .filter { it.info.id in selectedIds }
                                                .map { it.info }
                                            if (targets.isNotEmpty()) {
                                                deleteTargets = targets
                                            }
                                        }
                                    )
                                }
                            }
                            itemsIndexed(
                                items = finishedItems,
                                key = { _, item -> "fin_${item.info.id}" },
                                contentType = { _, _ -> "finished_row" }
                            ) { index, item ->
                                val isSelected = item.info.id in selectedIds
                                val rowInteraction = remember { MutableInteractionSource() }
                                val isRowPressed by rowInteraction.collectIsPressedAsState()
                                val rowPressScale by animateFloatAsState(
                                    targetValue = if (isRowPressed && !isDetailsOpen) 0.97f else 1f,
                                    animationSpec = if (reduceAnimations) snap() else spring(
                                        dampingRatio = 0.72f,
                                        stiffness = Spring.StiffnessHigh
                                    ),
                                    label = "finRowPress"
                                )
                                DownloadRowCard(
                                    modifier = Modifier
                                        .animateItem()
                                        .onGloballyPositioned { coords ->
                                            rowBoundsMap[item.info.id] = coords.boundsInRoot()
                                        }
                                        .graphicsLayer {
                                            scaleX = rowPressScale
                                            scaleY = rowPressScale
                                            val isHidden = detailsDownloadId == item.info.id && detailsMorph.value > 0.02f
                                            alpha = if (isHidden) 0f else 1f
                                        }
                                        .padding(bottom = if (index < finishedItems.lastIndex) 10.dp else 0.dp)
                                ) {
                                    FinishedDownloadRow(
                                        item = item,
                                        showThumbnails = showThumbnails,
                                        inSelectionMode = inSelectionMode,
                                        isSelected = isSelected,
                                        interactionSource = rowInteraction,
                                        onClick = {
                                            if (inSelectionMode) {
                                                viewModel.toggleSelection(item.info.id)
                                            } else {
                                                openDetails(item, true)
                                            }
                                        },
                                        onLongClick = {
                                            multiSelectActive = true
                                            viewModel.toggleSelection(item.info.id)
                                        }
                                    )
                                }
                            }
                        } else if (downloadingItems.isEmpty()) {
                            item(key = "empty_all", contentType = "empty_state") {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 132.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.empty_finished),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLandscape) {
                val sideDockBg = if (isDarkTheme) Color.White else Color.Black
                val sideDockFg = if (isDarkTheme) Color.Black else Color.White
                val sideCircleBg = if (isDarkTheme) Color.Black else Color.White
                val sideIconBase = if (isDarkTheme) Color.White else Color.Black
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = maxOf(dockMorph.value.coerceIn(0f, 1f), detailsMorph.value.coerceIn(0f, 1f))
                            val homeScale = 1f - 0.05f * p
                            scaleX = homeScale
                            scaleY = homeScale
                            shape = if (p > 0.005f) RoundedCornerShape(28.dp * p) else RectangleShape
                            clip = p > 0.005f
                        }
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                ) {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .width(300.dp)
                            .fillMaxHeight()
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp)
                    ) {
                        headerBlock()
                        // Fixed landscape dock panel directly below the storage header
                        Surface(
                            shape = CircleShape,
                            color = sideDockBg,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable {
                                        expandAddSheet(null)
                                        if (pasteLinkAutoPaste) {
                                            clipboardFetchToken = SystemClock.elapsedRealtime()
                                        }
                                    }
                                    .padding(start = 20.dp, end = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = sideDockFg,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.paste_link),
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = sideDockFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(sideCircleBg)
                                        .bounceClickable(shape = CircleShape) {
                                            if (!hideBrowserIcon) {
                                                onOpenBrowser()
                                            } else if (browserDisabledPromptCount < 2) {
                                                onBrowserDisabledPromptShown()
                                                showEnableBrowserDialog = true
                                            }
                                        }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_tab_browser),
                                        contentDescription = stringResource(R.string.browser),
                                        tint = if (hideBrowserIcon) sideIconBase.copy(alpha = 0.34f) else sideIconBase,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                    downloadsPane(
                        Modifier
                            .weight(1f)
                            .navigationBarsPadding()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = maxOf(dockMorph.value.coerceIn(0f, 1f), detailsMorph.value.coerceIn(0f, 1f))
                            val homeScale = 1f - 0.05f * p
                            scaleX = homeScale
                            scaleY = homeScale
                            shape = if (p > 0.005f) RoundedCornerShape(28.dp * p) else RectangleShape
                            clip = p > 0.005f
                        }
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                ) {
                    headerBlock()
                    downloadsPane(Modifier.weight(1f))
                }
            }
        }

        // Detail screen renders above Home with its own solid #000 touch-blocking backdrop.
        val currentSource = activeMorphSource
        if (detailsDownloadId != null && currentSource != null) {
            val detailsViewModel: DownloadDetailsViewModel = viewModel()
            DownloadDetailsScreen(
                viewModel = detailsViewModel,
                source = currentSource,
                morphProgressProvider = { detailsMorph.value },
                reduceAnimations = reduceAnimations,
                onDockStateChanged = { detailDockState = it },
                onOpenFile = { info -> openFinishedDownload(context, viewModel, info) },
                onDeleteDownload = { info -> viewModel.deleteDownloads(listOf(info), withFile = true) },
                onPredictiveBackProgress = { backProgress ->
                    detailsAnimJob?.cancel()
                    scope.launch { detailsMorph.snapTo((1f - backProgress).coerceIn(0f, 1f)) }
                },
                onPredictiveBackCommit = closeDetails,
                onPredictiveBackCancel = {
                    detailsAnimJob?.cancel()
                    detailsAnimJob = scope.launch {
                        if (reduceAnimations) detailsMorph.snapTo(1f)
                        else detailsMorph.animateTo(1f, ReceiptSpringOpen)
                    }
                },
                onDismiss = closeDetails
            )
        }

        // Single unified morphing dock shared by Home ("Paste link" + compass),
        // Add Download sheet, and both Detail screens (Resume/Pause/Retry/Open + trash).
        run {
            val dockBg = if (isDarkTheme) Color.White else Color.Black
            val dockFg = if (isDarkTheme) Color.Black else Color.White
            val sheetBg = if (isDarkTheme) SheetMorphDarkSurface else Color.White
            val sheetFg = if (isDarkTheme) Color.White else MaterialTheme.colorScheme.onSurface
            val sheetBorderColor = MaterialTheme.colorScheme.outlineVariant

            val dockRestHeightPx = with(density) { 58.dp.toPx() }
            val dockSideMarginPx = with(density) { 20.dp.toPx() }
            val dockBottomMarginPx = with(density) { 14.dp.toPx() }
            val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
            val imeBottomPx = WindowInsets.ime.getBottom(density).toFloat()
            val effectiveBottomInsetPx = maxOf(navBarBottomPx, imeBottomPx)
            val pillRadiusPx = with(density) { 29.dp.toPx() }
            val sheetTopRadiusPx = with(density) { 28.dp.toPx() }
            val peelLiftMaxPx = with(density) { 6.dp.toPx() }
            val peelStretchMaxPx = with(density) { 8.dp.toPx() }
            val maxRubberPx = with(density) { 48.dp.toPx() }
            val overshootScalePx = with(density) { 280.dp.toPx() }
            val headroomPx = with(density) { 56.dp.toPx() }
            val headerHeightDp = 28.dp
            val headerHeightPx = with(density) { headerHeightDp.toPx() }
            val expandedMaxHeight = (screenHeightDp * 0.9f).coerceAtLeast(360.dp)
            val fallbackSheetHeightPx = with(density) { (screenHeightDp * 0.68f).coerceAtLeast(360.dp).toPx() }
            val restTopFromBottomPx = dockBottomMarginPx + navBarBottomPx + dockRestHeightPx
            val targetSheetHeightPx = (if (measuredSheetHeightPx > 120f) measuredSheetHeightPx else fallbackSheetHeightPx)
                .coerceAtLeast(restTopFromBottomPx + with(density) { 140.dp.toPx() })
            val fullDragRangePx = (targetSheetHeightPx - restTopFromBottomPx)
                .coerceAtLeast(with(density) { 180.dp.toPx() })
            val containerBoxHeightPx = targetSheetHeightPx + headroomPx
            val containerBoxHeightDp = with(density) { containerBoxHeightPx.toDp() }.coerceAtLeast(expandedMaxHeight + 56.dp)

            val morphPath = remember { Path() }
            val morphStrokePx = with(density) { 0.8.dp.toPx() }
            val addViewModel: AddDownloadViewModel = viewModel()
            val latestFullDragRangePx by rememberUpdatedState(fullDragRangePx)
            val latestAutoPaste by rememberUpdatedState(pasteLinkAutoPaste)
            val latestSheetActive by rememberUpdatedState(sheetActive)
            val latestDetailsOpen by rememberUpdatedState(isDetailsOpen)

            val browserCircleBg = if (isDarkTheme) Color.Black else Color.White
            val browserIconBase = if (isDarkTheme) Color.White else Color.Black
            val browserTint by animateColorAsState(
                targetValue = if (hideBrowserIcon) browserIconBase.copy(alpha = 0.34f) else browserIconBase,
                animationSpec = tween(220),
                label = "dockBrowserTint"
            )

            val sheetCollapseScroll = remember(fullDragRangePx) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source == NestedScrollSource.UserInput && dockMorph.value < 0.999f && available.y != 0f) {
                            val next = (dockMorph.value - available.y / fullDragRangePx).coerceIn(0f, 1.35f)
                            snapDockMorph(next)
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (source == NestedScrollSource.UserInput && available.y > 0f) {
                            val next = (dockMorph.value - available.y / fullDragRangePx).coerceIn(0f, 1.35f)
                            snapDockMorph(next)
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (dockMorph.value < 0.999f) {
                            val velP = -available.y / fullDragRangePx
                            if (dockMorph.value < 0.72f || available.y > 420f) {
                                collapseAddSheetWithVelocity(velP)
                            } else {
                                animateOpenSheet(velP)
                            }
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }

            // Dim scrim behind Add Download morph container (60% black at full sheet).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = 0.60f * dockMorph.value.coerceIn(0f, 1f)
                    }
                    .background(Color.Black)
                    .let { mod ->
                        if (sheetActive) {
                            mod.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = collapseAddSheet
                            )
                        } else {
                            mod
                        }
                    }
            )

            val currentTopInBoxPx: (Float, Float) -> Float = { rawP, boxHeightPx ->
                val p = rawP.coerceAtLeast(0f)
                val peel = DockMorphMath.peelFactor(p)
                val widthT = DockMorphMath.widthExpandFactor(p)
                val bottomT = DockMorphMath.bottomAttachFactor(p)
                val peelLift = peelLiftMaxPx * peel * (1f - bottomT)
                val peelStretch = peelStretchMaxPx * peel * (1f - widthT)
                val baseTopFromBottom = restTopFromBottomPx +
                    (targetSheetHeightPx - restTopFromBottomPx) * p.coerceIn(0f, 1f) +
                    peelLift + peelStretch
                val overPx = if (p > 1f) {
                    if (isDraggingPastTop) {
                        DockMorphMath.overDragPx(p, maxRubberPx)
                    } else {
                        (p - 1f).coerceAtMost(0.08f) * overshootScalePx
                    }
                } else {
                    0f
                }
                val bottomInset = (dockBottomMarginPx + navBarBottomPx) * (1f - bottomT) + peelLift
                val bottom = boxHeightPx - bottomInset
                (boxHeightPx - baseTopFromBottom - overPx).coerceIn(0f, bottom - dockRestHeightPx * 0.8f)
            }

            if (isLandscape && !isDetailsOpen) {
                if (sheetActive) {
                    val landscapeSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    val landscapeFallbackH = with(density) { (screenHeightDp * 0.85f).coerceAtLeast(300.dp).toPx() }
                    val landscapeDragRange = with(density) { (screenHeightDp * 0.55f).coerceAtLeast(180.dp).toPx() }
                    val latestLandscapeDragRange by rememberUpdatedState(landscapeDragRange)
                    val landscapeNestedScroll = remember(landscapeDragRange) {
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset {
                                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                                    val next = (dockMorph.value - available.y / landscapeDragRange).coerceIn(0f, 1.15f)
                                    snapDockMorph(next)
                                    return Offset(0f, available.y)
                                }
                                return Offset.Zero
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (dockMorph.value < 0.999f) {
                                    val velP = -available.y / landscapeDragRange
                                    if (dockMorph.value < 0.72f || available.y > 420f) {
                                        collapseAddSheetWithVelocity(velP)
                                    } else {
                                        animateOpenSheet(velP)
                                    }
                                    return available
                                }
                                return Velocity.Zero
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp)
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .heightIn(max = (screenHeightDp * 0.92f).coerceAtLeast(300.dp))
                            .onSizeChanged { sz ->
                                if (sheetContentMounted && sz.height > 0) measuredSheetHeightPx = sz.height.toFloat()
                            }
                            .graphicsLayer {
                                val p = dockMorph.value.coerceIn(0f, 1.08f)
                                val clamped = p.coerceIn(0f, 1f)
                                val sheetH = if (size.height > 0) size.height.toFloat() else landscapeFallbackH
                                translationY = (1f - p) * (sheetH + 40f)
                                val s = 0.96f + 0.04f * clamped
                                scaleX = s
                                scaleY = s
                                alpha = clamped
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                shape = landscapeSheetShape
                                clip = true
                            }
                            .background(sheetBg, landscapeSheetShape)
                            .drawBehind {
                                drawRoundRect(
                                    color = sheetBorderColor.copy(alpha = 0.28f),
                                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                                    style = Stroke(width = morphStrokePx)
                                )
                            }
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .pointerInput(Unit) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val velocityTracker = VelocityTracker()
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            morphAnimJob?.cancel()
                                            velocityTracker.resetTracking()
                                            velocityTracker.addPosition(down.uptimeMillis, down.position)
                                            var dragging = false
                                            val pointerId = down.id
                                            val startMorph = dockMorph.value
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                if (!change.pressed) {
                                                    if (dragging) {
                                                        val vy = velocityTracker.calculateVelocity().y
                                                        val velP = -vy / latestLandscapeDragRange
                                                        if (dockMorph.value < 0.72f || vy > 420f) {
                                                            collapseAddSheetWithVelocity(velP)
                                                        } else {
                                                            animateOpenSheet(velP)
                                                        }
                                                    }
                                                    break
                                                }
                                                val totalDy = change.position.y - down.position.y
                                                if (!dragging && abs(totalDy) > touchSlop) {
                                                    dragging = true
                                                }
                                                if (dragging) {
                                                    change.consume()
                                                    val next = (startMorph - totalDy / latestLandscapeDragRange).coerceIn(0f, 1.15f)
                                                    snapDockMorph(next)
                                                }
                                            }
                                        }
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp)
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(sheetFg.copy(alpha = 0.35f))
                                )
                            }
                            if (sheetContentMounted) {
                                AddDownloadSheetContent(
                                    viewModel = addViewModel,
                                    initialUrl = addSheetInitialUrl,
                                    onDismiss = collapseAddSheet,
                                    nestedScrollModifier = Modifier.nestedScroll(landscapeNestedScroll),
                                    itemsVisible = true,
                                    reduceAnimations = reduceAnimations,
                                    showPinnedDock = true
                                )
                            }
                        }
                    }
                }
            } else if (!isLandscape || isDetailsOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(containerBoxHeightDp)
                    .graphicsLayer {
                        val p = dockMorph.value.coerceIn(0f, 1f)
                        val pressInfluence = (1f - DockMorphMath.range(p, 0f, 0.10f))
                        val press = 1f - (1f - dockPressScale) * pressInfluence
                        val sq = dockSquashAnim.value
                        scaleX = press * (1f + (1f - sq) * 0.65f)
                        scaleY = press * sq
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .drawWithContent {
                        val p = dockMorph.value.coerceAtLeast(0f)
                        val widthT = DockMorphMath.widthExpandFactor(p)
                        val bottomT = DockMorphMath.bottomAttachFactor(p)
                        val colorT = DockMorphMath.colorFactor(p)
                        val peel = DockMorphMath.peelFactor(p)
                        val peelLift = peelLiftMaxPx * peel * (1f - bottomT)
                        val detailsT = detailsMorph.value.coerceIn(0f, 1f)
                        val shrinkEff = dockShrink * (1f - widthT) * (1f - detailsT)
                        val shrinkLeftExtra = (size.width - dockSideMarginPx * 2f - dockRestHeightPx)
                            .coerceAtLeast(0f) * shrinkEff
                        val sideInset = dockSideMarginPx * (1f - widthT)
                        val bottomInset = (dockBottomMarginPx + navBarBottomPx) * (1f - bottomT) + peelLift
                        val left = sideInset + shrinkLeftExtra
                        val right = size.width - sideInset
                        val bottom = size.height - bottomInset
                        val top = currentTopInBoxPx(p, size.height)
                        val maxR = ((bottom - top) / 2f).coerceAtMost((right - left) / 2f).coerceAtLeast(0f)
                        val topR = (pillRadiusPx + (sheetTopRadiusPx - pillRadiusPx) * widthT).coerceAtMost(maxR)
                        val botR = (pillRadiusPx * (1f - bottomT)).coerceAtMost(maxR)
                        val fillColor = DockMorphMath.containerColor(p, dockBg, sheetBg)

                        morphPath.reset()
                        morphPath.addRoundRect(
                            RoundRect(
                                left = left,
                                top = top,
                                right = right,
                                bottom = bottom,
                                topLeftCornerRadius = CornerRadius(topR, topR),
                                topRightCornerRadius = CornerRadius(topR, topR),
                                bottomLeftCornerRadius = CornerRadius(botR, botR),
                                bottomRightCornerRadius = CornerRadius(botR, botR)
                            )
                        )
                        drawPath(path = morphPath, color = fillColor)
                        if (widthT > 0.05f) {
                            drawPath(
                                path = morphPath,
                                color = sheetBorderColor.copy(alpha = 0.28f * colorT),
                                style = Stroke(width = morphStrokePx)
                            )
                        }
                        clipPath(morphPath) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                if (sheetActive) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .heightIn(max = expandedMaxHeight)
                            .onSizeChanged { sz ->
                                if (sheetContentMounted && sz.height > 0) measuredSheetHeightPx = sz.height.toFloat()
                            }
                            .graphicsLayer {
                                val containerH = with(density) { containerBoxHeightDp.toPx() }
                                val topPx = currentTopInBoxPx(dockMorph.value, containerH)
                                val currentH = size.height
                                translationY = topPx - (containerH - currentH)
                            }
                            .navigationBarsPadding()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerHeightDp)
                                .pointerInput(Unit) {
                                    val touchSlop = viewConfiguration.touchSlop
                                    val velocityTracker = VelocityTracker()
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        morphAnimJob?.cancel()
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                                        var dragging = false
                                        val pointerId = down.id
                                        val startMorph = dockMorph.value
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            if (!change.pressed) {
                                                if (dragging) {
                                                    val vy = velocityTracker.calculateVelocity().y
                                                    val velP = -vy / latestFullDragRangePx
                                                    if (dockMorph.value < 0.72f || vy > 420f) {
                                                        collapseAddSheetWithVelocity(velP)
                                                    } else {
                                                        animateOpenSheet(velP)
                                                    }
                                                }
                                                break
                                            }
                                            val totalDy = change.position.y - down.position.y
                                            if (!dragging && abs(totalDy) > touchSlop) {
                                                dragging = true
                                            }
                                            if (dragging) {
                                                change.consume()
                                                val next = (startMorph - totalDy / latestFullDragRangePx).coerceIn(0f, 1.35f)
                                                snapDockMorph(next)
                                            }
                                        }
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .width(38.dp)
                                    .height(4.dp)
                                    .graphicsLayer {
                                        alpha = DockMorphMath.smoothStep(
                                            DockMorphMath.range(dockMorph.value, 0.45f, 0.75f)
                                        )
                                    }
                                    .clip(CircleShape)
                                    .background(sheetFg.copy(alpha = 0.35f))
                            )
                        }
                        if (sheetContentMounted) {
                            AddDownloadSheetContent(
                                viewModel = addViewModel,
                                initialUrl = addSheetInitialUrl,
                                onDismiss = collapseAddSheet,
                                nestedScrollModifier = Modifier.nestedScroll(sheetCollapseScroll),
                                itemsVisible = sheetItemsVisible,
                                reduceAnimations = reduceAnimations
                            )
                        } else {
                            Spacer(
                                modifier = Modifier.height(
                                    with(density) { (targetSheetHeightPx - headerHeightPx).coerceAtLeast(180f).toDp() }
                                )
                            )
                        }
                    }
                }

                // Pinned white dock pill: "Paste link" + compass at rest, "Download" + black round X when sheet opens,
                // "Open"/"Pause"/"Resume"/"Retry" + trash when Detail opens. Lifts smoothly above IME.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .fillMaxWidth()
                        .height(58.dp)
                        .drawBehind {
                            val p = dockMorph.value.coerceIn(0f, 1f)
                            if (p > 0.05f) {
                                val alpha = DockMorphMath.smoothStep(DockMorphMath.range(p, 0.05f, 0.35f))
                                drawRoundRect(
                                    color = dockBg.copy(alpha = alpha),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                )
                            }
                        }
                        .clickable(
                            interactionSource = pasteInteraction,
                            indication = null,
                            enabled = true,
                            onClick = {
                                if (isDetailsOpen) {
                                    detailDockState?.onPrimaryClick?.invoke()
                                } else if (sheetActive && dockMorph.value >= 0.5f) {
                                    addViewModel.submitDownload(onSuccess = collapseAddSheet)
                                } else if (!sheetActive) {
                                    expandAddSheet(null)
                                    if (pasteLinkAutoPaste) {
                                        clipboardFetchToken = SystemClock.elapsedRealtime()
                                    }
                                }
                            }
                        )
                        .pointerInput(Unit) {
                            val touchSlop = viewConfiguration.touchSlop
                            val velocityTracker = VelocityTracker()
                            awaitEachGesture {
                                // Always suspend on awaitFirstDown BEFORE any early return to avoid a 100%-CPU spin loop ANR.
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                if ((latestSheetActive && dockMorph.value > 0.6f) || latestDetailsOpen) return@awaitEachGesture
                                velocityTracker.resetTracking()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)
                                var draggingUp = false
                                val pointerId = down.id
                                val startMorph = dockMorph.value
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    if (!change.pressed) {
                                        if (draggingUp) {
                                            change.consume()
                                            val vy = velocityTracker.calculateVelocity().y
                                            val velP = -vy / latestFullDragRangePx
                                            if (dockMorph.value >= DockMorphMath.SNAP_THRESHOLD || vy < -400f) {
                                                animateOpenSheet(velP)
                                            } else {
                                                collapseAddSheetWithVelocity(velP)
                                            }
                                        }
                                        break
                                    }
                                    val totalDx = change.position.x - down.position.x
                                    val totalDy = change.position.y - down.position.y
                                    if (!draggingUp) {
                                        if (totalDy < -touchSlop && abs(totalDy) > abs(totalDx) * 1.15f) {
                                            draggingUp = true
                                            morphAnimJob?.cancel()
                                            if (!latestSheetActive) {
                                                sheetActive = true
                                                if (latestAutoPaste) {
                                                    clipboardFetchToken = SystemClock.elapsedRealtime()
                                                }
                                            }
                                            change.consume()
                                        }
                                    } else {
                                        change.consume()
                                        val next = (startMorph - totalDy / latestFullDragRangePx).coerceIn(0f, 1.35f)
                                        snapDockMorph(next)
                                    }
                                }
                            }
                        }
                )

                val labelStartExtraPx = with(density) { 20.dp.toPx() }
                val iconButtonSizePx = with(density) { 46.dp.toPx() }
                val linkCompactSizePx = with(density) { 20.dp.toPx() }
                val dockRightInnerPadPx = with(density) { 6.dp.toPx() }
                val containerHeightPxForLayout = with(density) { containerBoxHeightDp.toPx() }

                MorphingPasteLinkLabel(
                    progressProvider = { dockMorph.value },
                    detailsProgressProvider = { detailsMorph.value },
                    shrinkProvider = { dockShrink },
                    detailDockState = detailDockState,
                    dockFg = dockFg,
                    screenWidthPx = screenWidthPx,
                    dockSideMarginPx = dockSideMarginPx,
                    dockBottomMarginPx = dockBottomMarginPx,
                    bottomInsetPx = effectiveBottomInsetPx,
                    dockRestHeightPx = dockRestHeightPx,
                    labelStartExtraPx = labelStartExtraPx,
                    linkCompactSizePx = linkCompactSizePx,
                    containerHeightPx = containerHeightPxForLayout
                )

                MorphingBrowserCloseButton(
                    progressProvider = { dockMorph.value },
                    detailsProgressProvider = { detailsMorph.value },
                    shrinkProvider = { dockShrink },
                    browserCircleBg = browserCircleBg,
                    browserTint = browserTint,
                    deleteTint = if (isDarkTheme) Color.White else Color.Black,
                    screenWidthPx = screenWidthPx,
                    dockSideMarginPx = dockSideMarginPx,
                    dockRightInnerPadPx = dockRightInnerPadPx,
                    dockBottomMarginPx = dockBottomMarginPx,
                    bottomInsetPx = effectiveBottomInsetPx,
                    dockRestHeightPx = dockRestHeightPx,
                    iconButtonSizePx = iconButtonSizePx,
                    containerHeightPx = containerHeightPxForLayout,
                    onClick = {
                        if (isDetailsOpen) {
                            detailDockState?.onDeleteClick?.invoke()
                        } else if (sheetActive) {
                            collapseAddSheet()
                        } else if (!hideBrowserIcon) {
                            onOpenBrowser()
                        } else if (browserDisabledPromptCount < 2) {
                            onBrowserDisabledPromptShown()
                            showEnableBrowserDialog = true
                        }
                    }
                )
            }
            }
        }
    }

    deleteTargets?.let { targets ->
        DeleteConfirmationDialog(
            count = targets.size,
            onDismiss = { deleteTargets = null },
            onConfirm = { deleteFile ->
                viewModel.deleteDownloads(targets, deleteFile)
                multiSelectActive = false
                deleteTargets = null
            }
        )
    }

    if (showEnableBrowserDialog) {
        AlertDialog(
            onDismissRequest = { showEnableBrowserDialog = false },
            title = { Text(stringResource(R.string.enable_browser_title)) },
            text = { Text(stringResource(R.string.enable_browser_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEnableBrowserDialog = false
                        onEnableBrowserFromPrompt()
                    }
                ) {
                    Text(stringResource(R.string.enable_browser_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableBrowserDialog = false }) {
                    Text(stringResource(R.string.not_now))
                }
            }
        )
    }

    if (showQuitDialog) {
        AlertDialog(
            onDismissRequest = { showQuitDialog = false },
            title = { Text(stringResource(R.string.quit_confirm_title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showQuitDialog = false
                        viewModel.shutdownApp()
                        onShutdown()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.yes_shutdown),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuitDialog = false }) {
                    Text(stringResource(R.string.no))
                }
            }
        )
    }
}

@Composable
private fun FluidStatsHeader(
    hasRunningDownloads: Boolean,
    activeSpeedBytesPerSec: Long,
    freeStorageBytes: Long,
    searchOpen: Boolean,
    query: String,
    searchMorphProvider: () -> Float,
    collapseProgressProvider: () -> Float,
    reduceAnimations: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val headerBg = if (isDarkTheme) Color.Black else MaterialTheme.colorScheme.background
    val dividerColor = if (isDarkTheme) Color(0xFF1F1F1F) else MaterialTheme.colorScheme.outlineVariant
    val pillBgColor = MaterialTheme.colorScheme.surfaceContainerLow
    val pillBorderColor = MaterialTheme.colorScheme.outlineVariant
    val showSpeedMode = hasRunningDownloads || activeSpeedBytesPerSec > 0L
    val storageSizeText = remember(freeStorageBytes, context) {
        if (freeStorageBytes >= 0L) {
            Formatter.formatFileSize(context, freeStorageBytes)
        } else {
            context.getString(R.string.not_available)
        }
    }
    val freeLabel = stringResource(R.string.storage_remaining_label)
    val speedText = remember(activeSpeedBytesPerSec, context) {
        Formatter.formatFileSize(context, activeSpeedBytesPerSec.coerceAtLeast(0L)) + "/s"
    }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val showInputReady by remember {
        derivedStateOf { searchMorphProvider() >= 0.60f }
    }
    val morphPillActive by remember {
        derivedStateOf { searchMorphProvider() > 0.01f }
    }
    var headerWidthPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(searchOpen, reduceAnimations) {
        if (!searchOpen) return@LaunchedEffect
        if (!reduceAnimations) {
            snapshotFlow { searchMorphProvider() }.first { it >= 0.68f }
        }
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val pillSidePadPx = with(density) { 16.dp.toPx() }
    val searchRestEndPx = with(density) { 56.dp.toPx() }
    val settingsEndPx = with(density) { 12.dp.toPx() }
    val iconSizePx = with(density) { 42.dp.toPx() }
    val pillMinH = with(density) { 42.dp.toPx() }
    val pillExtraH = with(density) { 2.dp.toPx() }
    val pillStrokePx = with(density) { 0.7.dp.toPx() }
    val magnifierRestCenterFromRightPx = with(density) { 77.dp.toPx() }
    val magnifierTargetCenterFromLeftPx = with(density) { 39.dp.toPx() }
    val statsSlidePx = with(density) { 32.dp.toPx() }
    val settingsSlidePx = with(density) { 56.dp.toPx() }
    val minOvershootLeftPx = with(density) { 8.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBg)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { headerWidthPx = it.width.toFloat() }
                .padding(top = 22.dp, bottom = 14.dp)
                .heightIn(min = 48.dp)
                .drawBehind {
                    val rawP = searchMorphProvider()
                    if (rawP <= 0.005f) return@drawBehind
                    val pClamped = rawP.coerceIn(0f, 1f)
                    val w = size.width
                    val h = size.height
                    val startLeft = w - searchRestEndPx - iconSizePx
                    val startRight = w - searchRestEndPx
                    val endLeft = pillSidePadPx
                    val endRight = w - pillSidePadPx
                    val left = (startLeft + (endLeft - startLeft) * rawP).coerceAtLeast(minOvershootLeftPx)
                    val right = (startRight + (endRight - startRight) * pClamped).coerceAtMost(w - settingsEndPx)
                    val pillH = pillMinH + pillExtraH * pClamped
                    val top = (h - pillH) / 2f
                    val radius = pillH / 2f
                    val fillAlpha = (pClamped / 0.28f).coerceIn(0f, 1f)

                    drawRoundRect(
                        color = pillBgColor.copy(alpha = fillAlpha),
                        topLeft = Offset(left, top),
                        size = androidx.compose.ui.geometry.Size((right - left).coerceAtLeast(0f), pillH),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawRoundRect(
                        color = pillBorderColor.copy(alpha = 0.55f * fillAlpha),
                        topLeft = Offset(left, top),
                        size = androidx.compose.ui.geometry.Size((right - left).coerceAtLeast(0f), pillH),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = pillStrokePx)
                    )
                }
        ) {
            // Storage / speed headline slides left and fades out during search morph.
            AnimatedContent(
                targetState = showSpeedMode,
                transitionSpec = {
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(220, easing = FastOutSlowInEasing)) { height -> height / 3 } +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { height -> -height / 3 }
                        )
                },
                label = "headerSpeedStorageSwitch",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 108.dp)
                    .graphicsLayer {
                        val p = searchMorphProvider().coerceIn(0f, 1f)
                        translationX = -statsSlidePx * p
                        alpha = (1f - p * 1.9f).coerceIn(0f, 1f)
                    }
            ) { speedActive ->
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (speedActive) speedText else storageSizeText,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 36.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.0).sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            val p = collapseProgressProvider()
                            val s = 1f - (1f - 20f / 36f) * p
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                    )
                    if (freeStorageBytes >= 0L) {
                        Text(
                            text = if (speedActive) "$storageSizeText $freeLabel" else freeLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(bottom = 5.dp)
                                .graphicsLayer {
                                    val p = collapseProgressProvider()
                                    alpha = (1f - p * 2f).coerceIn(0f, 1f)
                                }
                        )
                    }
                }
            }

            // Settings icon slides off right and fades during search morph.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .size(42.dp)
                    .graphicsLayer {
                        val p = searchMorphProvider().coerceIn(0f, 1f)
                        translationX = settingsSlidePx * p
                        alpha = (1f - p * 2.0f).coerceIn(0f, 1f)
                    }
                    .bounceClickable(
                        enabled = !searchOpen && !morphPillActive,
                        shape = CircleShape,
                        onClick = onOpenSettings
                    )
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sliders_two),
                    contentDescription = stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(23.dp)
                )
            }

            // Search input field (placeholder fades in at 60%, then cursor & keyboard appear).
            if (searchOpen || morphPillActive) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 56.dp, end = 60.dp)
                        .height(44.dp)
                        .graphicsLayer {
                            val p = searchMorphProvider().coerceIn(0f, 1f)
                            alpha = ((p - 0.60f) / 0.30f).coerceIn(0f, 1f)
                        }
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_downloads),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        enabled = searchOpen,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
            }

            // Close X rotates in on the right side of the expanded pill.
            if (searchOpen || morphPillActive) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 22.dp)
                        .size(32.dp)
                        .graphicsLayer {
                            val p = searchMorphProvider().coerceIn(0f, 1f)
                            val t = ((p - 0.35f) / 0.55f).coerceIn(0f, 1f)
                            alpha = t
                            rotationZ = -90f * (1f - t)
                            val s = 0.6f + 0.4f * t
                            scaleX = s
                            scaleY = s
                        }
                        .bounceClickable(
                            enabled = showInputReady || searchOpen,
                            shape = CircleShape
                        ) {
                            if (query.isNotEmpty()) onQueryChange("") else onCloseSearch()
                        }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Single magnifier icon glides from exact search button position to pill's left edge with a small tilt.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val rawP = searchMorphProvider()
                        val w = if (headerWidthPx > 0f) headerWidthPx else 1080f
                        val startCenterX = w - magnifierRestCenterFromRightPx
                        val endCenterX = magnifierTargetCenterFromLeftPx
                        val centerX = (startCenterX + (endCenterX - startCenterX) * rawP)
                            .coerceAtLeast(endCenterX - with(density) { 6.dp.toPx() })
                        IntOffset((centerX - iconSizePx / 2f).roundToInt(), 0)
                    }
                    .size(42.dp)
                    .graphicsLayer {
                        val p = searchMorphProvider().coerceIn(0f, 1f)
                        rotationZ = -16f * sin(p * PI).toFloat()
                        val s = 1f - (1f - 18f / 22f) * p
                        scaleX = s
                        scaleY = s
                    }
                    .bounceClickable(
                        enabled = !searchOpen,
                        shape = CircleShape,
                        onClick = onOpenSearch
                    )
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.search),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .graphicsLayer {
                    val p = collapseProgressProvider()
                    alpha = ((p - 0.85f) / 0.15f).coerceIn(0f, 1f)
                }
                .background(dividerColor)
        )
    }
}

@Composable
private fun DownloadingSectionHeader(
    hasRunning: Boolean,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.section_downloading),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            thickness = 0.7.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.bounceClickable(shape = CircleShape) {
                if (hasRunning) onPauseAll() else onResumeAll()
            }
        ) {
            AnimatedContent(
                targetState = hasRunning,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.9f))
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "pauseResumeAllToggle"
            ) { running ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Icon(
                        painter = painterResource(if (running) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(if (running) R.string.pause_all else R.string.resume_all),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadsSectionHeader(
    inSelectionMode: Boolean,
    selectedCount: Int,
    onToggleSelectionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = if (inSelectionMode) {
                    stringResource(R.string.selected_count, selectedCount)
                } else {
                    stringResource(R.string.section_downloads)
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = if (inSelectionMode) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedVisibility(
                visible = inSelectionMode,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.85f),
                exit = fadeOut(tween(110))
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.bounceClickable(shape = CircleShape, onClick = onToggleSelectionMode)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.cancel),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = inSelectionMode,
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            ),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(160))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            ) {
                SelectionActionButton(
                    label = stringResource(R.string.select_all),
                    iconVector = Icons.Rounded.SelectAll,
                    enabled = true,
                    destructive = false,
                    onClick = onSelectAll,
                    modifier = Modifier.weight(1f)
                )
                SelectionActionButton(
                    label = stringResource(R.string.share_file),
                    iconRes = R.drawable.ic_share,
                    enabled = selectedCount > 0,
                    destructive = false,
                    onClick = onShareSelected,
                    modifier = Modifier.weight(1f)
                )
                SelectionActionButton(
                    label = stringResource(R.string.delete),
                    iconRes = R.drawable.ic_delete,
                    enabled = selectedCount > 0,
                    destructive = true,
                    onClick = onDeleteSelected,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SelectionActionButton(
    label: String,
    iconRes: Int? = null,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean,
    destructive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            0.7.dp,
            if (destructive && enabled) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        ),
        modifier = modifier
            .height(38.dp)
            .let { mod ->
                if (enabled) mod.bounceClickable(shape = RoundedCornerShape(14.dp), onClick = onClick)
                else mod
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            } else if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DownloadRowCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        content()
    }
}

@Composable
private fun ActiveDownloadRow(
    item: InfoAndPieces,
    showThumbnails: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    onSmartAction: () -> Unit
) {
    val context = LocalContext.current
    val info = item.info
    val isError = StatusCode.isStatusError(info.statusCode)
    val isRunningOrFetching = info.statusCode == StatusCode.STATUS_RUNNING ||
        info.statusCode == StatusCode.STATUS_FETCH_METADATA
    val smartActionState = when {
        isError -> SmartRowAction.RETRY
        isRunningOrFetching -> SmartRowAction.PAUSE
        else -> SmartRowAction.RESUME
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            DownloadItemIcon(
                info = info,
                isError = isError,
                showThumbnails = showThumbnails,
                allowThumbnail = !isRunningOrFetching && !isError
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.fileName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = formatStatusLine(context, item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isError && !info.statusMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = info.statusMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(38.dp)
                    .bounceClickable(shape = CircleShape, onClick = onSmartAction)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = smartActionState,
                        transitionSpec = {
                            (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f, animationSpec = tween(160)))
                                .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = 0.72f, animationSpec = tween(100)))
                        },
                        label = "smartRowActionIcon"
                    ) { action ->
                        val iconRes = when (action) {
                            SmartRowAction.PAUSE -> R.drawable.ic_pause
                            SmartRowAction.RESUME -> R.drawable.ic_play
                            SmartRowAction.RETRY -> R.drawable.ic_retry
                        }
                        val contentDescRes = when (action) {
                            SmartRowAction.PAUSE -> R.string.pause
                            SmartRowAction.RESUME -> R.string.resume
                            SmartRowAction.RETRY -> R.string.retry
                        }
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = stringResource(contentDescRes),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (isRunningOrFetching) {
            Spacer(modifier = Modifier.height(10.dp))
            val fraction = item.progressFraction
            if (info.statusCode == StatusCode.STATUS_RUNNING && fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 46.dp)
                        .height(3.dp)
                )
            } else {
                LinearProgressIndicator(
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 46.dp)
                        .height(3.dp)
                )
            }
        }
    }
}

private enum class SmartRowAction { PAUSE, RESUME, RETRY }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FinishedDownloadRow(
    item: InfoAndPieces,
    showThumbnails: Boolean,
    inSelectionMode: Boolean,
    isSelected: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val info = item.info
    val rowBgState = animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(160),
        label = "finishedRowBg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(rowBgState.value) }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        DownloadItemIcon(
            info = info,
            isError = false,
            showThumbnails = showThumbnails,
            allowThumbnail = true
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = info.fileName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = formatStatusLine(context, item),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        AnimatedContent(
            targetState = inSelectionMode,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(initialScale = 0.8f))
                    .togetherWith(fadeOut(tween(120)))
            },
            label = "finishedRowTrailing"
        ) { selecting ->
            if (selecting) {
                val circleBgState = animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    animationSpec = tween(150),
                    label = "selectionCircleBg"
                )
                val borderColor = MaterialTheme.colorScheme.outlineVariant
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .drawBehind {
                            drawCircle(circleBgState.value)
                            if (!isSelected) {
                                drawCircle(
                                    color = borderColor,
                                    radius = (size.minDimension - 1.5.dp.toPx()) / 2f,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                        }
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(0.dp))
            }
        }
    }
}

@Composable
private fun MorphingPasteLinkLabel(
    progressProvider: () -> Float,
    detailsProgressProvider: () -> Float,
    shrinkProvider: () -> Float,
    detailDockState: DetailDockState?,
    dockFg: Color,
    screenWidthPx: Float,
    dockSideMarginPx: Float,
    dockBottomMarginPx: Float,
    bottomInsetPx: Float,
    dockRestHeightPx: Float,
    labelStartExtraPx: Float,
    linkCompactSizePx: Float,
    containerHeightPx: Float
) {
    val rollPx = with(LocalDensity.current) { 26.dp.toPx() }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .offset {
                val p = progressProvider().coerceIn(0f, 1f)
                val detailsT = detailsProgressProvider().coerceIn(0f, 1f)
                val widthT = DockMorphMath.widthExpandFactor(p)
                val shrinkEff = shrinkProvider() * (1f - widthT) * (1f - detailsT)
                val restStartX = dockSideMarginPx + labelStartExtraPx
                val compactCenterX = screenWidthPx - dockSideMarginPx - dockRestHeightPx / 2f
                val x = restStartX + ((compactCenterX - linkCompactSizePx / 2f) - restStartX) * shrinkEff
                val yCenter = containerHeightPx - (dockBottomMarginPx + bottomInsetPx) - dockRestHeightPx / 2f
                IntOffset(x.roundToInt(), (yCenter - dockRestHeightPx / 2f).roundToInt())
            }
            .height(58.dp)
            .clipToBounds()
    ) {
        // Home "Paste link" rolls upward out for EITHER Add Download sheet OR Detail screen.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                val activeT = maxOf(
                    DockMorphMath.smoothStep(progressProvider().coerceIn(0f, 1f)),
                    DockMorphMath.smoothStep(detailsProgressProvider().coerceIn(0f, 1f))
                )
                translationY = -rollPx * activeT
                alpha = 1f - activeT
            }
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = stringResource(R.string.paste_link),
                tint = dockFg,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        rotationZ = DockMorphMath.linkTiltDegrees(progressProvider())
                    }
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.paste_link),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = dockFg,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    val widthT = DockMorphMath.widthExpandFactor(progressProvider())
                    val detailsT = detailsProgressProvider().coerceIn(0f, 1f)
                    val shrinkEff = shrinkProvider() * (1f - widthT) * (1f - detailsT)
                    alpha = (1f - shrinkEff * 2f).coerceIn(0f, 1f)
                }
            )
        }

        // Screen 3 "Download" rolls upward in when the Add Download sheet expands.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                val s = DockMorphMath.smoothStep(progressProvider().coerceIn(0f, 1f))
                translationY = rollPx * (1f - s)
                alpha = s
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_download),
                contentDescription = stringResource(R.string.download),
                tint = dockFg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.download),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = dockFg,
                maxLines = 1
            )
        }

        // Detail action ("Resume" / "Pause" / "Retry" / "Open") rolls upward in, and rolls on live completion!
        if (detailDockState != null) {
            AnimatedContent(
                targetState = detailDockState.primaryLabel to detailDockState.primaryIconRes,
                transitionSpec = {
                    (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)))
                        .togetherWith(
                            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it } + fadeOut(tween(140))
                        )
                },
                label = "detailDockActionRoll",
                modifier = Modifier.graphicsLayer {
                    val d = DockMorphMath.smoothStep(detailsProgressProvider().coerceIn(0f, 1f))
                    translationY = rollPx * (1f - d)
                    alpha = d
                }
            ) { (label, iconRes) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = label,
                        tint = dockFg,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.1.sp
                        ),
                        color = dockFg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MorphingBrowserCloseButton(
    progressProvider: () -> Float,
    detailsProgressProvider: () -> Float,
    shrinkProvider: () -> Float,
    browserCircleBg: Color,
    browserTint: Color,
    deleteTint: Color,
    screenWidthPx: Float,
    dockSideMarginPx: Float,
    dockRightInnerPadPx: Float,
    dockBottomMarginPx: Float,
    bottomInsetPx: Float,
    dockRestHeightPx: Float,
    iconButtonSizePx: Float,
    containerHeightPx: Float,
    onClick: () -> Unit
) {
    val showCloseIcon by remember {
        derivedStateOf { progressProvider() >= 0.45f }
    }
    val showDeleteIcon by remember {
        derivedStateOf { detailsProgressProvider() >= 0.50f }
    }
    val interactive by remember {
        derivedStateOf { progressProvider() > 0.35f || detailsProgressProvider() > 0.2f || shrinkProvider() < 0.5f }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset {
                val x = screenWidthPx - dockSideMarginPx - dockRightInnerPadPx - iconButtonSizePx / 2f
                val y = containerHeightPx - (dockBottomMarginPx + bottomInsetPx) - dockRestHeightPx / 2f
                IntOffset((x - iconButtonSizePx / 2f).roundToInt(), (y - iconButtonSizePx / 2f).roundToInt())
            }
            .size(46.dp)
            .graphicsLayer {
                val p = progressProvider().coerceIn(0f, 1f)
                val d = detailsProgressProvider().coerceIn(0f, 1f)
                val widthT = DockMorphMath.widthExpandFactor(p)
                val shrinkEff = shrinkProvider() * (1f - widthT) * (1f - d)
                alpha = (1f - shrinkEff * 2f).coerceIn(0f, 1f)
                val closePop = if (p >= 0.45f) {
                    1.15f - 0.15f * DockMorphMath.smoothStep(DockMorphMath.range(p, 0.45f, 0.80f))
                } else {
                    1f
                }
                val deletePop = if (d >= 0.50f) {
                    1.15f - 0.15f * DockMorphMath.smoothStep(DockMorphMath.range(d, 0.50f, 0.85f))
                } else {
                    1f
                }
                val pop = closePop * deletePop
                scaleX = pop
                scaleY = pop
            }
            .clip(CircleShape)
            .drawBehind {
                drawCircle(browserCircleBg)
            }
            .bounceClickable(
                enabled = interactive,
                shape = CircleShape,
                onClick = onClick
            )
    ) {
        when {
            showCloseIcon -> {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.close),
                    tint = browserTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            showDeleteIcon -> {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.delete),
                    tint = deleteTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            else -> {
                Icon(
                    painter = painterResource(R.drawable.ic_tab_browser),
                    contentDescription = stringResource(R.string.browser),
                    tint = browserTint,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer {
                            val p = progressProvider().coerceIn(0f, 1f)
                            val d = detailsProgressProvider().coerceIn(0f, 1f)
                            rotationZ = p * 180f + d * 180f
                        }
                )
            }
        }
    }
}

@Composable
private fun DeleteConfirmationDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: (deleteFile: Boolean) -> Unit
) {
    var deleteFile by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (count > 1) stringResource(R.string.delete_downloads_title, count)
                else stringResource(R.string.delete_download_title)
            )
        },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = deleteFile, onCheckedChange = { deleteFile = it })
                Text(stringResource(R.string.delete_with_file))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(deleteFile) }) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private fun readClipboardHttpUrl(context: Context): String? {
    val raw = runCatching {
        context.getSystemService(ClipboardManager::class.java)
            ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
    }.getOrDefault("")
    val extracted = DownloadUtils.extractPastedBrowserTarget(raw) ?: return null
    return extracted.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }
}

private fun shareDownloadedFiles(
    context: Context,
    viewModel: DownloadsViewModel,
    items: List<DownloadInfo>
) {
    val intent = viewModel.createShareFilesIntent(items)
    if (intent == null) {
        Toast.makeText(context, R.string.unable_sharing, Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_file)))
    }.onFailure {
        Toast.makeText(context, R.string.unable_sharing, Toast.LENGTH_SHORT).show()
    }
}

private fun openFinishedDownload(context: Context, viewModel: DownloadsViewModel, info: DownloadInfo) {
    viewModel.openDownload(context, info)
}

private fun formatStatusLine(context: Context, item: InfoAndPieces): String {
    val info = item.info
    val totalText = if (info.totalBytes >= 0L) {
        Formatter.formatFileSize(context, info.totalBytes)
    } else {
        context.getString(R.string.not_available)
    }

    if (StatusCode.isStatusSuccess(info.statusCode)) {
        val host = DownloadUtils.getHostFromUrl(info.url).orEmpty()
        return if (host.isNotEmpty()) "$host • $totalText" else totalText
    }

    val downloadedText = Formatter.formatFileSize(context, item.downloadedBytes)
    if (info.statusCode == StatusCode.STATUS_RUNNING) {
        val speed = item.totalSpeedBytesPerSec
        val speedText = Formatter.formatFileSize(context, speed) + "/s"
        val etaSec = DownloadUtils.calcEtaSeconds(info.totalBytes, item.downloadedBytes, speed)
        val etaText = if (etaSec >= 0L) DateUtils.formatElapsedTime(etaSec) else "∞"
        return "$downloadedText / $totalText • $etaText • $speedText"
    }

    val statusLabel = when (info.statusCode) {
        StatusCode.STATUS_PAUSED -> context.getString(R.string.paused)
        StatusCode.STATUS_STOPPED -> context.getString(R.string.stopped)
        StatusCode.STATUS_PENDING -> context.getString(R.string.pending)
        StatusCode.STATUS_WAITING_FOR_NETWORK -> context.getString(R.string.waiting_for_network)
        StatusCode.STATUS_WAITING_TO_RETRY -> context.getString(R.string.waiting_for_retry)
        StatusCode.STATUS_FETCH_METADATA -> context.getString(R.string.fetching_metadata)
        else -> ""
    }
    return "$downloadedText / $totalText • $statusLabel"
}

@Composable
private fun ActiveDownloadGridTile(
    item: InfoAndPieces,
    showThumbnails: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    onSmartAction: () -> Unit
) {
    val context = LocalContext.current
    val info = item.info
    val isError = StatusCode.isStatusError(info.statusCode)
    val isRunningOrFetching = info.statusCode == StatusCode.STATUS_RUNNING ||
        info.statusCode == StatusCode.STATUS_FETCH_METADATA
    val iconRes = when {
        isError -> R.drawable.ic_retry
        isRunningOrFetching -> R.drawable.ic_pause
        else -> R.drawable.ic_play
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 148.dp)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            DownloadItemIcon(
                info = info,
                isError = isError,
                showThumbnails = showThumbnails,
                allowThumbnail = !isRunningOrFetching && !isError,
                slotSize = 48.dp,
                iconSize = 36.dp,
                modifier = Modifier.align(Alignment.Center)
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(32.dp)
                    .bounceClickable(shape = CircleShape, onClick = onSmartAction)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        Text(
            text = info.fileName,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = formatStatusLine(context, item),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        if (isRunningOrFetching) {
            val fraction = item.progressFraction
            if (info.statusCode == StatusCode.STATUS_RUNNING && fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            } else {
                LinearProgressIndicator(
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FinishedDownloadGridTile(
    item: InfoAndPieces,
    showThumbnails: Boolean,
    inSelectionMode: Boolean,
    isSelected: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val info = item.info
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(160),
        label = "finGridBg"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 148.dp)
            .drawBehind { drawRect(bgColor) }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            DownloadItemIcon(
                info = info,
                isError = false,
                showThumbnails = showThumbnails,
                allowThumbnail = true,
                slotSize = 48.dp,
                iconSize = 36.dp,
                modifier = Modifier.align(Alignment.Center)
            )
            if (inSelectionMode) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        Text(
            text = info.fileName,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = formatStatusLine(context, item),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

internal fun categoryIconRes(mimeType: String): Int = when (DownloadUtils.getMimeCategory(mimeType)) {
    MimeCategory.DOCUMENT -> R.drawable.ic_document
    MimeCategory.IMAGE -> R.drawable.ic_image
    MimeCategory.VIDEO -> R.drawable.ic_video
    MimeCategory.AUDIO -> R.drawable.ic_audio
    MimeCategory.ARCHIVE -> R.drawable.ic_zip
    MimeCategory.APK -> R.drawable.ic_apk
    MimeCategory.OTHER -> R.drawable.ic_file_unknown
}
