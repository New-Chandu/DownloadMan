package com.chandyou.downloadman.ui.browser

import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.BrowserBookmark
import com.chandyou.downloadman.core.settings.SitePermissionDecision
import com.chandyou.downloadman.core.settings.SitePermissionType
import com.chandyou.downloadman.ui.components.ModernSwitch
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.launch
import java.net.URL
import kotlin.math.roundToInt


internal val BrowserSheetBg = Color(0xFF141414)
internal val BrowserSheetControlBg = Color(0xFF222222)
internal val BrowserSheetDivider = Color(0xFF262626)
internal val BrowserSheetHandle = Color(0xFF4A4A4D)
internal val BrowserSheetInk = Color(0xFFFFFFFF)
internal val BrowserSheetMuted = Color(0xFF8A8A8A)

private val BrowserSheetDarkScheme = darkColorScheme(
    primary = BrowserSheetInk,
    onPrimary = Color.Black,
    background = BrowserSheetBg,
    onBackground = BrowserSheetInk,
    surface = BrowserSheetBg,
    onSurface = BrowserSheetInk,
    surfaceVariant = BrowserSheetControlBg,
    onSurfaceVariant = BrowserSheetMuted,
    surfaceContainerLowest = Color(0xFF0E0E0E),
    surfaceContainerLow = BrowserSheetBg,
    surfaceContainer = BrowserSheetControlBg,
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF333333),
    outlineVariant = BrowserSheetDivider,
    error = Color(0xFFFF6B6B),
    errorContainer = Color(0xFF3A1A1A),
    onErrorContainer = Color(0xFFFFB4B4)
)

@Composable
internal fun BrowserAnchoredSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 500.dp,
    scrollable: Boolean = true,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val closeThresholdPx = with(density) { 72.dp.toPx() }
    val maxPullUpPx = with(density) { 18.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }
    val scrollState = rememberScrollState()

    LaunchedEffect(visible) {
        if (visible) {
            dragOffsetY.snapTo(0f)
            scrollState.scrollTo(0)
        }
    }

    val settleOrDismiss: (Float) -> Unit = { velocityY ->
        if (dragOffsetY.value > closeThresholdPx || velocityY > 900f) {
            onDismiss()
        } else {
            scope.launch {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                )
            }
        }
    }

    val nestedScrollConnection = remember(closeThresholdPx, maxPullUpPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && dragOffsetY.value > 0f) {
                    val consumed = available.y.coerceAtLeast(-dragOffsetY.value)
                    scope.launch { dragOffsetY.snapTo((dragOffsetY.value + consumed).coerceAtLeast(0f)) }
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val next = (dragOffsetY.value + available.y).coerceIn(-maxPullUpPx, 600f)
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    settleOrDismiss(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
            initialOffsetY = { (it * 0.45f).roundToInt() }
        ) + fadeIn(tween(150)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
            targetOffsetY = { (it * 0.35f).roundToInt() }
        ) + fadeOut(tween(120)),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        val cardInteraction = remember { MutableInteractionSource() }
        MaterialTheme(colorScheme = BrowserSheetDarkScheme) {
            CompositionLocalProvider(LocalContentColor provides BrowserSheetInk) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = BrowserSheetBg,
                    contentColor = BrowserSheetInk,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = dragOffsetY.value
                        }
                        .nestedScroll(nestedScrollConnection)
                        .clickable(
                            interactionSource = cardInteraction,
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(visible) {
                                    detectVerticalDragGestures(
                                        onDragEnd = { settleOrDismiss(0f) },
                                        onDragCancel = { settleOrDismiss(0f) },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val next = (dragOffsetY.value + dragAmount).coerceIn(-maxPullUpPx, 600f)
                                            scope.launch { dragOffsetY.snapTo(next) }
                                        }
                                    )
                                }
                                .padding(top = 10.dp, bottom = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(BrowserSheetHandle)
                            )
                        }
                        if (scrollable) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = maxHeight)
                                    .verticalScroll(scrollState)
                                    .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                            ) {
                                content()
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = maxHeight)
                            ) {
                                content()
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FloatingShieldsCard(
    host: String,
    currentUrl: String,
    adblockEnabled: Boolean,
    sitePaused: Boolean,
    blockedCount: Int,
    aggressive: Boolean,
    sitePopupBlocked: Boolean,
    siteTimerSkipper: Boolean,
    siteClickHijackBlocked: Boolean,
    siteDarkEnabled: Boolean,
    spoofDesktop: Boolean,
    videoDetectorEnabled: Boolean,
    hostCssRuleCount: Int,
    textZoomPercent: Int,
    thirdPartyCookiesBlocked: Boolean,
    strictReferer: Boolean,
    autoClearOnClose: Boolean,
    httpsOnly: Boolean,
    hostPermissions: Map<SitePermissionType, SitePermissionDecision>,
    cookiesPreview: List<Pair<String, String>>,
    onToggleSiteShields: () -> Unit,
    onToggleSitePopupBlocker: () -> Unit,
    onToggleAggressive: (Boolean) -> Unit,
    onToggleSiteClickHijack: () -> Unit,
    onToggleSiteTimerSkipper: () -> Unit,
    onToggleSiteDarkMode: () -> Unit,
    onToggleSpoofDesktop: () -> Unit,
    onToggleVideoDetector: () -> Unit,
    onForceExtractVideo: () -> Unit,
    onChangeTextZoom: (Int) -> Unit,
    onToggleThirdPartyCookies: () -> Unit,
    onToggleStrictReferer: () -> Unit,
    onToggleAutoClearOnClose: () -> Unit,
    onCycleSitePermission: (SitePermissionType) -> Unit,
    onClearCookies: () -> Unit,
    onClearStorage: () -> Unit,
    onClearCache: () -> Unit,
    onResetPermissions: () -> Unit,
    onClearSiteData: () -> Unit,
    onToggleHttpsOnly: () -> Unit,
    onHideUi: () -> Unit,
    onBlockElement: () -> Unit,
    onClearHostBlockedElements: () -> Unit
) {
    var showMoreSection by remember { mutableStateOf(false) }
    var showSiteDataSection by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            Text(
                text = host.ifBlank { stringResource(R.string.shields) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = BrowserSheetInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            ModernSwitch(
                checked = !sitePaused,
                enabled = host.isNotBlank() && adblockEnabled,
                onCheckedChange = { onToggleSiteShields() }
            )
        }
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        ShieldSwitchRow(
            label = stringResource(R.string.adblock_aggressive),
            checked = aggressive,
            enabled = adblockEnabled && host.isNotBlank(),
            onCheckedChange = onToggleAggressive
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        ShieldSwitchRow(
            label = stringResource(R.string.shields_popup_blocker),
            checked = sitePopupBlocked,
            enabled = host.isNotBlank(),
            onCheckedChange = { onToggleSitePopupBlocker() }
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        ShieldSwitchRow(
            label = stringResource(R.string.shields_click_hijack),
            checked = siteClickHijackBlocked,
            enabled = host.isNotBlank(),
            onCheckedChange = { onToggleSiteClickHijack() }
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        ShieldSwitchRow(
            label = stringResource(R.string.shields_timer_skipper),
            checked = siteTimerSkipper,
            enabled = host.isNotBlank(),
            onCheckedChange = { onToggleSiteTimerSkipper() }
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        ShieldSwitchRow(
            label = stringResource(R.string.browser_dark_mode),
            checked = siteDarkEnabled,
            enabled = host.isNotBlank(),
            onCheckedChange = { onToggleSiteDarkMode() }
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        ShieldSwitchRow(
            label = stringResource(R.string.shields_video_detector),
            checked = videoDetectorEnabled,
            enabled = host.isNotBlank(),
            onCheckedChange = { onToggleVideoDetector() }
        )
        if (videoDetectorEnabled && host.isNotBlank()) {
            HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onForceExtractVideo)
                    .padding(vertical = 13.dp)
            ) {
                Text(
                    text = stringResource(R.string.force_extract_video),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BrowserSheetInk
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = BrowserSheetMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { showMoreSection = !showMoreSection }
                .padding(vertical = 13.dp)
        ) {
            Text(
                text = stringResource(R.string.more_label),
                style = MaterialTheme.typography.bodyMedium,
                color = BrowserSheetMuted
            )
            Icon(
                imageVector = if (showMoreSection) Icons.Rounded.ExpandLess else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = BrowserSheetMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showMoreSection) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrowserSheetControlBg,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = blockedCount.toString(),
                                style = TabularNumeralStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                color = BrowserSheetInk
                            )
                            Text(
                                text = stringResource(R.string.shields),
                                style = MaterialTheme.typography.labelSmall,
                                color = BrowserSheetMuted
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrowserSheetControlBg,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = hostCssRuleCount.toString(),
                                style = TabularNumeralStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                color = BrowserSheetInk
                            )
                            Text(
                                text = stringResource(R.string.block_element),
                                style = MaterialTheme.typography.labelSmall,
                                color = BrowserSheetMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
                ShieldSwitchRow(
                    label = stringResource(R.string.shields_spoof_desktop),
                    checked = spoofDesktop,
                    enabled = host.isNotBlank(),
                    onCheckedChange = { onToggleSpoofDesktop() }
                )
                HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
                ShieldSwitchRow(
                    label = stringResource(R.string.https_only_mode),
                    checked = httpsOnly,
                    enabled = true,
                    onCheckedChange = { onToggleHttpsOnly() }
                )
                HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
                ShieldSwitchRow(
                    label = stringResource(R.string.block_third_party_cookies),
                    checked = thirdPartyCookiesBlocked,
                    enabled = host.isNotBlank(),
                    onCheckedChange = { onToggleThirdPartyCookies() }
                )
                HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
                ShieldSwitchRow(
                    label = stringResource(R.string.strict_referer_policy),
                    checked = strictReferer,
                    enabled = host.isNotBlank(),
                    onCheckedChange = { onToggleStrictReferer() }
                )
                HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.text_size_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrowserSheetInk,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = BrowserSheetControlBg,
                            contentColor = BrowserSheetInk,
                            modifier = Modifier
                                .size(30.dp)
                                .bounceClickable(shape = CircleShape) { onChangeTextZoom(textZoomPercent - 10) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("-", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = BrowserSheetInk)
                            }
                        }
                        Text(
                            text = "$textZoomPercent%",
                            style = TabularNumeralStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                            color = BrowserSheetInk,
                            modifier = Modifier.width(44.dp),
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            shape = CircleShape,
                            color = BrowserSheetControlBg,
                            contentColor = BrowserSheetInk,
                            modifier = Modifier
                                .size(30.dp)
                                .bounceClickable(shape = CircleShape) { onChangeTextZoom(textZoomPercent + 10) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = BrowserSheetInk)
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = host.isNotBlank()) { showSiteDataSection = !showSiteDataSection }
                        .padding(vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.site_data_cookies),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (host.isNotBlank()) BrowserSheetInk else BrowserSheetMuted
                        )
                        if (host.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.cookies_count, cookiesPreview.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = BrowserSheetMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showSiteDataSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = BrowserSheetMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (showSiteDataSection && host.isNotBlank()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BrowserSheetControlBg)
                            .padding(12.dp)
                    ) {
                        ShieldSwitchRow(
                            label = stringResource(R.string.auto_clear_on_tab_close),
                            checked = autoClearOnClose,
                            enabled = true,
                            onCheckedChange = { onToggleAutoClearOnClose() }
                        )
                        Text(
                            text = stringResource(R.string.site_permissions),
                            style = MaterialTheme.typography.labelMedium,
                            color = BrowserSheetMuted
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                SitePermissionType.CAMERA to R.string.perm_camera,
                                SitePermissionType.MICROPHONE to R.string.perm_microphone,
                                SitePermissionType.LOCATION to R.string.perm_location,
                                SitePermissionType.PROTECTED_MEDIA to R.string.perm_protected_media
                            ).forEach { (permType, labelRes) ->
                                val dec = hostPermissions[permType] ?: SitePermissionDecision.ASK
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrowserSheetInk
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = when (dec) {
                                            SitePermissionDecision.ALLOW -> BrowserSheetInk
                                            SitePermissionDecision.BLOCK -> Color(0xFF3A1A1A)
                                            SitePermissionDecision.ASK -> Color(0xFF333333)
                                        },
                                        contentColor = when (dec) {
                                            SitePermissionDecision.ALLOW -> Color.Black
                                            SitePermissionDecision.BLOCK -> Color(0xFFFFB4B4)
                                            SitePermissionDecision.ASK -> BrowserSheetInk
                                        },
                                        modifier = Modifier.bounceClickable(shape = CircleShape) {
                                            onCycleSitePermission(permType)
                                        }
                                    ) {
                                        Text(
                                            text = stringResource(
                                                when (dec) {
                                                    SitePermissionDecision.ALLOW -> R.string.perm_allow
                                                    SitePermissionDecision.BLOCK -> R.string.perm_block
                                                    SitePermissionDecision.ASK -> R.string.perm_ask
                                                }
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (cookiesPreview.isNotEmpty()) {
                            Text(
                                text = cookiesPreview.take(5).joinToString(" â€¢ ") { it.first },
                                style = MaterialTheme.typography.labelSmall,
                                color = BrowserSheetMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                R.string.clear_cookies to onClearCookies,
                                R.string.clear_storage to onClearStorage,
                                R.string.clear_cache to onClearCache,
                                R.string.reset_permissions to onResetPermissions
                            ).forEach { (labelRes, action) ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF333333),
                                    contentColor = BrowserSheetInk,
                                    modifier = Modifier.bounceClickable(shape = CircleShape, onClick = action)
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = BrowserSheetInk,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onClearSiteData,
                            shape = CircleShape,
                            border = BorderStroke(0.8.dp, Color(0xFF3E3E40)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = BrowserSheetInk, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.clear_all_site_data), style = MaterialTheme.typography.labelSmall, color = BrowserSheetInk)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onBlockElement,
                        enabled = host.isNotBlank(),
                        shape = CircleShape,
                        border = BorderStroke(0.8.dp, Color(0xFF3E3E40)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = BrowserSheetInk, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.block_element),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = BrowserSheetInk
                        )
                    }
                    OutlinedButton(
                        onClick = onClearHostBlockedElements,
                        enabled = hostCssRuleCount > 0,
                        shape = CircleShape,
                        border = BorderStroke(0.8.dp, Color(0xFF3E3E40)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = BrowserSheetInk, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.shields_clear_elements, hostCssRuleCount),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = BrowserSheetInk
                        )
                    }
                }
                OutlinedButton(
                    onClick = onHideUi,
                    shape = CircleShape,
                    border = BorderStroke(0.8.dp, Color(0xFF3E3E40)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = BrowserSheetInk, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.hide_ui), style = MaterialTheme.typography.labelMedium, color = BrowserSheetInk)
                }
            }
        }
    }
}

@Composable
internal fun FloatingMenuCard(
    isLoading: Boolean,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    canGoForward: Boolean,
    onStopOrReload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onNewTab: () -> Unit,
    onEditCurrentBookmark: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onStartElementPicker: () -> Unit,
    onToggleDesktop: () -> Unit,
    onGoStartPage: () -> Unit,
    onGoForward: () -> Unit,
    onCloseBrowser: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 14.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            MenuQuickTile(
                label = stringResource(if (isLoading) R.string.stop_loading else R.string.reload),
                onClick = onStopOrReload,
                modifier = Modifier.weight(1f)
            )
            MenuQuickTile(
                label = stringResource(R.string.bookmark),
                highlighted = isBookmarked,
                onClick = onToggleBookmark,
                modifier = Modifier.weight(1f)
            )
            MenuQuickTile(
                label = stringResource(R.string.copy),
                onClick = onCopyUrl,
                modifier = Modifier.weight(1f)
            )
            MenuQuickTile(
                label = stringResource(R.string.share_url),
                onClick = onShareUrl,
                modifier = Modifier.weight(1f)
            )
        }
        MenuPopupRow(
            label = stringResource(R.string.new_tab),
            onClick = onNewTab
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        MenuPopupRow(
            label = stringResource(R.string.bookmarks),
            onClick = onOpenBookmarks
        )
        if (isBookmarked) {
            HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
            MenuPopupRow(
                label = stringResource(R.string.edit_bookmark),
                onClick = onEditCurrentBookmark
            )
        }
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        MenuPopupRow(
            label = stringResource(R.string.block_element),
            onClick = onStartElementPicker
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleDesktop)
                .padding(vertical = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.desktop_site),
                style = MaterialTheme.typography.bodyMedium,
                color = BrowserSheetInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            ModernSwitch(checked = isDesktopMode, onCheckedChange = { onToggleDesktop() })
        }
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        MenuPopupRow(
            label = stringResource(R.string.browser_start_page),
            onClick = onGoStartPage
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        MenuPopupRow(
            label = stringResource(R.string.forward),
            enabled = canGoForward,
            onClick = onGoForward
        )
        HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
        MenuPopupRow(
            label = stringResource(R.string.close),
            onClick = onCloseBrowser
        )
    }
}

@Composable
internal fun MenuQuickTile(
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) BrowserSheetInk else BrowserSheetControlBg,
        contentColor = if (highlighted) Color.Black else BrowserSheetInk,
        modifier = modifier.bounceClickable(shape = RoundedCornerShape(14.dp), onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) Color.Black else BrowserSheetMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun MenuPopupRow(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val contentColor = if (enabled) BrowserSheetInk else BrowserSheetMuted
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 13.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = BrowserSheetMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun ShieldSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) BrowserSheetInk else BrowserSheetMuted,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        ModernSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun BookmarksBottomSheet(
    bookmarks: List<BrowserBookmark>,
    onOpen: (BrowserBookmark) -> Unit,
    onUpdate: (BrowserBookmark, String, String) -> Unit,
    onShare: (List<BrowserBookmark>) -> Unit,
    onDelete: (List<BrowserBookmark>) -> Unit,
    onDismiss: () -> Unit
) {
    var editingBookmark by remember { mutableStateOf<BrowserBookmark?>(null) }
    var selectedUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedUrls.isNotEmpty()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (inSelectionMode) {
                        stringResource(R.string.selected_count, selectedUrls.size)
                    } else {
                        stringResource(R.string.bookmarks)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                if (inSelectionMode) {
                    Row {
                        if (selectedUrls.size == 1) {
                            IconButton(onClick = {
                                editingBookmark = bookmarks.firstOrNull { it.url in selectedUrls }
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_bookmark))
                            }
                        }
                        IconButton(onClick = { selectedUrls = bookmarks.map { it.url }.toSet() }) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(R.string.select_all))
                        }
                        IconButton(onClick = {
                            onShare(bookmarks.filter { it.url in selectedUrls })
                            selectedUrls = emptySet()
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_url))
                        }
                        IconButton(onClick = {
                            onDelete(bookmarks.filter { it.url in selectedUrls })
                            selectedUrls = emptySet()
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
                        }
                        IconButton(onClick = { selectedUrls = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.empty_bookmarks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(items = bookmarks, key = { it.url }, contentType = { "bookmark" }) { bookmark ->
                        val checked = bookmark.url in selectedUrls
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectionMode) {
                                            selectedUrls = if (checked) selectedUrls - bookmark.url else selectedUrls + bookmark.url
                                        } else {
                                            onOpen(bookmark)
                                        }
                                    },
                                    onLongClick = {
                                        selectedUrls = if (checked) selectedUrls - bookmark.url else selectedUrls + bookmark.url
                                    }
                                )
                                .padding(vertical = 8.dp)
                        ) {
                            if (inSelectionMode) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedUrls = if (checked) selectedUrls - bookmark.url else selectedUrls + bookmark.url
                                    }
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bookmark.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = bookmark.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!inSelectionMode) {
                                IconButton(onClick = { onShare(listOf(bookmark)) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_url))
                                }
                                IconButton(onClick = { editingBookmark = bookmark }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_bookmark))
                                }
                                IconButton(onClick = { onDelete(listOf(bookmark)) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    editingBookmark?.let { target ->
        EditBookmarkDialog(
            bookmark = target,
            onSave = { name, url ->
                onUpdate(target, name, url)
                editingBookmark = null
            },
            onDismiss = { editingBookmark = null }
        )
    }
}

@Composable
internal fun EditBookmarkDialog(
    bookmark: BrowserBookmark,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember(bookmark.url) { mutableStateOf(bookmark.name) }
    var urlInput by remember(bookmark.url) { mutableStateOf(bookmark.url) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_bookmark)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(nameInput, urlInput) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
