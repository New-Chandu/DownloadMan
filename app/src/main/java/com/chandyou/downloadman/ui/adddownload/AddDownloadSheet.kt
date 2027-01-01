package com.chandyou.downloadman.ui.adddownload

import android.content.ClipboardManager
import android.content.res.Configuration
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.details.ReceiptMorphMath
import com.chandyou.downloadman.ui.theme.LocalIsDarkTheme
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.delay
import kotlin.math.floor

private data class AddSheetPalette(
    val sheetBg: Color,
    val fieldBg: Color,
    val emptySegmentBg: Color,
    val rowDivider: Color,
    val mutedText: Color,
    val handleColor: Color,
    val switchOffTrack: Color,
    val errorText: Color,
    val ink: Color,
    val inverseInk: Color
)

@Composable
private fun rememberAddSheetPalette(): AddSheetPalette {
    val isDark = LocalIsDarkTheme.current
    return if (isDark) {
        AddSheetPalette(
            sheetBg = Color(0xFF111111),
            fieldBg = Color(0xFF1D1D1D),
            emptySegmentBg = Color(0xFF2A2A2A),
            rowDivider = Color(0xFF242424),
            mutedText = Color(0xFF8E8E93),
            handleColor = Color(0xFF4A4A4D),
            switchOffTrack = Color(0xFF3A3A3D),
            errorText = Color(0xFFB5B5BA),
            ink = Color.White,
            inverseInk = Color.Black
        )
    } else {
        AddSheetPalette(
            sheetBg = Color.White,
            fieldBg = Color(0xFFF1F1F3),
            emptySegmentBg = Color(0xFFE4E4E7),
            rowDivider = Color(0xFFE5E5EA),
            mutedText = Color(0xFF636366),
            handleColor = Color(0xFFC7C7CC),
            switchOffTrack = Color(0xFFD1D1D6),
            errorText = Color(0xFFDC2626),
            ink = Color(0xFF0A0A0A),
            inverseInk = Color.White
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDownloadSheet(
    viewModel: AddDownloadViewModel,
    initialUrl: String?,
    redownloadSeed: DownloadInfo? = null,
    initialReferer: String? = null,
    initialUserAgent: String? = null,
    initialExtraHeaders: Map<String, String> = emptyMap(),
    initialAudioUrl: String? = null,
    initialSuggestedFileName: String? = null,
    onDismiss: () -> Unit
) {
    LaunchedEffect(
        initialUrl,
        redownloadSeed,
        initialReferer,
        initialUserAgent,
        initialExtraHeaders,
        initialAudioUrl,
        initialSuggestedFileName
    ) {
        viewModel.reset(
            initialUrl = initialUrl,
            seed = redownloadSeed,
            initialReferer = initialReferer,
            initialUserAgent = initialUserAgent,
            initialExtraHeaders = initialExtraHeaders,
            initialAudioUrl = initialAudioUrl,
            initialSuggestedFileName = initialSuggestedFileName
        )
    }

    val palette = rememberAddSheetPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.sheetBg,
        contentColor = palette.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.handleColor)
            )
        }
    ) {
        AddDownloadSheetBody(
            viewModel = viewModel,
            onDismiss = onDismiss,
            showPinnedDock = true
        )
    }
}

@Composable
fun AddDownloadSheetContent(
    viewModel: AddDownloadViewModel,
    initialUrl: String?,
    redownloadSeed: DownloadInfo? = null,
    initialReferer: String? = null,
    initialUserAgent: String? = null,
    initialExtraHeaders: Map<String, String> = emptyMap(),
    initialAudioUrl: String? = null,
    initialSuggestedFileName: String? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    nestedScrollModifier: Modifier = Modifier,
    itemsVisible: Boolean = true,
    reduceAnimations: Boolean = false,
    showPinnedDock: Boolean = false
) {
    LaunchedEffect(
        initialUrl,
        redownloadSeed,
        initialReferer,
        initialUserAgent,
        initialExtraHeaders,
        initialAudioUrl,
        initialSuggestedFileName
    ) {
        viewModel.reset(
            initialUrl = initialUrl,
            seed = redownloadSeed,
            initialReferer = initialReferer,
            initialUserAgent = initialUserAgent,
            initialExtraHeaders = initialExtraHeaders,
            initialAudioUrl = initialAudioUrl,
            initialSuggestedFileName = initialSuggestedFileName
        )
    }
    AddDownloadSheetBody(
        viewModel = viewModel,
        onDismiss = onDismiss,
        modifier = modifier,
        nestedScrollModifier = nestedScrollModifier,
        itemsVisible = itemsVisible,
        reduceAnimations = reduceAnimations,
        showPinnedDock = showPinnedDock
    )
}

@Composable
private fun rememberSheetItemProgress(
    index: Int,
    visible: Boolean,
    reduceAnimations: Boolean
): () -> Float {
    val anim = remember { Animatable(if (visible && reduceAnimations) 1f else 0f) }
    LaunchedEffect(visible, reduceAnimations) {
        if (reduceAnimations) {
            anim.snapTo(if (visible) 1f else 0f)
        } else if (visible) {
            delay(index * 35L)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
            )
        } else {
            anim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 90)
            )
        }
    }
    return { anim.value }
}

private fun Modifier.sheetItemReveal(
    progressProvider: () -> Float,
    risePx: Float
): Modifier = this.graphicsLayer {
    val p = progressProvider().coerceIn(0f, 1.2f)
    val clamped = p.coerceIn(0f, 1f)
    alpha = clamped
    translationY = (1f - p) * risePx
    val s = 0.94f + 0.06f * p
    scaleX = s
    scaleY = s
}

@Composable
private fun AddDownloadSheetBody(
    viewModel: AddDownloadViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    nestedScrollModifier: Modifier = Modifier,
    itemsVisible: Boolean = true,
    reduceAnimations: Boolean = false,
    showPinnedDock: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val palette = rememberAddSheetPalette()
    val risePx = with(density) { 24.dp.toPx() }
    val pHeader = rememberSheetItemProgress(0, itemsVisible, reduceAnimations)
    val pBars = rememberSheetItemProgress(1, itemsVisible, reduceAnimations)
    val pUrl = rememberSheetItemProgress(2, itemsVisible, reduceAnimations)
    val pFile = rememberSheetItemProgress(3, itemsVisible, reduceAnimations)
    val pRows = rememberSheetItemProgress(4, itemsVisible, reduceAnimations)

    val state by viewModel.uiState.collectAsState()
    val userAgents by viewModel.userAgents.collectAsState()

    var showChecksumInput by remember { mutableStateOf(state.checksum.isNotBlank()) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showAddUaDialog by remember { mutableStateOf(false) }
    var uaMenuExpanded by remember { mutableStateOf(false) }

    val dirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.setDirectory(uri)
    }

    val readClipboard: () -> String? = {
        context.getSystemService(ClipboardManager::class.java)
            ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    val shortFolder = remember(state.dirDisplayName, state.dirPath) {
        ReceiptMorphMath.shortFolderName(state.dirDisplayName.ifBlank { state.dirPath })
    }
    val checksumSummary = when {
        state.checksum.isNotBlank() -> state.checksum.take(10) + if (state.checksum.length > 10) "…" else ""
        else -> stringResource(R.string.add)
    }
    val showUrlError = (state.urlTouched || state.submitAttempted) &&
        (state.fetchError != null || state.submitError != null)
    val urlErrorText = state.submitError ?: state.fetchError

    val primarySection: @Composable (Modifier) -> Unit = { sectionModifier ->
        Column(modifier = sectionModifier) {
            // Big rolling thread count + "threads".
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetItemReveal(pHeader, risePx)
            ) {
                AnimatedContent(
                    targetState = state.numPieces,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(tween(180, easing = FastOutSlowInEasing)) { if (up) it else -it } +
                            fadeIn(tween(140)))
                            .togetherWith(
                                slideOutVertically(tween(150, easing = FastOutSlowInEasing)) { if (up) -it else it } +
                                    fadeOut(tween(110))
                            )
                    },
                    label = "rollingThreadCount"
                ) { count ->
                    Text(
                        text = count.toString(),
                        style = TabularNumeralStyle.copy(
                            fontSize = if (isLandscape) 42.sp else 56.sp,
                            lineHeight = if (isLandscape) 44.sp else 58.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-2.0).sp
                        ),
                        color = palette.ink,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.threads_unit),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = palette.mutedText,
                    modifier = Modifier.padding(bottom = if (isLandscape) 7.dp else 10.dp)
                )
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 10.dp else 14.dp))

            // Interactive 16-segment thread bar scaled across 1..state.maxPieces (16/32/64/128).
            val segmentsEnabled = state.partialSupport && state.totalBytes != 0L
            SegmentedThreadBar(
                count = state.numPieces,
                maxCount = state.maxPieces.coerceAtLeast(1),
                enabled = segmentsEnabled,
                palette = palette,
                onSelect = viewModel::updateNumPieces,
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetItemReveal(pBars, risePx)
            )

            if (state.fetchStatus == FetchStatus.FETCHED && !state.partialSupport) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.partial_download_not_supported),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedText
                )
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 14.dp else 20.dp))

            // URL field with inline "Paste".
            MonochromeInputField(
                value = state.url,
                onValueChange = { viewModel.updateUrl(it) },
                placeholder = stringResource(R.string.paste_url_placeholder),
                palette = palette,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                trailing = {
                    Text(
                        text = stringResource(R.string.paste),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.ink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                readClipboard()?.let { clip ->
                                    viewModel.updateUrl(clip, immediateAutoFetch = true)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetItemReveal(pUrl, risePx)
            )

            if (state.fetchStatus == FetchStatus.FETCHING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    color = palette.ink,
                    trackColor = palette.emptySegmentBg,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            if (showUrlError && !urlErrorText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = urlErrorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.errorText
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // File name field.
            MonochromeInputField(
                value = state.fileName,
                onValueChange = viewModel::updateFileName,
                placeholder = stringResource(R.string.file_name_label),
                palette = palette,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetItemReveal(pFile, risePx)
            )
        }
    }

    val optionsSection: @Composable (Modifier) -> Unit = { sectionModifier ->
        Column(
            modifier = sectionModifier.sheetItemReveal(pRows, risePx)
        ) {
                SheetSettingRow(
                    label = stringResource(R.string.info_folder),
                    value = shortFolder,
                    palette = palette,
                    subtitle = if (state.totalBytes > 0L) {
                        Formatter.formatFileSize(context, state.totalBytes)
                    } else {
                        null
                    },
                    showChevron = true,
                    onClick = { dirPicker.launch(null) }
                )
                HorizontalDivider(thickness = 0.6.dp, color = palette.rowDivider)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clickable { viewModel.updateUnmeteredOnly(!state.unmeteredOnly) }
                ) {
                    Text(
                        text = stringResource(R.string.wifi_only),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = palette.ink
                    )
                    MonochromeSwitch(
                        checked = state.unmeteredOnly,
                        palette = palette,
                        onCheckedChange = viewModel::updateUnmeteredOnly
                    )
                }
                HorizontalDivider(thickness = 0.6.dp, color = palette.rowDivider)

                SheetSettingRow(
                    label = stringResource(R.string.checksum_short),
                    value = checksumSummary,
                    palette = palette,
                    showChevron = true,
                    chevronRotated = showChecksumInput,
                    onClick = { showChecksumInput = !showChecksumInput }
                )
                AnimatedVisibility(visible = showChecksumInput) {
                    MonochromeInputField(
                        value = state.checksum,
                        onValueChange = viewModel::updateChecksum,
                        placeholder = stringResource(R.string.checksum_label),
                        palette = palette,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        trailing = {
                            Text(
                                text = stringResource(R.string.paste),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = palette.ink,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        readClipboard()?.let { viewModel.updateChecksum(it) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )
                }
                HorizontalDivider(thickness = 0.6.dp, color = palette.rowDivider)

                SheetSettingRow(
                    label = stringResource(R.string.more_options),
                    value = "",
                    palette = palette,
                    showChevron = true,
                    chevronRotated = showAdvanced,
                    onClick = { showAdvanced = !showAdvanced }
                )
                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        MonochromeInputField(
                            value = state.description,
                            onValueChange = viewModel::updateDescription,
                            placeholder = stringResource(R.string.description_label),
                            palette = palette,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth()
                        )
                        MonochromeInputField(
                            value = state.referer,
                            onValueChange = viewModel::updateReferer,
                            placeholder = stringResource(R.string.referer_label),
                            palette = palette,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            trailing = {
                                Text(
                                    text = stringResource(R.string.paste),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = palette.ink,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            readClipboard()?.let { viewModel.updateReferer(it) }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.fieldBg)
                                        .clickable { uaMenuExpanded = true }
                                        .padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = state.userAgent.ifBlank { stringResource(R.string.user_agent_label) },
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                        color = if (state.userAgent.isBlank()) palette.mutedText else palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.mutedText,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer { rotationZ = 90f }
                                    )
                                }
                                DropdownMenu(
                                    expanded = uaMenuExpanded,
                                    onDismissRequest = { uaMenuExpanded = false },
                                    containerColor = palette.fieldBg
                                ) {
                                    userAgents.forEach { agent ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = agent.userAgent,
                                                    color = palette.ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            trailingIcon = if (!agent.readOnly) {
                                                {
                                                    IconButton(onClick = { viewModel.deleteUserAgent(agent) }) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_delete),
                                                            contentDescription = stringResource(R.string.delete),
                                                            tint = palette.mutedText,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            } else null,
                                            onClick = {
                                                viewModel.updateUserAgent(agent.userAgent)
                                                uaMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.fieldBg)
                                    .clickable { showAddUaDialog = true }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_add),
                                    contentDescription = stringResource(R.string.add_user_agent),
                                    tint = palette.ink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (showPinnedDock) {
                    Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showPinnedDock) Modifier.weight(1f, fill = false) else Modifier)
                .then(nestedScrollModifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(
                    top = if (isLandscape) 4.dp else 6.dp,
                    bottom = if (showPinnedDock) (if (isLandscape) 10.dp else 16.dp) else 100.dp
                )
        ) {
            if (isLandscape) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    primarySection(Modifier.weight(1.08f))
                    optionsSection(Modifier.weight(0.92f))
                }
            } else {
                primarySection(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(12.dp))
                optionsSection(Modifier.fillMaxWidth())
            }
        }

        // Pinned dock for Browser's ModalBottomSheet and landscape centered sheet.
        if (showPinnedDock) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sheetBg)
                    .padding(horizontal = 20.dp, vertical = if (isLandscape) 10.dp else 14.dp)
            ) {
                PinnedDownloadDock(
                    palette = palette,
                    onDownload = { viewModel.submitDownload(onSuccess = onDismiss) },
                    onClose = onDismiss
                )
            }
        }
    }

    if (showAddUaDialog) {
        var customUa by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddUaDialog = false },
            containerColor = palette.sheetBg,
            titleContentColor = palette.ink,
            textContentColor = palette.ink,
            title = { Text(stringResource(R.string.add_user_agent)) },
            text = {
                OutlinedTextField(
                    value = customUa,
                    onValueChange = { customUa = it },
                    label = { Text(stringResource(R.string.user_agent_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addCustomUserAgent(customUa)
                    showAddUaDialog = false
                }) {
                    Text(stringResource(R.string.add), color = palette.ink)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddUaDialog = false }) {
                    Text(stringResource(R.string.cancel), color = palette.mutedText)
                }
            }
        )
    }
}

@Composable
private fun SegmentedThreadBar(
    count: Int,
    maxCount: Int,
    enabled: Boolean,
    palette: AddSheetPalette,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val visualSegments = 16
    val haptics = LocalHapticFeedback.current
    var barWidthPx by remember { mutableIntStateOf(0) }
    val latestCount by rememberUpdatedState(count)
    val latestMax by rememberUpdatedState(maxCount.coerceAtLeast(1))
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnSelect by rememberUpdatedState(onSelect)

    val pickIndex: (Float) -> Unit = { x ->
        if (latestEnabled && barWidthPx > 0) {
            val fraction = (x / barWidthPx.toFloat()).coerceIn(0f, 0.9999f)
            val chosen = (floor(fraction * latestMax).toInt() + 1).coerceIn(1, latestMax)
            if (chosen != latestCount) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                latestOnSelect(chosen)
            }
        }
    }

    val filledSegments = if (maxCount <= visualSegments) {
        count.coerceIn(0, visualSegments)
    } else {
        kotlin.math.ceil((count.toFloat() / maxCount.toFloat()) * visualSegments).toInt()
            .coerceIn(if (count > 0) 1 else 0, visualSegments)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .height(26.dp)
            .onSizeChanged { barWidthPx = it.width }
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pickIndex(down.position.x)
                    val pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        change.consume()
                        pickIndex(change.position.x)
                    }
                }
            }
    ) {
        for (i in 1..visualSegments) {
            val filled = i <= filledSegments
            val segColor by animateColorAsState(
                targetValue = if (filled) palette.ink else palette.emptySegmentBg,
                animationSpec = tween(durationMillis = 90),
                label = "threadSeg_$i"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(segColor)
            )
        }
    }
}

@Composable
private fun MonochromeInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: AddSheetPalette,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.fieldBg)
            .padding(start = 16.dp, end = if (trailing != null) 8.dp else 16.dp)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.5.sp,
                    color = palette.ink
                ),
                cursorBrush = SolidColor(palette.ink),
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(4.dp))
            trailing()
        }
    }
}

@Composable
private fun SheetSettingRow(
    label: String,
    value: String,
    palette: AddSheetPalette,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showChevron: Boolean = false,
    chevronRotated: Boolean = false,
    onClick: () -> Unit
) {
    val rotation by animateFloatAsState(
        targetValue = if (chevronRotated) 90f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "rowChevron"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = palette.ink,
                maxLines = 1
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.mutedText,
                    maxLines = 1
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (value.isNotEmpty()) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = palette.mutedText,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = rotation }
                )
            }
        }
    }
}

@Composable
private fun MonochromeSwitch(
    checked: Boolean,
    palette: AddSheetPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.ink else palette.switchOffTrack,
        animationSpec = tween(160),
        label = "monoSwitchTrack"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) palette.inverseInk else Color.White,
        animationSpec = tween(160),
        label = "monoSwitchThumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "monoSwitchOffset"
    )
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .width(46.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
private fun PinnedDownloadDock(
    palette: AddSheetPalette,
    onDownload: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(CircleShape)
            .background(palette.ink)
            .clickable(onClick = onDownload)
            .padding(start = 20.dp, end = 6.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_download),
            contentDescription = stringResource(R.string.download),
            tint = palette.inverseInk,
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
            color = palette.inverseInk,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(palette.inverseInk)
                .bounceClickable(shape = CircleShape, onClick = onClose)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.close),
                tint = palette.ink,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
