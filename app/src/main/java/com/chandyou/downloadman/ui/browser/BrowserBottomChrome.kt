package com.chandyou.downloadman.ui.browser

import android.graphics.Canvas as AndroidCanvas
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockEngine
import com.chandyou.downloadman.ui.components.bounceClickable
import kotlinx.coroutines.launch
import java.net.URL
import kotlin.math.abs


@Composable
private fun DockIconButton(
    isActive: Boolean = false,
    enabled: Boolean = true,
    badgeCount: Int = 0,
    showDot: Boolean = false,
    buttonSize: androidx.compose.ui.unit.Dp = 38.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (tint: Color) -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        animationSpec = tween(180),
        label = "dockBtnBg"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.surface
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(180),
        label = "dockBtnTint"
    )

    val clickMod = if (onLongClick != null && enabled) {
        Modifier
            .clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.bounceClickable(enabled = enabled, pressedScale = 0.84f, shape = CircleShape, onClick = onClick)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .background(bgColor)
            .then(clickMod)
    ) {
        content(iconTint)
        if (badgeCount > 0) {
            Surface(
                shape = CircleShape,
                color = if (isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                contentColor = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-1).dp, y = 2.dp)
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface)
            )
        }
    }
}

@Composable
internal fun BrowserBottomChrome(
    currentUrl: String,
    host: String,
    showCustomStartPage: Boolean,
    isSecure: Boolean,
    isLoading: Boolean,
    progress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    activeDownloadCount: Int,
    detectedVideoCount: Int,
    showVideoDetectorIcon: Boolean,
    tabCount: Int,
    blockedCount: Int,
    shieldsActive: Boolean,
    activeGroup: TabGroup?,
    activeGroupTabs: List<BrowserTab>,
    activeTabId: String,
    showShieldsPopup: Boolean,
    onToggleShieldsPopup: () -> Unit,
    showMenu: Boolean,
    onToggleMenuPopup: () -> Unit,
    showDownloadsPopup: Boolean,
    onToggleDownloadsPopup: () -> Unit,
    showVideosPopup: Boolean,
    onToggleVideosPopup: () -> Unit,
    onOpenUrlEditor: () -> Unit,
    onSelectGroupTab: (String) -> Unit,
    onNewTabInGroup: (String) -> Unit,
    onStopOrReload: () -> Unit,
    onBack: () -> Unit,
    onGoForward: () -> Unit,
    onOpenVideoOnly: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val displayLabel = remember(host, currentUrl, showCustomStartPage) {
        when {
            showCustomStartPage -> ""
            host.isNotBlank() -> host
            currentUrl.isNotBlank() && !currentUrl.equals("about:blank", ignoreCase = true) -> currentUrl
            else -> ""
        }
    }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val dockSurfaceColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f)
    val dockBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    val startDockBg = if (isDark) Color.White else Color.Black
    val startDockFg = if (isDark) Color.Black else Color.White

    Column(
        verticalArrangement = Arrangement.spacedBy(if (showCustomStartPage) 6.dp else 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                horizontal = if (showCustomStartPage) 16.dp else 12.dp,
                vertical = if (showCustomStartPage) 6.dp else 10.dp
            )
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        if (showCustomStartPage) {
            // Start-page dock matching design #1: white pill "Search or type URL" + black circle arrow
            Surface(
                shape = CircleShape,
                color = startDockBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .bounceClickable(shape = CircleShape, onClick = onOpenUrlEditor)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_or_type_url),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = startDockFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(startDockFg)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.search_or_type_url),
                            tint = startDockBg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else {
            // Row 1: Floating URL pill (Shields + swipeable centered host pill + 3-dot Menu)
            Surface(
                shape = CircleShape,
                color = dockSurfaceColor,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                border = dockBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp)
                    ) {
                        DockIconButton(
                            isActive = showShieldsPopup,
                            badgeCount = if (shieldsActive && blockedCount > 0) blockedCount else 0,
                            onClick = onToggleShieldsPopup
                        ) { tint ->
                            Icon(
                                painter = painterResource(if (shieldsActive) R.drawable.ic_shields_on else R.drawable.ic_shields_off),
                                contentDescription = stringResource(R.string.shields),
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(onClick = onOpenUrlEditor)
                                .padding(horizontal = 8.dp)
                        ) {
                            if (currentUrl.isNotBlank() && !isSecure) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = stringResource(R.string.unsafe_site),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            } else if (displayLabel.isBlank()) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = displayLabel.ifBlank {
                                    stringResource(R.string.browser_search_or_url)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (displayLabel.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        DockIconButton(
                            isActive = showMenu,
                            onClick = onToggleMenuPopup
                        ) { tint ->
                            Icon(
                                painter = painterResource(R.drawable.ic_more),
                                contentDescription = stringResource(R.string.more_options),
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    if (isLoading) {
                        LinearProgressIndicator(
                            progress = { (progress / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.onSurface,
                            trackColor = Color.Transparent,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .height(2.dp)
                        )
                    }
                }
            }
        }

        // Row 2: Bottom Nav (bare 5-icon bar on start page; capsule bar on websites) with swipeable Actions <-> Tab-icons dual panel.
        val groupAccent = activeGroup?.let { Color(it.colorArgb) }
        val scope = rememberCoroutineScope()
        // Persist open state across tab switches so quick switching stays in tab-switcher mode.
        val panelFraction = remember { androidx.compose.animation.core.Animatable(0f) }
        val tabStripScrollState = rememberScrollState()
        val navBarBorder = if (showCustomStartPage) {
            null
        } else if (groupAccent != null && activeGroupTabs.size > 1) {
            BorderStroke(1.dp, groupAccent.copy(alpha = 0.55f))
        } else {
            dockBorder
        }
        Surface(
            shape = CircleShape,
            color = if (showCustomStartPage) Color.Transparent else dockSurfaceColor,
            tonalElevation = if (showCustomStartPage) 0.dp else 8.dp,
            shadowElevation = if (showCustomStartPage) 0.dp else 10.dp,
            border = navBarBorder,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (showCustomStartPage) 48.dp else 54.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .pointerInput(activeGroupTabs.size) {
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val touchSlop = viewConfiguration.touchSlop
                        val velocityTracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)
                            var dragging = false
                            var lastX = down.position.x
                            val pointerId = down.id
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (!change.pressed) {
                                    if (dragging) {
                                        change.consume()
                                        val vx = velocityTracker.calculateVelocity().x
                                        val target = when {
                                            vx < -300f -> 1f
                                            vx > 300f -> 0f
                                            panelFraction.value >= 0.22f -> 1f
                                            else -> 0f
                                        }
                                        if (target == 1f && panelFraction.value < 0.99f) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        scope.launch {
                                            panelFraction.animateTo(
                                                targetValue = target,
                                                animationSpec = spring(
                                                    dampingRatio = 0.86f,
                                                    stiffness = 280f
                                                )
                                            )
                                        }
                                    }
                                    break
                                }
                                val dx = change.position.x - lastX
                                val totalDx = change.position.x - down.position.x
                                val totalDy = change.position.y - down.position.y
                                lastX = change.position.x
                                if (!dragging) {
                                    if (kotlin.math.abs(totalDx) > touchSlop &&
                                        kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.1f
                                    ) {
                                        val canSlide = if (panelFraction.value < 0.5f) {
                                            totalDx < 0f
                                        } else {
                                            totalDx > 0f && tabStripScrollState.value <= 8
                                        }
                                        if (canSlide) {
                                            dragging = true
                                            change.consume()
                                        }
                                    }
                                } else {
                                    change.consume()
                                    val delta = -dx / widthPx
                                    val next = (panelFraction.value + delta).coerceIn(0f, 1f)
                                    scope.launch { panelFraction.snapTo(next) }
                                }
                            }
                        }
                    }
            ) {
                val widthPx = with(density) { maxWidth.toPx() }

                // Left panel: Action buttons (physically slides off-screen to the left)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = -panelFraction.value * widthPx
                        }
                        .padding(horizontal = 8.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                        DockIconButton(enabled = canGoBack, onClick = onBack) { tint ->
                            Icon(
                                painter = painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.back),
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                        if (canGoForward) {
                            DockIconButton(onClick = onGoForward) { tint ->
                                Icon(
                                    painter = painterResource(R.drawable.ic_forward),
                                    contentDescription = stringResource(R.string.forward),
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else {
                            DockIconButton(onClick = onStopOrReload) { tint ->
                                Icon(
                                    painter = painterResource(if (isLoading) R.drawable.ic_close else R.drawable.ic_retry),
                                    contentDescription = stringResource(if (isLoading) R.string.stop_loading else R.string.reload),
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                    if (!showCustomStartPage && showVideoDetectorIcon && detectedVideoCount > 0) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                            DockIconButton(
                                isActive = showVideosPopup,
                                badgeCount = detectedVideoCount,
                                onClick = onToggleVideosPopup,
                                onLongClick = onOpenVideoOnly
                            ) { tint ->
                                Icon(
                                    painter = painterResource(R.drawable.ic_video),
                                    contentDescription = stringResource(R.string.browser_videos),
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                        DockIconButton(
                            isActive = showDownloadsPopup,
                            showDot = activeDownloadCount > 0,
                            badgeCount = activeDownloadCount,
                            onClick = onToggleDownloadsPopup
                        ) { tint ->
                            Icon(
                                painter = painterResource(R.drawable.ic_tab_completed),
                                contentDescription = stringResource(R.string.browser_downloads),
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                        DockIconButton(onClick = onOpenTabs) { tint ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.6.dp, tint),
                                color = Color.Transparent,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (tabCount > 99) "99" else tabCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                        if (showCustomStartPage) {
                            DockIconButton(
                                isActive = showMenu,
                                onClick = onToggleMenuPopup
                            ) { tint ->
                                Icon(
                                    painter = painterResource(R.drawable.ic_more),
                                    contentDescription = stringResource(R.string.more_options),
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else {
                            DockIconButton(onClick = onOpenSettings) { tint ->
                                Icon(
                                    painter = painterResource(R.drawable.ic_settings),
                                    contentDescription = stringResource(R.string.settings),
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }

                // Right panel: Open tabs icon strip (physically slides in from the right)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = (1f - panelFraction.value) * widthPx
                        }
                        .padding(horizontal = 10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClickable(shape = CircleShape) {
                                scope.launch {
                                    panelFraction.animateTo(0f, tween(200))
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.back),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(tabStripScrollState)
                    ) {
                        activeGroupTabs.forEach { tab ->
                            val isSelected = tab.id == activeTabId
                            val label = AdblockEngine.extractHost(tab.url).ifBlank { tab.title }.ifBlank { "DM" }
                            val monogram = label.take(2).uppercase()
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) (groupAccent ?: MaterialTheme.colorScheme.onSurface) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(
                                    width = if (isSelected) 0.dp else 0.8.dp,
                                    color = groupAccent?.copy(alpha = 0.55f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .size(36.dp)
                                    .bounceClickable(shape = CircleShape) {
                                        onSelectGroupTab(tab.id)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = monogram,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClickable(shape = CircleShape) {
                                onNewTabInGroup(activeGroup?.id.orEmpty())
                                scope.launch { panelFraction.animateTo(0f, tween(180)) }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = stringResource(R.string.new_tab),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrowserSideRail(
    showCustomStartPage: Boolean,
    isLoading: Boolean,
    canGoBack: Boolean,
    activeDownloadCount: Int,
    detectedVideoCount: Int,
    showVideoDetectorIcon: Boolean,
    tabCount: Int,
    blockedCount: Int,
    shieldsActive: Boolean,
    showShieldsPopup: Boolean,
    onToggleShieldsPopup: () -> Unit,
    showMenu: Boolean,
    onToggleMenuPopup: () -> Unit,
    showDownloadsPopup: Boolean,
    onToggleDownloadsPopup: () -> Unit,
    showVideosPopup: Boolean,
    onToggleVideosPopup: () -> Unit,
    onOpenUrlEditor: () -> Unit,
    onStopOrReload: () -> Unit,
    onBack: () -> Unit,
    onOpenVideoOnly: () -> Unit,
    onOpenTabs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val railBg = if (isDark) Color(0xFF141414) else Color(0xFFF2F2F2)
    val railBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    val iconSize = 19.dp
    val btnSize = 34.dp

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = railBg,
        border = railBorder,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 8.dp, horizontal = 6.dp)
            .width(44.dp)
            .fillMaxHeight()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 6.dp)
        ) {
            // Top URL button: opens full URL editor overlay when tapped
            DockIconButton(
                isActive = false,
                buttonSize = btnSize,
                onClick = onOpenUrlEditor
            ) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.open_url_bar),
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }

            if (!showCustomStartPage) {
                DockIconButton(
                    isActive = showShieldsPopup,
                    badgeCount = if (shieldsActive && blockedCount > 0) blockedCount else 0,
                    buttonSize = btnSize,
                    onClick = onToggleShieldsPopup
                ) { tint ->
                    Icon(
                        painter = painterResource(if (shieldsActive) R.drawable.ic_shields_on else R.drawable.ic_shields_off),
                        contentDescription = stringResource(R.string.shields),
                        tint = tint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            DockIconButton(enabled = canGoBack, buttonSize = btnSize, onClick = onBack) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.back),
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }

            DockIconButton(buttonSize = btnSize, onClick = onStopOrReload) { tint ->
                Icon(
                    painter = painterResource(if (isLoading) R.drawable.ic_close else R.drawable.ic_retry),
                    contentDescription = stringResource(if (isLoading) R.string.stop_loading else R.string.reload),
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }

            if (!showCustomStartPage && showVideoDetectorIcon && detectedVideoCount > 0) {
                DockIconButton(
                    isActive = showVideosPopup,
                    badgeCount = detectedVideoCount,
                    buttonSize = btnSize,
                    onClick = onToggleVideosPopup,
                    onLongClick = onOpenVideoOnly
                ) { tint ->
                    Icon(
                        painter = painterResource(R.drawable.ic_video),
                        contentDescription = stringResource(R.string.browser_videos),
                        tint = tint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            DockIconButton(
                isActive = showDownloadsPopup,
                showDot = activeDownloadCount > 0,
                badgeCount = activeDownloadCount,
                buttonSize = btnSize,
                onClick = onToggleDownloadsPopup
            ) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_tab_completed),
                    contentDescription = stringResource(R.string.browser_downloads),
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }

            DockIconButton(buttonSize = btnSize, onClick = onOpenTabs) { tint ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.5.dp, tint),
                    color = Color.Transparent,
                    modifier = Modifier.size(19.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (tabCount > 99) "99" else tabCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            DockIconButton(
                isActive = showMenu,
                buttonSize = btnSize,
                onClick = onToggleMenuPopup
            ) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_more),
                    contentDescription = stringResource(R.string.more_options),
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

@Composable
internal fun FloatingDockPopup(
    visible: Boolean,
    transformOrigin: TransformOrigin,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            initialScale = 0.92f,
            transformOrigin = transformOrigin
        ) + fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 12 },
        exit = scaleOut(
            animationSpec = tween(140),
            targetScale = 0.93f,
            transformOrigin = transformOrigin
        ) + fadeOut(tween(130)),
        modifier = modifier.padding(bottom = 6.dp)
    ) {
        val cardInteraction = remember { MutableInteractionSource() }
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.98f),
            tonalElevation = 12.dp,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = {}
            )
        ) {
            content()
        }
    }
}

