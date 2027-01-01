package com.chandyou.downloadman.ui.details

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ReceiptDarkBg = Color(0xFF111111)
private val ReceiptLightDivider = Color(0xFFE5E5E5)
private val ReceiptDarkDivider = Color(0xFF2A2A2A)
private val ReceiptLightDash = Color(0xFFCFCFCF)
private val ReceiptDarkDash = Color(0xFF3F3F46)
private val ReceiptLightMuted = Color(0xFF6B7280)
private val ReceiptDarkMuted = Color(0xFFA1A1AA)

data class DetailDockState(
    val primaryLabel: String,
    val primaryIconRes: Int,
    val isCompleted: Boolean,
    val onPrimaryClick: () -> Unit,
    val onDeleteClick: () -> Unit
)

@Composable
fun DownloadDetailsScreen(
    viewModel: DownloadDetailsViewModel,
    source: ReceiptMorphSource,
    morphProgressProvider: () -> Float,
    reduceAnimations: Boolean,
    onDockStateChanged: (DetailDockState) -> Unit,
    onOpenFile: (DownloadInfo) -> Unit = {},
    onDeleteDownload: (DownloadInfo) -> Unit = {},
    onPredictiveBackProgress: (Float) -> Unit = {},
    onPredictiveBackCommit: () -> Unit = {},
    onPredictiveBackCancel: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val state by viewModel.uiState.collectAsState()

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val backdropColor = if (isDarkTheme) Color.Black else MaterialTheme.colorScheme.background
    val rowBgColor = MaterialTheme.colorScheme.surfaceContainerLow
    val rowTextColor = MaterialTheme.colorScheme.onSurface
    val receiptBgColor = if (isDarkTheme) Color.White else ReceiptDarkBg
    val receiptInk = if (isDarkTheme) Color(0xFF0A0A0A) else Color.White
    val receiptMuted = if (isDarkTheme) ReceiptLightMuted else ReceiptDarkMuted
    val receiptDivider = if (isDarkTheme) ReceiptLightDivider else ReceiptDarkDivider
    val receiptDash = if (isDarkTheme) ReceiptLightDash else ReceiptDarkDash
    val topBarInk = if (isDarkTheme) Color.White else Color(0xFF111111)

    val dirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.setDirectory(uri)
            viewModel.saveChanges(replaceIfExists = false, onSaved = {})
        }
    }

    LaunchedEffect(source.id) {
        viewModel.load(source.id)
    }

    LaunchedEffect(state.deletedOrMissing) {
        if (state.deletedOrMissing) onDismiss()
    }

    val info = state.info
    val liveCompleted = info?.let { StatusCode.isStatusSuccess(it.statusCode) } ?: source.isCompleted
    val wasCompletedOnOpen = remember(source.id) { source.isCompleted }
    var triggeredCompleteTransition by remember(source.id) { mutableStateOf(false) }

    // 0f = Downloading layout, 1f = Finished layout.
    val completeSeq = remember(source.id) { Animatable(if (source.isCompleted) 1f else 0f) }
    val dropBounceAnim = remember(source.id) { Animatable(0f) }
    val finishedSizeCountAnim = remember(source.id) { Animatable(if (reduceAnimations) 1f else 0f) }
    val dashDrawAnim = remember(source.id) { Animatable(if (reduceAnimations) 1f else 0f) }
    var contentEntered by remember(source.id) { mutableStateOf(reduceAnimations) }

    LaunchedEffect(source.id, reduceAnimations) {
        if (reduceAnimations) {
            contentEntered = true
            finishedSizeCountAnim.snapTo(1f)
            dashDrawAnim.snapTo(1f)
            return@LaunchedEffect
        }
        delay(60L)
        contentEntered = true
        launch {
            dashDrawAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
            )
        }
        if (wasCompletedOnOpen) {
            launch {
                finishedSizeCountAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    // Live Downloading -> Complete transition (~900ms, same screen).
    LaunchedEffect(source.id, liveCompleted) {
        if (!wasCompletedOnOpen && liveCompleted && !triggeredCompleteTransition) {
            triggeredCompleteTransition = true
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            if (reduceAnimations) {
                completeSeq.snapTo(1f)
                dropBounceAnim.snapTo(0f)
                finishedSizeCountAnim.snapTo(1f)
            } else {
                launch {
                    delay(480L)
                    dropBounceAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 360, easing = LinearEasing)
                    )
                    dropBounceAnim.snapTo(0f)
                }
                launch {
                    delay(260L)
                    finishedSizeCountAnim.snapTo(1f)
                }
                completeSeq.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = ReceiptMorphMath.COMPLETE_SEQUENCE_MS.toInt(),
                        easing = FastOutSlowInEasing
                    )
                )
            }
        }
    }

    PredictiveBackHandler { progress ->
        try {
            progress.collect { backEvent ->
                onPredictiveBackProgress(backEvent.progress.coerceIn(0f, 1f))
            }
            onPredictiveBackCommit()
        } catch (_: CancellationException) {
            onPredictiveBackCancel()
        }
    }

    val effectiveFileName = info?.fileName ?: source.fileName
    val effectiveTotalBytes = info?.totalBytes ?: source.totalBytes
    val effectiveDownloadedBytes = if (info != null) state.downloadedBytes else source.downloadedBytes
    val effectiveMime = info?.mimeType ?: source.mimeType
    val effectiveDateAdded = info?.dateAdded ?: source.dateAdded
    val effectiveUrl = info?.url ?: source.url
    val effectiveStatus = info?.statusCode ?: if (source.isCompleted) StatusCode.STATUS_SUCCESS else StatusCode.STATUS_RUNNING
    val isError = StatusCode.isStatusError(effectiveStatus)
    val isPausedOrStopped = StatusCode.isStatusStoppedOrPaused(effectiveStatus) ||
        effectiveStatus == StatusCode.STATUS_PENDING ||
        effectiveStatus == StatusCode.STATUS_WAITING_FOR_NETWORK ||
        effectiveStatus == StatusCode.STATUS_WAITING_TO_RETRY
    val rawFraction = when {
        liveCompleted -> 1f
        effectiveTotalBytes > 0L -> (effectiveDownloadedBytes.toFloat() / effectiveTotalBytes.toFloat()).coerceIn(0f, 1f)
        source.progressFraction != null -> source.progressFraction.coerceIn(0f, 1f)
        else -> 0f
    }
    val pctInt = (rawFraction * 100f).roundToInt().coerceIn(0, 100)
    val totalSplit = remember(effectiveTotalBytes, effectiveDownloadedBytes, context) {
        val bytes = if (effectiveTotalBytes > 0L) effectiveTotalBytes else effectiveDownloadedBytes
        ReceiptMorphMath.splitFileSize(context, bytes)
    }
    val downloadedText = remember(effectiveDownloadedBytes, context) {
        Formatter.formatFileSize(context, effectiveDownloadedBytes)
    }
    val totalText = remember(effectiveTotalBytes, context) {
        if (effectiveTotalBytes > 0L) Formatter.formatFileSize(context, effectiveTotalBytes) else "—"
    }
    val downloadedOfText = stringResource(R.string.info_downloaded_of, downloadedText, totalText)
    val threadCount = remember(info, state.pieces) {
        when {
            state.pieces.isNotEmpty() -> state.pieces.size
            info != null && info.numPieces > 0 -> info.numPieces
            else -> 1
        }
    }
    val fullFolderPath = state.dirDisplayName.ifBlank { state.dirPath.ifBlank { "—" } }
    val shortFolder = remember(fullFolderPath, state.dirPath) {
        ReceiptMorphMath.shortFolderName(if (fullFolderPath != "—") fullFolderPath else state.dirPath)
    }
    val hostText = remember(effectiveUrl) {
        DownloadUtils.getHostFromUrl(effectiveUrl)?.takeIf { it.isNotBlank() } ?: effectiveUrl
    }
    val typeText = remember(effectiveFileName, effectiveMime) {
        ReceiptMorphMath.fileTypeLabel(effectiveFileName, effectiveMime)
    }
    val addedText = remember(effectiveDateAdded) {
        ReceiptMorphMath.formatShortDateTime(effectiveDateAdded)
    }

    val isApk = remember(effectiveFileName, effectiveMime) {
        DownloadUtils.isApkFile(effectiveFileName, effectiveMime)
    }
    val primaryLabel = when {
        liveCompleted && isApk -> stringResource(R.string.view)
        liveCompleted -> stringResource(R.string.open)
        isError -> stringResource(R.string.retry)
        isPausedOrStopped -> stringResource(R.string.resume)
        else -> stringResource(R.string.pause)
    }
    val primaryIconRes = when {
        liveCompleted -> R.drawable.ic_open_in
        isError -> R.drawable.ic_retry
        isPausedOrStopped -> R.drawable.ic_play
        else -> R.drawable.ic_pause
    }

    LaunchedEffect(primaryLabel, primaryIconRes, liveCompleted, info) {
        onDockStateChanged(
            DetailDockState(
                primaryLabel = primaryLabel,
                primaryIconRes = primaryIconRes,
                isCompleted = liveCompleted,
                onPrimaryClick = {
                    val target = info ?: return@DetailDockState
                    if (liveCompleted) onOpenFile(target) else viewModel.togglePauseResume()
                },
                onDeleteClick = {
                    if (info != null) showDeleteConfirm = true
                }
            )
        )
    }

    var measuredCardHeightPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Solid #000 full-screen backdrop that fully hides Home and blocks all touches beneath it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = morphProgressProvider().coerceIn(0f, 1f)
                    alpha = ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(p, 0f, 0.85f))
                }
                .drawBehind { drawRect(backdropColor) }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* Consume all touches so Home behind is never clickable. */ }
                )
        )

        val rootW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val rootH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val sidePadPx = with(density) { 20.dp.toPx() }
        val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val topBarRowHeightPx = with(density) { 52.dp.toPx() }
        val topBarPadVPx = with(density) { 12.dp.toPx() }
        val gapBelowTopBarPx = with(density) { 24.dp.toPx() }
        val bottomDockReservePx = navBarBottomPx + with(density) { 96.dp.toPx() }

        // Exact 24dp below back/edit row, respecting real status bar inset.
        val targetTop = statusBarTopPx + topBarRowHeightPx + topBarPadVPx + gapBelowTopBarPx
        val maxCardHeightPx = (rootH - targetTop - bottomDockReservePx)
            .coerceAtLeast(with(density) { 260.dp.toPx() })
        val fallbackCardHeightPx = with(density) { 360.dp.toPx() }.coerceAtMost(maxCardHeightPx)
        val targetCardH = if (measuredCardHeightPx > 80f) {
            measuredCardHeightPx.coerceAtMost(maxCardHeightPx)
        } else {
            fallbackCardHeightPx
        }
        val targetRect = Rect(
            left = sidePadPx,
            top = targetTop,
            right = rootW - sidePadPx,
            bottom = targetTop + targetCardH
        )
        val rowRadiusPx = with(density) { 20.dp.toPx() }
        val receiptRadiusPx = with(density) { 28.dp.toPx() }
        val borderStrokePx = with(density) { 0.8.dp.toPx() }
        val dropBouncePx = with(density) { 10.dp.toPx() }
        val rowBorderColor = MaterialTheme.colorScheme.outlineVariant

        // Top bar: Back (left) and Edit pencil (right), pinned below real status bar inset.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .height(52.dp)
                .graphicsLayer {
                    val p = morphProgressProvider().coerceIn(0f, 1f)
                    alpha = ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(p, 0.35f, 0.85f))
                    translationY = -12.dp.toPx() * (1f - p)
                }
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.back),
                    tint = topBarInk,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (info != null) {
                IconButton(
                    onClick = { showRenameDialog = true },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.edit_title),
                        tint = topBarInk,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Single shared morphing receipt card (row -> Image 1 white receipt card).
        Box(
            modifier = Modifier
                .offset {
                    val p = morphProgressProvider().coerceAtLeast(0f)
                    val cur = ReceiptMorphMath.lerpRect(source.boundsInRoot, targetRect, p)
                    val bounceY = dropBouncePx * ReceiptMorphMath.receiptDropOffsetFactor(dropBounceAnim.value)
                    IntOffset(cur.left.roundToInt(), (cur.top + bounceY).roundToInt())
                }
                .graphicsLayer {
                    val p = morphProgressProvider().coerceAtLeast(0f)
                    val cur = ReceiptMorphMath.lerpRect(source.boundsInRoot, targetRect, p)
                    val sx = (cur.width / targetRect.width.coerceAtLeast(1f)).coerceAtLeast(0.1f)
                    val sy = (cur.height / targetRect.height.coerceAtLeast(1f)).coerceAtLeast(0.1f)
                    scaleX = sx
                    scaleY = sy
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .width(with(density) { targetRect.width.toDp() })
                .drawBehind {
                    val p = morphProgressProvider().coerceIn(0f, 1f)
                    val fill = ReceiptMorphMath.cardColor(p, rowBgColor, receiptBgColor)
                    val radius = ReceiptMorphMath.lerpFloat(rowRadiusPx, receiptRadiusPx, p)
                    drawRoundRect(
                        color = fill,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    if (p < 0.9f) {
                        drawRoundRect(
                            color = rowBorderColor.copy(alpha = 0.25f * (1f - p)),
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = borderStrokePx)
                        )
                    }
                }
                .clip(RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .onSizeChanged { sz ->
                        if (sz.height > 0) measuredCardHeightPx = sz.height.toFloat()
                    }
                    .padding(horizontal = 22.dp, vertical = 24.dp)
            ) {
                val contentAlphaProvider: () -> Float = {
                    val p = morphProgressProvider().coerceIn(0f, 1f)
                    ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(p, 0.22f, 0.72f))
                }
                val titleColorNow = lerp(
                    rowTextColor,
                    receiptInk,
                    ReceiptMorphMath.cardColorFactor(morphProgressProvider())
                )

                // Hero Number ("6 %" downloading <-> "293 MB" finished, odometer roll on complete).
                val heroClipHeight = 62.dp
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroClipHeight)
                        .clipToBounds()
                        .graphicsLayer {
                            val p = morphProgressProvider().coerceIn(0f, 1f)
                            val reveal = ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(p, 0.28f, 0.92f))
                            alpha = reveal
                            translationY = 18.dp.toPx() * (1f - reveal)
                            val s = 0.88f + 0.12f * reveal
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                ) {
                    val rollProgress = ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(completeSeq.value, 0.28f, 0.74f))
                    val heroHeightPx = with(density) { heroClipHeight.toPx() }

                    if (rollProgress < 0.999f) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.graphicsLayer {
                                translationY = -heroHeightPx * rollProgress
                                alpha = 1f - rollProgress
                            }
                        ) {
                            Text(
                                text = "$pctInt",
                                style = TabularNumeralStyle.copy(
                                    fontSize = 48.sp,
                                    lineHeight = 52.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-1.6).sp
                                ),
                                color = receiptInk,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "%",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = receiptInk,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }

                    if (rollProgress > 0.001f) {
                        val sizeSplit = if (wasCompletedOnOpen && !reduceAnimations) {
                            ReceiptMorphMath.formatCountUpSize(
                                context = context,
                                totalBytes = if (effectiveTotalBytes > 0L) effectiveTotalBytes else effectiveDownloadedBytes,
                                progress = finishedSizeCountAnim.value
                            )
                        } else {
                            totalSplit
                        }
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.graphicsLayer {
                                translationY = heroHeightPx * (1f - rollProgress)
                                alpha = rollProgress
                            }
                        ) {
                            Text(
                                text = sizeSplit.number,
                                style = TabularNumeralStyle.copy(
                                    fontSize = 48.sp,
                                    lineHeight = 52.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-1.6).sp
                                ),
                                color = receiptInk,
                                maxLines = 1
                            )
                            if (sizeSplit.unit.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = sizeSplit.unit,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = receiptInk,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = effectiveFileName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.5.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = titleColorNow,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        val p = morphProgressProvider().coerceIn(0f, 1f)
                        translationY = -8.dp.toPx() * (1f - p)
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))

                DashedReceiptDivider(
                    color = receiptDash,
                    progressProvider = { dashDrawAnim.value * contentAlphaProvider() }
                )

                val foldT = ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(completeSeq.value, 0.24f, 0.62f))
                val finishedRowsT = ReceiptMorphMath.smoothStep(ReceiptMorphMath.range(completeSeq.value, 0.36f, 0.85f))

                if (foldT < 0.999f) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val inv = 1f - foldT
                                alpha = inv * contentAlphaProvider()
                                scaleY = inv.coerceAtLeast(0.01f)
                                translationY = -12.dp.toPx() * foldT
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            }
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_downloaded),
                            value = downloadedOfText,
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = true,
                            index = 0,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations
                        )
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_threads_label),
                            value = threadCount.toString(),
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = true,
                            index = 1,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations
                        )
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_folder),
                            value = shortFolder,
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = false,
                            showChevron = true,
                            index = 2,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations,
                            onClick = { showFolderDialog = true }
                        )
                    }
                }

                if (finishedRowsT > 0.001f) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = finishedRowsT * contentAlphaProvider()
                                translationY = -10.dp.toPx() * (1f - finishedRowsT)
                            }
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_type),
                            value = typeText,
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = true,
                            index = 0,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations
                        )
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_added),
                            value = addedText,
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = true,
                            index = 1,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations
                        )
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_folder),
                            value = shortFolder,
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = true,
                            showChevron = true,
                            index = 2,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations,
                            onClick = { showFolderDialog = true }
                        )
                        ReceiptInfoRow(
                            label = stringResource(R.string.info_source),
                            value = hostText,
                            inkColor = receiptInk,
                            mutedColor = receiptMuted,
                            dividerColor = receiptDivider,
                            showDivider = false,
                            index = 3,
                            entered = contentEntered,
                            reduceAnimations = reduceAnimations,
                            onClick = { copyText(context, context.getString(R.string.info_source), effectiveUrl) }
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text(stringResource(R.string.info_folder)) },
            text = {
                Text(
                    text = fullFolderPath,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        copyText(context, context.getString(R.string.info_folder), fullFolderPath)
                        showFolderDialog = false
                    }
                ) {
                    Text(stringResource(R.string.copy))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showFolderDialog = false
                            dirPicker.launch(null)
                        }
                    ) {
                        Text(stringResource(R.string.browse))
                    }
                    TextButton(onClick = { showFolderDialog = false }) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        )
    }

    if (showDeleteConfirm && info != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete)) },
            text = {
                Text(
                    text = info.fileName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteDownload(info)
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showRenameDialog && info != null) {
        var nameInput by remember(state.fileName) { mutableStateOf(state.fileName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.edit_title)) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.file_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameTitle(nameInput)
                        showRenameDialog = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (state.confirmReplaceFile) {
        AlertDialog(
            onDismissRequest = viewModel::dismissReplacePrompt,
            title = { Text(stringResource(R.string.replace_existing_file)) },
            confirmButton = {
                TextButton(onClick = { viewModel.saveChanges(replaceIfExists = true, onSaved = onDismiss) }) {
                    Text(stringResource(R.string.replace))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissReplacePrompt) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DashedReceiptDivider(
    color: Color,
    progressProvider: () -> Float
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        val p = progressProvider().coerceIn(0f, 1f)
        if (p <= 0.005f) return@Canvas
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width * p, size.height / 2f),
            strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
        )
    }
}

@Composable
private fun ReceiptInfoRow(
    label: String,
    value: String,
    inkColor: Color,
    mutedColor: Color,
    dividerColor: Color,
    showDivider: Boolean,
    showChevron: Boolean = false,
    index: Int,
    entered: Boolean,
    reduceAnimations: Boolean,
    onClick: (() -> Unit)? = null
) {
    val reveal = remember { Animatable(if (reduceAnimations) 1f else 0f) }
    LaunchedEffect(entered, reduceAnimations) {
        if (reduceAnimations) {
            reveal.snapTo(1f)
        } else if (entered) {
            delay(index * ReceiptMorphMath.ROW_STAGGER_MS)
            reveal.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val r = reveal.value
                alpha = r
                translationY = -12.dp.toPx() * (1f - r)
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .let { mod -> if (onClick != null) mod.clickable(onClick = onClick) else mod }
                .padding(vertical = 15.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = inkColor,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showChevron) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = mutedColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.6.dp, color = dividerColor)
        }
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}
