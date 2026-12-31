package com.chandyou.downloadman.ui.browser

import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockEngine
import com.chandyou.downloadman.ui.components.ModernSectionCard
import com.chandyou.downloadman.ui.components.appleRubberBandOverscroll
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.theme.DisplayFontFamily
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface TabsGridItem {
    val key: String

    data class SingleTab(val tab: BrowserTab) : TabsGridItem {
        override val key: String = "tab_${tab.id}"
    }

    data class GroupTile(val group: TabGroup, val tabs: List<BrowserTab>) : TabsGridItem {
        override val key: String = "grp_${group.id}"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ModernTabsOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    groups: List<TabGroup>,
    thumbnails: Map<String, Bitmap>,
    hasClosedTabToReopen: Boolean,
    onSelectTab: (String) -> Unit,
    onNewTab: (groupId: String?) -> Unit,
    onCloseTab: (String) -> Unit,
    onReopenClosedTab: () -> Unit,
    onCreateGroup: (name: String, initialTabId: String?, colorArgb: Long) -> Unit,
    onRenameGroup: (String, String) -> Unit,
    onSetGroupColor: (String, Long) -> Unit,
    onAssignTabToGroup: (String, String?) -> Unit,
    onGroupTabsTogether: (sourceTabId: String, targetTabId: String) -> Unit,
    onDeleteGroup: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val tabClosedText = stringResource(R.string.tab_closed)
    val undoText = stringResource(R.string.undo)

    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var actionTargetTab by remember { mutableStateOf<BrowserTab?>(null) }
    var confirmCloseTab by remember { mutableStateOf<BrowserTab?>(null) }
    var showCreateGroupForTabId by remember { mutableStateOf<String?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<TabGroup?>(null) }
    var deletingGroup by remember { mutableStateOf<TabGroup?>(null) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backFromRight by remember { mutableStateOf(false) }

    // Drag-to-group state
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var hoverTargetKey by remember { mutableStateOf<String?>(null) }

    val activeGroup = remember(groups, selectedGroupId) {
        groups.firstOrNull { it.id == selectedGroupId }
    }

    val gridItems = remember(tabs, groups, selectedGroupId) {
        if (selectedGroupId != null) {
            tabs.filter { it.groupId == selectedGroupId }.map { TabsGridItem.SingleTab(it) }
        } else {
            val out = ArrayList<TabsGridItem>()
            val addedGroups = HashSet<String>()
            val validGroupIds = groups.associateBy { it.id }
            tabs.forEach { tab ->
                val gid = tab.groupId
                val grp = if (gid != null) validGroupIds[gid] else null
                if (grp != null) {
                    if (addedGroups.add(grp.id)) {
                        val groupMembers = tabs.filter { it.groupId == grp.id }
                        out.add(TabsGridItem.GroupTile(grp, groupMembers))
                    }
                } else {
                    out.add(TabsGridItem.SingleTab(tab))
                }
            }
            out
        }
    }

    fun closeTabWithUndo(tabId: String) {
        onCloseTab(tabId)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = tabClosedText,
                actionLabel = undoText,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onReopenClosedTab()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        PredictiveBackHandler { progress ->
            try {
                progress.collect { ev ->
                    backProgress = ev.progress.coerceIn(0f, 1f)
                    backFromRight = ev.swipeEdge == BackEventCompat.EDGE_RIGHT
                }
                backProgress = 0f
                if (selectedGroupId != null) {
                    selectedGroupId = null
                } else {
                    onDismiss()
                }
            } catch (_: CancellationException) {
                backProgress = 0f
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (backProgress > 0.001f) {
                        val s = 1f - backProgress * 0.06f
                        scaleX = s
                        scaleY = s
                        val shiftPx = 32.dp.toPx() * backProgress
                        translationX = if (backFromRight) -shiftPx else shiftPx
                        alpha = 1f - backProgress * 0.16f
                    }
                },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .padding(top = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        if (selectedGroupId != null) {
                            IconButton(onClick = {
                                selectedGroupId = null
                            }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.back)
                                )
                            }
                        }
                        Text(
                            text = activeGroup?.name ?: stringResource(R.string.tabs),
                            fontFamily = DisplayFontFamily,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (hasClosedTabToReopen) {
                            IconButton(onClick = onReopenClosedTab) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = stringResource(R.string.reopen_closed_tab),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.new_group),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(CircleShape)
                                .bounceClickable(shape = CircleShape) {
                                    showCreateGroupForTabId = null
                                    showCreateGroupDialog = true
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    // Group quick-jump strip (shown only when groups exist)
                    if (groups.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            groups.forEach { grp ->
                                val count = tabs.count { it.groupId == grp.id }
                                TabFilterPill(
                                    label = grp.name,
                                    count = count,
                                    selected = selectedGroupId == grp.id,
                                    accentColor = Color(grp.colorArgb),
                                    onClick = { selectedGroupId = grp.id },
                                    onLongClick = { editingGroup = grp }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = activeGroup != null) {
                        activeGroup?.let { grp ->
                            ModernSectionCard(
                                cornerRadius = 16.dp,
                                contentPaddingVertical = 6.dp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(grp.colorArgb))
                                    )
                                    Text(
                                        text = grp.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { editingGroup = grp }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.rename_group), modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(onClick = { deletingGroup = grp }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete_group), modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                run {
                    val groupsById = remember(groups) { groups.associateBy { it.id } }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .appleRubberBandOverscroll()
                    ) {
                        items(gridItems, key = { it.key }, contentType = { "tab_grid_item" }) { item ->
                            when (item) {
                                is TabsGridItem.GroupTile -> {
                                    val isDropHovered = hoverTargetKey == item.key
                                    GroupPreviewTile(
                                        group = item.group,
                                        members = item.tabs,
                                        thumbnails = thumbnails,
                                        isDropHovered = isDropHovered,
                                        onOpenGroup = {
                                            selectedGroupId = item.group.id
                                        },
                                        onLongClick = { editingGroup = item.group },
                                        modifier = Modifier.onGloballyPositioned { coords ->
                                            cardBounds[item.key] = coords.boundsInRoot()
                                        }
                                    )
                                }
                                is TabsGridItem.SingleTab -> {
                                    val tab = item.tab
                                    val isDraggingThis = draggingTabId == tab.id
                                    val isDropHovered = hoverTargetKey == item.key && !isDraggingThis
                                    MinimalTabCard(
                                        tab = tab,
                                        thumbnail = thumbnails[tab.id],
                                        isActive = tab.id == activeTabId,
                                        group = if (selectedGroupId != null) null else groupsById[tab.groupId],
                                        isDragging = isDraggingThis,
                                        isDropHovered = isDropHovered,
                                        dragOffset = if (isDraggingThis) dragOffset else Offset.Zero,
                                        onSelect = { onSelectTab(tab.id) },
                                        onLongClick = { actionTargetTab = tab },
                                        onClose = { closeTabWithUndo(tab.id) },
                                        onSwipeLeftClose = { confirmCloseTab = tab },
                                        onDragStart = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggingTabId = tab.id
                                            dragOffset = Offset.Zero
                                            hoverTargetKey = null
                                        },
                                        onDragDelta = { delta ->
                                            dragOffset += delta
                                            val sourceRect = cardBounds[item.key]
                                            if (sourceRect != null) {
                                                val pointerCenter = sourceRect.center + dragOffset
                                                hoverTargetKey = cardBounds.entries.firstOrNull { (k, rect) ->
                                                    k != item.key && rect.contains(pointerCenter)
                                                }?.key
                                            }
                                        },
                                        onDragEnd = {
                                            val targetKey = hoverTargetKey
                                            val sourceId = draggingTabId
                                            draggingTabId = null
                                            dragOffset = Offset.Zero
                                            hoverTargetKey = null
                                            if (sourceId != null && targetKey != null) {
                                                when {
                                                    targetKey.startsWith("tab_") -> {
                                                        val targetTabId = targetKey.removePrefix("tab_")
                                                        onGroupTabsTogether(sourceId, targetTabId)
                                                    }
                                                    targetKey.startsWith("grp_") -> {
                                                        val targetGroupId = targetKey.removePrefix("grp_")
                                                        onAssignTabToGroup(sourceId, targetGroupId)
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            draggingTabId = null
                                            dragOffset = Offset.Zero
                                            hoverTargetKey = null
                                        },
                                        modifier = Modifier
                                            .zIndex(if (isDraggingThis) 10f else 0f)
                                            .onGloballyPositioned { coords ->
                                                cardBounds[item.key] = coords.boundsInRoot()
                                            }
                                    )
                                }
                            }
                        }
                        item(key = "new_tab_tile", contentType = "new_tab_tile") {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.76f)
                                    .bounceClickable(shape = RoundedCornerShape(20.dp)) {
                                        onNewTab(selectedGroupId)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_add),
                                        contentDescription = stringResource(R.string.new_tab),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmCloseTab?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmCloseTab = null },
            title = { Text(stringResource(R.string.close_tab_title)) },
            text = {
                Text(
                    text = target.title.ifBlank { AdblockEngine.extractHost(target.url).ifBlank { stringResource(R.string.close_tab_confirm) } },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmCloseTab = null
                    closeTabWithUndo(target.id)
                }) {
                    Text(stringResource(R.string.close))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCloseTab = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    actionTargetTab?.let { tab ->
        ModalBottomSheet(onDismissRequest = { actionTargetTab = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = tab.title.ifBlank { AdblockEngine.extractHost(tab.url).ifBlank { stringResource(R.string.new_tab) } },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ListItem(
                    headlineContent = { Text(stringResource(R.string.new_group)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(22.dp)) },
                    modifier = Modifier.combinedClickable(onClick = {
                        actionTargetTab = null
                        showCreateGroupForTabId = tab.id
                        showCreateGroupDialog = true
                    })
                )
                if (tab.groupId != null) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.remove_from_group)) },
                        leadingContent = { Icon(Icons.Rounded.Close, contentDescription = null) },
                        modifier = Modifier.combinedClickable(onClick = {
                            actionTargetTab = null
                            onAssignTabToGroup(tab.id, null)
                        })
                    )
                }
                groups.forEach { grp ->
                    ListItem(
                        headlineContent = { Text(grp.name) },
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(grp.colorArgb))
                            )
                        },
                        modifier = Modifier.combinedClickable(onClick = {
                            actionTargetTab = null
                            onAssignTabToGroup(tab.id, grp.id)
                        })
                    )
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        GroupEditorDialog(
            title = stringResource(R.string.new_group),
            initialName = "",
            initialColor = TabGroup.GROUP_COLORS[groups.size % TabGroup.GROUP_COLORS.size],
            onConfirm = { name, colorArgb ->
                onCreateGroup(name, showCreateGroupForTabId, colorArgb)
                showCreateGroupDialog = false
                showCreateGroupForTabId = null
            },
            onDismiss = {
                showCreateGroupDialog = false
                showCreateGroupForTabId = null
            }
        )
    }

    editingGroup?.let { grp ->
        GroupEditorDialog(
            title = stringResource(R.string.rename_group),
            initialName = grp.name,
            initialColor = grp.colorArgb,
            onConfirm = { name, colorArgb ->
                onRenameGroup(grp.id, name)
                onSetGroupColor(grp.id, colorArgb)
                editingGroup = null
            },
            onDismiss = { editingGroup = null }
        )
    }

    deletingGroup?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text(target.name) },
            text = { Text(stringResource(R.string.delete_group)) },
            confirmButton = {
                TextButton(onClick = {
                    if (selectedGroupId == target.id) {
                        selectedGroupId = null
                    }
                    onDeleteGroup(target.id, true)
                    deletingGroup = null
                }) {
                    Text(stringResource(R.string.close_group_tabs))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (selectedGroupId == target.id) {
                        selectedGroupId = null
                    }
                    onDeleteGroup(target.id, false)
                    deletingGroup = null
                }) {
                    Text(stringResource(R.string.ungroup_tabs_only))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupPreviewTile(
    group: TabGroup,
    members: List<BrowserTab>,
    thumbnails: Map<String, Bitmap>,
    isDropHovered: Boolean,
    onOpenGroup: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isDropHovered) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "grpDropScale"
    )
    val accent = Color(group.colorArgb)
    val previewTabs = members.take(4)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isDropHovered) 2.4.dp else 1.2.dp,
            color = accent.copy(alpha = if (isDropHovered) 1f else 0.72f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onOpenGroup, onLongClick = onLongClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 2x2 preview grid of first 4 tabs
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            ) {
                for (rowIdx in 0..1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        for (colIdx in 0..1) {
                            val tab = previewTabs.getOrNull(rowIdx * 2 + colIdx)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                if (tab != null) {
                                    val bmp = thumbnails[tab.id]
                                    if (bmp != null && !bmp.isRecycled) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = tab.title,
                                            contentScale = ContentScale.Crop,
                                            alignment = Alignment.TopCenter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        val host = AdblockEngine.extractHost(tab.url).ifBlank { tab.title }
                                        Text(
                                            text = host.take(2).uppercase().ifBlank { "DM" },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom scrim with group dot, name, and count
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.94f)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = group.name,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = members.size.toString(),
                        color = Color.White,
                        style = TabularNumeralStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabFilterPill(
    label: String,
    count: Int,
    selected: Boolean,
    accentColor: Color?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = tween(160),
        label = "tabPillBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(160),
        label = "tabPillFg"
    )
    Surface(
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.8.dp,
            color = accentColor?.copy(alpha = if (selected) 0.9f else 0.45f)
                ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        ) {
            if (accentColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = count.toString(),
                style = TabularNumeralStyle.copy(fontSize = 11.sp),
                color = fg.copy(alpha = 0.7f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalTabCard(
    tab: BrowserTab,
    thumbnail: Bitmap?,
    isActive: Boolean,
    group: TabGroup?,
    isDragging: Boolean,
    isDropHovered: Boolean,
    dragOffset: Offset,
    onSelect: () -> Unit,
    onLongClick: () -> Unit,
    onClose: () -> Unit,
    onSwipeLeftClose: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val closeThresholdPx = with(density) { 88.dp.toPx() }
    var swipeLeftPx by remember(tab.id) { mutableFloatStateOf(0f) }

    val host = remember(tab.url) { AdblockEngine.extractHost(tab.url).ifBlank { tab.url } }
    val title = tab.title.ifBlank { host.ifBlank { stringResource(R.string.new_tab) } }
    val dropScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 0.94f
            isDropHovered -> 1.05f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "tabCardScale"
    )
    val borderColor = when {
        isDropHovered -> MaterialTheme.colorScheme.onSurface
        isActive -> MaterialTheme.colorScheme.onSurface
        group != null -> Color(group.colorArgb).copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
    ) {
        if (swipeLeftPx < -12f) {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(end = 18.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(if (isActive || isDropHovered) 2.2.dp else 0.9.dp, borderColor),
            shadowElevation = if (isDragging) 14.dp else 0.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = if (isDragging) dragOffset.x else swipeLeftPx
                    translationY = if (isDragging) dragOffset.y else 0f
                    scaleX = dropScale
                    scaleY = dropScale
                    alpha = if (isDragging) 0.92f else (1f - (-swipeLeftPx / (closeThresholdPx * 2.5f))).coerceIn(0.45f, 1f)
                }
                .pointerInput(tab.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeLeftPx < -closeThresholdPx) {
                                onSwipeLeftClose()
                            }
                            swipeLeftPx = 0f
                        },
                        onDragCancel = { swipeLeftPx = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            val next = (swipeLeftPx + dragAmount).coerceIn(-closeThresholdPx * 1.4f, 0f)
                            swipeLeftPx = next
                        }
                    )
                }
                .pointerInput(tab.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragCancel() },
                        onDrag = { change, amount ->
                            change.consume()
                            onDragDelta(amount)
                        }
                    )
                }
                .clip(RoundedCornerShape(20.dp))
                .combinedClickable(onClick = onSelect, onLongClick = onLongClick)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Dedicated top card bar so the close X never overlaps the webpage's own top-right menu icon.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(start = 10.dp, end = 4.dp)
                ) {
                    if (group != null) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(group.colorArgb))
                        )
                    }
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .bounceClickable(shape = CircleShape, onClick = onClose)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (thumbnail != null && !thumbnail.isRecycled) {
                        Image(
                            bitmap = thumbnail.asImageBitmap(),
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            val monogram = host.take(2).uppercase().ifBlank { "DM" }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = monogram,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    if (host.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = host,
                                color = Color.White.copy(alpha = 0.82f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupEditorDialog(
    title: String,
    initialName: String,
    initialColor: Long,
    onConfirm: (name: String, colorArgb: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf(initialName) }
    var chosenColor by remember { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.group_name)) },
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.group_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TabGroup.GROUP_COLORS.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (chosenColor == argb) 2.5.dp else 0.dp,
                                    color = if (chosenColor == argb) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .bounceClickable(shape = CircleShape) { chosenColor = argb }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = input.isNotBlank(),
                onClick = { onConfirm(input.trim(), chosenColor) }
            ) {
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
