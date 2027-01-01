package com.chandyou.downloadman.ui.browser

import android.graphics.Canvas as AndroidCanvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chandyou.downloadman.R
import kotlin.math.roundToInt


@Composable
internal fun ElementPickerBar(
    host: String,
    selector: String?,
    preview: String?,
    chainSize: Int,
    depth: Int,
    hasBottomBar: Boolean,
    isAtTop: Boolean,
    isMinimized: Boolean,
    isVideoPicker: Boolean = false,
    onTogglePosition: () -> Unit,
    onToggleMinimized: () -> Unit,
    onDepthChange: (Int) -> Unit,
    onBlockSite: (String) -> Unit,
    onCancel: () -> Unit
) {
    val hasSelection = !selector.isNullOrBlank()
    val maxDepth = (chainSize - 1).coerceAtLeast(1)
    val actionTitle = stringResource(if (isVideoPicker) R.string.extract_video else R.string.block_element)
    val confirmLabel = stringResource(if (isVideoPicker) R.string.extract_video else R.string.block_confirm)
    val cardShape = if (isAtTop || isMinimized) {
        RoundedCornerShape(18.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    }

    if (isMinimized) {
        Surface(
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!hasBottomBar && !isAtTop) Modifier.navigationBarsPadding() else Modifier)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = onToggleMinimized,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (isAtTop) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = stringResource(R.string.expand),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onTogglePosition,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (isAtTop) Icons.Rounded.VerticalAlignBottom else Icons.Rounded.VerticalAlignTop,
                        contentDescription = stringResource(if (isAtTop) R.string.move_to_bottom else R.string.move_to_top),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Button(
                    enabled = hasSelection && (isVideoPicker || host.isNotBlank()),
                    onClick = { selector?.let(onBlockSite) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(34.dp)
                ) {
                    Text(confirmLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cancel),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        return
    }

    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        shape = cardShape
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!hasBottomBar && !isAtTop) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (hasSelection) {
                        selector!!
                    } else if (host.isNotBlank()) {
                        "$actionTitle ($host)"
                    } else {
                        actionTitle
                    },
                    style = if (hasSelection) {
                        MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onTogglePosition,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isAtTop) Icons.Rounded.VerticalAlignBottom else Icons.Rounded.VerticalAlignTop,
                        contentDescription = stringResource(if (isAtTop) R.string.move_to_bottom else R.string.move_to_top),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onToggleMinimized,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isAtTop) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(R.string.minimize),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (hasSelection && chainSize > 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.element_parent_level, depth + 1, chainSize),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = preview.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    )
                }
                Slider(
                    value = depth.toFloat().coerceIn(0f, maxDepth.toFloat()),
                    onValueChange = { onDepthChange(it.roundToInt()) },
                    valueRange = 0f..maxDepth.toFloat(),
                    steps = (chainSize - 2).coerceAtLeast(0),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    enabled = hasSelection && (isVideoPicker || host.isNotBlank()),
                    onClick = { selector?.let(onBlockSite) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(confirmLabel)
                }
            }
        }
    }
}

