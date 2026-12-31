package com.chandyou.downloadman.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Monochrome Apple/iOS-inspired pill switch matching the HTML mockups.
 */
@Composable
fun ModernSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val trackColor = animateColorAsState(
        targetValue = when {
            checked && enabled -> MaterialTheme.colorScheme.onSurface
            checked && !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
        },
        animationSpec = tween(200),
        label = "modernSwitchTrack"
    )
    val thumbColor = animateColorAsState(
        targetValue = when {
            checked && enabled -> MaterialTheme.colorScheme.surface
            checked && !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
            enabled -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        },
        animationSpec = tween(180),
        label = "modernSwitchThumb"
    )
    val density = LocalDensity.current
    val thumbOffsetPx = animateFloatAsState(
        targetValue = with(density) { (if (checked) 20.dp else 2.dp).toPx() },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "modernSwitchOffset"
    )
    val borderColor = if (checked) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .size(width = 46.dp, height = 26.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRoundRect(
                    color = trackColor.value,
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
            }
            .border(1.dp, borderColor, CircleShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = thumbOffsetPx.value }
                .size(20.dp)
                .drawBehind { drawCircle(color = thumbColor.value) }
        )
    }
}
