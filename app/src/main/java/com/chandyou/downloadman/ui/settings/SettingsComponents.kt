package com.chandyou.downloadman.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.ui.components.appleRubberBandOverscroll
import com.chandyou.downloadman.ui.theme.DisplayFontFamily
import com.chandyou.downloadman.ui.theme.LocalIsDarkTheme
import kotlin.math.floor
import kotlin.math.roundToInt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.settings.ThemeMode
import com.chandyou.downloadman.ui.components.ModernSwitch

@Composable
internal fun SettingsCategoryItem(
    @DrawableRes iconRes: Int,
    title: String,
    trailingText: String? = null,
    showChevron: Boolean = true,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val bgColor = when {
        selected && isDark -> Color(0xFF222222)
        selected && !isDark -> Color(0xFFE0E0E0)
        else -> Color.Transparent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
internal fun SettingsHairlineDivider() {
    HorizontalDivider(
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
internal fun SettingsValueRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 12.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun SettingsActionRow(
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun SettingsDirectoryRow(
    dirName: String,
    showReset: Boolean,
    onReset: () -> Unit,
    onBrowse: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(
            painterResource(R.drawable.ic_folder),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = dirName,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showReset) {
            OutlinedButton(
                onClick = onReset,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(stringResource(R.string.reset), style = MaterialTheme.typography.labelMedium)
            }
        }
        androidx.compose.material3.Button(
            onClick = onBrowse,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.onSurface,
                contentColor = MaterialTheme.colorScheme.surface
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Text(stringResource(R.string.browse), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun <T> ModernSegmentedSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            options.forEach { (key, label) ->
                val isSelected = selected == key
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    animationSpec = tween(200),
                    label = "segBg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "segFg"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable { onSelect(key) }
                        .padding(vertical = 9.dp, horizontal = 8.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        ModernSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

/**
 * Segmented discrete bar selector matching the New Download thread bars.
 */
@Composable
internal fun SettingsSegmentedBarRow(
    label: String,
    valueText: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    segments: Int = 12,
    snapStep: Int = 1,
    onValueClick: (() -> Unit)? = null,
    onValueChange: (Int) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val filledColor = if (isDark) Color.White else Color.Black
    val emptyColor = if (isDark) Color(0xFF2A2A2A) else Color(0xFFDEDEDE)
    val haptics = LocalHapticFeedback.current
    var barWidthPx by remember { mutableIntStateOf(0) }
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)

    val span = (maxValue - minValue).coerceAtLeast(1)
    val filledCount = ((((value - minValue).toFloat() / span.toFloat()) * (segments - 1)).roundToInt() + 1)
        .coerceIn(1, segments)

    val pickSegment: (Float) -> Unit = { x ->
        if (barWidthPx > 0) {
            val fraction = (x / barWidthPx.toFloat()).coerceIn(0f, 0.9999f)
            val segIdx = floor(fraction * segments).toInt().coerceIn(0, segments - 1)
            val rawMapped = (minValue + (segIdx.toFloat() / (segments - 1).coerceAtLeast(1).toFloat()) * span)
                .roundToInt()
            val mapped = if (snapStep > 1) {
                (((rawMapped - minValue).toFloat() / snapStep).roundToInt() * snapStep + minValue)
                    .coerceIn(minValue, maxValue)
            } else {
                rawMapped.coerceIn(minValue, maxValue)
            }
            if (mapped != latestValue) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                latestOnChange(mapped)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onValueClick != null) Modifier.clickable(onClick = onValueClick) else Modifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .onSizeChanged { barWidthPx = it.width }
                .pointerInput(segments, minValue, maxValue) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pickSegment(down.position.x)
                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                            pickSegment(change.position.x)
                        }
                    }
                }
        ) {
            for (i in 1..segments) {
                val filled = i <= filledCount
                val segColor by animateColorAsState(
                    targetValue = if (filled) filledColor else emptyColor,
                    animationSpec = tween(durationMillis = 80),
                    label = "settingsSeg_$i"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(segColor)
                )
            }
        }
    }
}

/**
 * Monochrome sub-setting page shell matching design #3 with single collapsing Space Grotesk title:
 * big bold hero word at rest shrinks smoothly into the compact top bar next to the back arrow on scroll.
 */
@Composable
internal fun SettingsHeroSubPage(
    heroTitle: String,
    onBack: () -> Unit,
    bottomPaddingDp: Int = 24,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val pageBg = if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
    val sheetBg = if (isDark) Color(0xFF111111) else Color(0xFFF2F2F2)
    val primaryText = if (isDark) Color.White else Color.Black
    val scrollState = rememberScrollState()
    val collapseRangePx = with(LocalDensity.current) { 72.dp.toPx() }
    val collapseProvider: () -> Float = {
        (scrollState.value.toFloat() / collapseRangePx).coerceIn(0f, 1f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
    ) {
        // Minimal top row: back arrow + collapsing title that fades in only once scrolled.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.back),
                    tint = primaryText
                )
            }
            Text(
                text = heroTitle,
                fontFamily = DisplayFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .graphicsLayer {
                        val c = collapseProvider()
                        alpha = ((c - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        translationY = (1f - c) * 14f
                    }
            )
        }

        // Scrollable container: big hero word smoothly collapses upward as the sheet scrolls up.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .appleRubberBandOverscroll()
                .verticalScroll(scrollState)
        ) {
            Text(
                text = heroTitle,
                fontFamily = DisplayFontFamily,
                fontSize = 44.sp,
                lineHeight = 48.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.4).sp,
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)
                    .graphicsLayer {
                        val c = collapseProvider()
                        alpha = (1f - c * 1.45f).coerceIn(0f, 1f)
                        val s = 1f - 0.16f * c
                        scaleX = s
                        scaleY = s
                        translationY = -c * 18f
                    }
            )

            // Single elevated rounded-top flat neutral sheet (#F2F2F2 light / #111111 dark, zero border)
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = sheetBg,
                contentColor = primaryText,
                modifier = Modifier
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 10.dp, bottom = bottomPaddingDp.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
internal fun <T> SettingsChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val primary = if (isDark) Color.White else Color.Black
    val muted = if (isDark) Color(0xFF8A8A8A) else Color(0xFF666666)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (isDark) Color(0xFF141414) else Color.White,
        title = {
            Text(
                text = title,
                color = primary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (key, label) ->
                    val isSelected = key == selected
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(key)
                                onDismiss()
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = {
                                onSelect(key)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = primary,
                                unselectedColor = muted
                            )
                        )
                        Text(
                            text = label,
                            color = if (isSelected) primary else muted,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = primary)
            }
        }
    )
}

internal fun themeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}
