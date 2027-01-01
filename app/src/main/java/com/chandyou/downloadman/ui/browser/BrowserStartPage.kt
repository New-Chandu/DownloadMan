package com.chandyou.downloadman.ui.browser

import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.SiteIconFetcher
import com.chandyou.downloadman.core.model.BrowserBookmark
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.FavoriteSite
import com.chandyou.downloadman.core.settings.SearchEnginePreset
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.ui.components.ModernSwitch
import com.chandyou.downloadman.ui.components.bounceClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowserStartPage(
    searchEngineTemplate: String,
    searchEngines: List<SearchEnginePreset>,
    favorites: List<FavoriteSite>,
    bookmarks: List<BrowserBookmark>,
    bookmarkIconPaths: Map<String, String>,
    showClipboard: Boolean,
    showWidgets: Boolean,
    showFavorites: Boolean,
    showBookmarks: Boolean,
    showEngines: Boolean,
    blockedAdsCount: Int,
    activeDownloadsCount: Int,
    bgColorArgb: Int,
    fontScalePercent: Int,
    onSelectSearchEngine: (String) -> Unit,
    onUpdateSearchEngines: (List<SearchEnginePreset>) -> Unit,
    onToggleShowClipboard: (Boolean) -> Unit,
    onToggleShowWidgets: (Boolean) -> Unit,
    onToggleShowFavorites: (Boolean) -> Unit,
    onToggleShowBookmarks: (Boolean) -> Unit,
    onToggleShowEngines: (Boolean) -> Unit,
    onUpdateBgColor: (Int) -> Unit,
    onUpdateFontScale: (Int) -> Unit,
    onNavigate: (String) -> Unit,
    onDownloadClipboardUrl: (String) -> Unit,
    onGoToDownloads: () -> Unit,
    onAddFavorite: (name: String, url: String, iconPath: String) -> Unit,
    onUpdateFavorite: (oldFav: FavoriteSite, newFav: FavoriteSite) -> Unit,
    onUpdateFavoriteIcon: (FavoriteSite, String) -> Unit,
    onRemoveFavorite: (FavoriteSite) -> Unit,
    onUpdateBookmarkIcon: (url: String, iconPath: String) -> Unit,
    onManageBookmarks: () -> Unit,
    bottomDockPaddingDp: Dp = 132.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scale = (fontScalePercent.coerceIn(80, 130)) / 100f
    val customBg = if (bgColorArgb != 0) Color(bgColorArgb) else MaterialTheme.colorScheme.background
    val isDarkBg = customBg.luminance() < 0.45f
    val cardColor = if (isDarkBg) Color(0xFF141414) else Color(0xFFF0F0F0)
    val tileCircleBg = if (isDarkBg) Color(0xFF1A1A1A) else Color(0xFFE8E8E8)
    val cardBorder = if (isDarkBg) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val primaryText = if (isDarkBg) Color(0xFFFFFFFF) else Color(0xFF000000)
    val secondaryText = if (isDarkBg) Color(0xFF8A8A8A) else Color(0xFF666666)
    val subtleControl = if (isDarkBg) Color(0xFF5C5C5C) else Color(0xFF8C8C8C)

    var isEditingFavorites by remember { mutableStateOf(false) }
    var showAddFavoriteDialog by remember { mutableStateOf(false) }
    var editingFavorite by remember { mutableStateOf<FavoriteSite?>(null) }
    var showEnginesDialog by remember { mutableStateOf(false) }
    var showEngineMenu by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var pendingIconPickCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var pendingIconPickKey by remember { mutableStateOf("custom") }
    var clipboardUrl by remember { mutableStateOf<String?>(null) }
    var clipboardText by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = pendingIconPickCallback
        val key = pendingIconPickKey
        pendingIconPickCallback = null
        if (uri != null && callback != null) {
            scope.launch {
                val saved = SiteIconFetcher.saveCustomIcon(context, uri, key)
                if (!saved.isNullOrBlank()) {
                    callback(saved)
                }
            }
        }
    }

    LaunchedEffect(showClipboard) {
        if (!showClipboard) {
            clipboardUrl = null
            clipboardText = null
            return@LaunchedEffect
        }
        val raw = runCatching {
            context.getSystemService(ClipboardManager::class.java)
                ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
        }.getOrDefault("")
        val extracted = DownloadUtils.extractPastedBrowserTarget(raw)
        val urlMatch = extracted?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
        clipboardUrl = urlMatch
        clipboardText = if (urlMatch == null && raw.isNotBlank()) {
            raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(180)
        } else {
            null
        }
    }

    val currentEngineName = remember(searchEngines, searchEngineTemplate) {
        searchEngines.firstOrNull { it.urlTemplate == searchEngineTemplate }?.name
            ?: searchEngines.firstOrNull()?.name
            ?: DownloadUtils.getHostFromUrl(searchEngineTemplate)?.substringBefore('.')
                ?.replaceFirstChar { it.uppercaseChar() }
            ?: "Google"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(customBg)
            .statusBarsPadding()
            // Leave room cleanly for the start-page dock in portrait; compact gap in landscape side-rail mode
            .navigationBarsPadding()
            .padding(bottom = bottomDockPaddingDp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 12.dp)
        ) {
            // Top area: Clean Clock + Date (left) & quiet Customize icon (right)
            if (showWidgets) {
                StartPageClockHeader(
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    subtleControl = subtleControl,
                    scale = scale,
                    onCustomize = { showCustomizeSheet = true }
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { showCustomizeSheet = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.customize_start_page),
                            tint = subtleControl,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Favorites circular icons row (long-press any tile to edit/remove)
            if (showFavorites) {
                Spacer(modifier = Modifier.height(if (showWidgets) 28.dp else 8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    favorites.forEach { fav ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .width(60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (isEditingFavorites) {
                                            editingFavorite = fav
                                        } else {
                                            onNavigate(fav.url)
                                        }
                                    },
                                    onLongClick = {
                                        editingFavorite = fav
                                    }
                                )
                        ) {
                            Box(modifier = Modifier.size(54.dp)) {
                                SiteIconBadge(
                                    pageUrl = fav.url,
                                    label = fav.name,
                                    customIconPath = fav.iconPath,
                                    bgColor = tileCircleBg,
                                    fgColor = primaryText,
                                    size = 54.dp,
                                    circular = true
                                )
                                if (isEditingFavorites) {
                                    Surface(
                                        shape = CircleShape,
                                        color = primaryText,
                                        contentColor = customBg,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .clickable { onRemoveFavorite(fav) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.remove),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = fav.name,
                                fontSize = (12f * scale).sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Dashed + Add circle
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier
                            .width(60.dp)
                            .bounceClickable(shape = RoundedCornerShape(14.dp)) {
                                showAddFavoriteDialog = true
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(54.dp)
                        ) {
                            val dashColor = if (isDarkBg) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.24f)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 1.2.dp.toPx()
                                drawCircle(
                                    color = dashColor,
                                    radius = (size.minDimension - strokeWidth) / 2f,
                                    style = Stroke(
                                        width = strokeWidth,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 8f), 0f)
                                    )
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = stringResource(R.string.add),
                                tint = secondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.add),
                            fontSize = (12f * scale).sp,
                            color = secondaryText,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (isEditingFavorites) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.done),
                        fontSize = (13f * scale).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { isEditingFavorites = false }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            // Optional Bookmarks card list (hidden automatically when empty)
            if (showBookmarks && bookmarks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(26.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.bookmarks),
                            fontSize = (13f * scale).sp,
                            fontWeight = FontWeight.Medium,
                            color = secondaryText,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                        Text(
                            text = stringResource(R.string.see_all),
                            fontSize = (13f * scale).sp,
                            fontWeight = FontWeight.Medium,
                            color = secondaryText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onManageBookmarks)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            bookmarks.take(5).forEachIndexed { index, bm ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        thickness = 0.6.dp,
                                        color = cardBorder,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                                val title = bm.name.ifBlank {
                                    DownloadUtils.getHostFromUrl(bm.url).orEmpty().ifBlank { bm.url }
                                }
                                val subtitle = bm.url.removePrefix("https://").removePrefix("http://")
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onNavigate(bm.url) },
                                            onLongClick = {
                                                pendingIconPickKey = "bm_${bm.url}"
                                                pendingIconPickCallback = { savedPath ->
                                                    onUpdateBookmarkIcon(bm.url, savedPath)
                                                }
                                                imagePicker.launch(arrayOf("image/*"))
                                            }
                                        )
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    SiteIconBadge(
                                        pageUrl = bm.url,
                                        label = title,
                                        customIconPath = bookmarkIconPaths[bm.url].orEmpty(),
                                        bgColor = tileCircleBg,
                                        fgColor = primaryText,
                                        size = 36.dp,
                                        circular = true
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            fontSize = (14.5f * scale).sp,
                                            fontWeight = FontWeight.Medium,
                                            color = primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitle,
                                            fontSize = (12.5f * scale).sp,
                                            color = secondaryText,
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
        }

        // Clipboard card pinned right above search engine selector (link -> Open/Download, text -> Search)
        if (showClipboard && clipboardUrl != null) {
            val link = clipboardUrl!!
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardColor,
                border = BorderStroke(0.8.dp, cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.copied_downloadable_link),
                            fontSize = (12f * scale).sp,
                            color = secondaryText,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = link.removePrefix("https://").removePrefix("http://"),
                            fontSize = (13.5f * scale).sp,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = primaryText,
                        contentColor = customBg,
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClickable(shape = CircleShape) {
                                onDownloadClipboardUrl(link)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_download),
                                contentDescription = stringResource(R.string.download),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = tileCircleBg,
                        contentColor = primaryText,
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClickable(shape = CircleShape) {
                                onNavigate(link)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_open_in),
                                contentDescription = stringResource(R.string.open),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        } else if (showClipboard && clipboardText != null) {
            val queryText = clipboardText!!
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardColor,
                border = BorderStroke(0.8.dp, cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .bounceClickable(shape = RoundedCornerShape(16.dp)) {
                        onNavigate(queryText)
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.clipboard_search_label),
                            fontSize = (12f * scale).sp,
                            color = secondaryText,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = queryText,
                            fontSize = (13.5f * scale).sp,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Centered subtle search engine selector ("Brave Search ⌄") pinned directly above the dock pill
        if (showEngines) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showEngineMenu = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = currentEngineName,
                            fontSize = (13f * scale).sp,
                            fontWeight = FontWeight.Medium,
                            color = secondaryText,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.search_engine_selector),
                            tint = secondaryText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showEngineMenu,
                        onDismissRequest = { showEngineMenu = false },
                        containerColor = if (isDarkBg) Color(0xFF161616) else Color.White
                    ) {
                        searchEngines.forEach { preset ->
                            val selected = preset.urlTemplate == searchEngineTemplate
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = preset.name,
                                        color = if (selected) primaryText else secondaryText,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = primaryText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    showEngineMenu = false
                                    onSelectSearchEngine(preset.urlTemplate)
                                }
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = cardBorder,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.manage_search_engines),
                                    color = secondaryText
                                )
                            },
                            onClick = {
                                showEngineMenu = false
                                showEnginesDialog = true
                            }
                        )
                    }
                }
            }
        }
    }

    // Customize Start Page bottom sheet (monochrome)
    if (showCustomizeSheet) {
        val sheetBg = if (isDarkBg) Color(0xFF111111) else Color.White
        ModalBottomSheet(
            onDismissRequest = { showCustomizeSheet = false },
            containerColor = sheetBg
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.customize_start_page),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )
                    Text(
                        text = stringResource(R.string.done),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showCustomizeSheet = false }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Compact live summary row (keeps blocked ads & active downloads accessible without cluttering start page)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cardColor,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = blockedAdsCount.toString(),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                            Text(
                                text = stringResource(R.string.blocked_ads_label),
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cardColor,
                        modifier = Modifier
                            .weight(1f)
                            .bounceClickable(shape = RoundedCornerShape(14.dp)) {
                                showCustomizeSheet = false
                                onGoToDownloads()
                            }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = activeDownloadsCount.toString(),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                            Text(
                                text = stringResource(R.string.active_downloads_label),
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }
                }

                CustomizeToggleCard(stringResource(R.string.widgets_label), showWidgets, isDarkBg, onToggleShowWidgets)
                CustomizeToggleCard(stringResource(R.string.clipboard_link_prompt), showClipboard, isDarkBg, onToggleShowClipboard)
                CustomizeToggleCard(stringResource(R.string.favorites_grid), showFavorites, isDarkBg, onToggleShowFavorites)
                CustomizeToggleCard(stringResource(R.string.bookmarks_list), showBookmarks, isDarkBg, onToggleShowBookmarks)
                CustomizeToggleCard(stringResource(R.string.search_engine_chips), showEngines, isDarkBg, onToggleShowEngines)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.background_color),
                        style = MaterialTheme.typography.labelLarge,
                        color = secondaryText
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        AppSettings.START_PAGE_BG_COLORS.forEach { argb ->
                            val selected = bgColorArgb == argb
                            val swatch = if (argb == 0) MaterialTheme.colorScheme.background else Color(argb)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (selected) 2.2.dp else 1.dp,
                                        color = if (selected) primaryText else cardBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { onUpdateBgColor(argb) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.font_size),
                            style = MaterialTheme.typography.labelLarge,
                            color = secondaryText
                        )
                        Text(
                            text = "$fontScalePercent%",
                            style = MaterialTheme.typography.labelLarge,
                            color = primaryText
                        )
                    }
                    Slider(
                        value = fontScalePercent.toFloat(),
                        onValueChange = { onUpdateFontScale(((it / 5f).roundToInt() * 5).coerceIn(80, 130)) },
                        valueRange = 80f..130f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryText,
                            activeTrackColor = primaryText,
                            inactiveTrackColor = if (isDarkBg) Color(0xFF2A2A2A) else Color(0xFFDADADA)
                        )
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            showCustomizeSheet = false
                            showEnginesDialog = true
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.manage_search_engines),
                            style = MaterialTheme.typography.bodyLarge,
                            color = primaryText
                        )
                        Text(
                            text = searchEngines.size.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryText
                        )
                    }
                }
            }
        }
    }

    // Minimal Add Favorite dialog: URL + inline Paste button; Name + Logo appear once typed
    if (showAddFavoriteDialog) {
        var urlInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        var chosenIconPath by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFavoriteDialog = false },
            title = { Text(stringResource(R.string.add_favorite)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text(stringResource(R.string.site_url)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        trailingIcon = {
                            IconButton(onClick = {
                                val clip = context.getSystemService(ClipboardManager::class.java)
                                    ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clip.isNotBlank()) urlInput = clip.trim()
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.paste))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    AnimatedVisibility(
                        visible = urlInput.isNotBlank(),
                        enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = nameInput,
                                onValueChange = { nameInput = it },
                                label = { Text(stringResource(R.string.site_name)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(
                                onClick = {
                                    pendingIconPickKey = "fav_${urlInput.trim()}"
                                    pendingIconPickCallback = { path -> chosenIconPath = path }
                                    imagePicker.launch(arrayOf("image/*"))
                                }
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.change_logo))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = urlInput.isNotBlank(),
                    onClick = {
                        val resolved = DownloadUtils.resolveBrowserInput(urlInput, searchEngineTemplate)
                        if (resolved.startsWith("http://", ignoreCase = true) ||
                            resolved.startsWith("https://", ignoreCase = true)
                        ) {
                            val typedName = nameInput.trim()
                            val smartFallback = typedName.ifBlank { SiteIconFetcher.extractBrandName(resolved) }
                            val createdFav = FavoriteSite(smartFallback, resolved, chosenIconPath)
                            onAddFavorite(smartFallback, resolved, chosenIconPath)
                            showAddFavoriteDialog = false
                            if (typedName.isEmpty()) {
                                scope.launch {
                                    val pageTitle = SiteIconFetcher.fetchPageTitle(resolved)
                                    if (!pageTitle.isNullOrBlank() && pageTitle != smartFallback) {
                                        onUpdateFavorite(createdFav, createdFav.copy(name = pageTitle))
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFavoriteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Long-press Edit Favorite dialog: rename, change URL, change logo, or remove.
    editingFavorite?.let { fav ->
        var editName by remember(fav) { mutableStateOf(fav.name) }
        var editUrl by remember(fav) { mutableStateOf(fav.url) }
        var editIconPath by remember(fav) { mutableStateOf(fav.iconPath) }
        AlertDialog(
            onDismissRequest = { editingFavorite = null },
            title = { Text(stringResource(R.string.edit_favorite)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(stringResource(R.string.site_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editUrl,
                        onValueChange = { editUrl = it },
                        label = { Text(stringResource(R.string.site_url)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        trailingIcon = {
                            IconButton(onClick = {
                                val clip = context.getSystemService(ClipboardManager::class.java)
                                    ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clip.isNotBlank()) editUrl = clip.trim()
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.paste))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = {
                                pendingIconPickKey = "fav_${editUrl.trim().ifBlank { fav.url }}"
                                pendingIconPickCallback = { path -> editIconPath = path }
                                imagePicker.launch(arrayOf("image/*"))
                            }
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.change_logo))
                        }
                        TextButton(
                            onClick = {
                                onRemoveFavorite(fav)
                                editingFavorite = null
                            }
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.remove),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editUrl.isNotBlank(),
                    onClick = {
                        val resolved = DownloadUtils.resolveBrowserInput(editUrl, searchEngineTemplate)
                        if (resolved.startsWith("http://", ignoreCase = true) ||
                            resolved.startsWith("https://", ignoreCase = true)
                        ) {
                            val nextName = editName.trim().ifBlank { SiteIconFetcher.extractBrandName(resolved) }
                            val updated = fav.copy(name = nextName, url = resolved, iconPath = editIconPath)
                            onUpdateFavorite(fav, updated)
                            editingFavorite = null
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFavorite = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showEnginesDialog) {
        SearchEnginesManagerDialog(
            engines = searchEngines,
            onSave = { updated ->
                onUpdateSearchEngines(updated)
                if (updated.none { it.urlTemplate == searchEngineTemplate }) {
                    updated.firstOrNull()?.let { onSelectSearchEngine(it.urlTemplate) }
                }
            },
            onDismiss = { showEnginesDialog = false }
        )
    }
}

@Composable
private fun StartPageClockHeader(
    primaryText: Color,
    secondaryText: Color,
    subtleControl: Color,
    scale: Float,
    onCustomize: () -> Unit
) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val ms = System.currentTimeMillis()
            nowMs = ms
            val delayToNextMinute = 60_000L - (ms % 60_000L)
            delay(delayToNextMinute.coerceAtLeast(1_000L))
        }
    }
    val timeText = remember(nowMs / 60_000L) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))
    }
    val dateText = remember(nowMs / 60_000L) {
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(nowMs))
    }

    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = timeText,
                style = TextStyle(
                    fontSize = (54f * scale).sp,
                    lineHeight = (58f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                    fontFeatureSettings = "tnum",
                    color = primaryText
                ),
                maxLines = 1
            )
            Text(
                text = dateText,
                fontSize = (13.5f * scale).sp,
                color = secondaryText,
                maxLines = 1
            )
        }
        IconButton(
            onClick = onCustomize,
            modifier = Modifier
                .padding(top = 6.dp)
                .size(32.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.customize_start_page),
                tint = subtleControl,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CustomizeToggleCard(
    label: String,
    checked: Boolean,
    isDark: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xFF1A1A1A) else Color(0xFFF0F0F0),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isDark) Color.White else Color.Black
            )
            ModernSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SiteIconBadge(
    pageUrl: String,
    label: String,
    customIconPath: String,
    bgColor: Color,
    fgColor: Color,
    size: Dp,
    circular: Boolean
) {
    val context = LocalContext.current
    var bitmap by remember(pageUrl, customIconPath) {
        mutableStateOf<Bitmap?>(SiteIconFetcher.loadLocalBitmap(customIconPath))
    }
    LaunchedEffect(pageUrl, customIconPath) {
        if (customIconPath.isNotBlank()) {
            bitmap = SiteIconFetcher.loadLocalBitmap(customIconPath)
        }
        if (bitmap == null && pageUrl.isNotBlank()) {
            val fetchedPath = SiteIconFetcher.getOrFetchFavicon(context, pageUrl)
            if (fetchedPath != null) {
                bitmap = SiteIconFetcher.loadLocalBitmap(fetchedPath)
            }
        }
    }
    val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
    val shape = if (circular) CircleShape else RoundedCornerShape(size * 0.28f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial,
                fontSize = (size.value * 0.36f).sp,
                fontWeight = FontWeight.Medium,
                color = fgColor
            )
        }
    }
}

@Composable
private fun SearchEnginesManagerDialog(
    engines: List<SearchEnginePreset>,
    onSave: (List<SearchEnginePreset>) -> Unit,
    onDismiss: () -> Unit
) {
    var list by remember(engines) { mutableStateOf(engines) }
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_search_engines)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.engine_url_template)) },
                    placeholder = { Text("https://example.com/search?q={searchTerms}") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        enabled = nameInput.isNotBlank() && urlInput.contains("{searchTerms}"),
                        onClick = {
                            val next = list + SearchEnginePreset(nameInput.trim(), urlInput.trim())
                            list = next
                            onSave(next)
                            nameInput = ""
                            urlInput = ""
                        }
                    ) {
                        Text(stringResource(R.string.add_engine))
                    }
                    TextButton(
                        onClick = {
                            list = AppSettings.SEARCH_ENGINES
                            onSave(AppSettings.SEARCH_ENGINES)
                        }
                    ) {
                        Text(stringResource(R.string.reset))
                    }
                }
                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    itemsIndexed(list, key = { idx, p -> "${idx}_${p.name}_${p.urlTemplate}" }, contentType = { _, _ -> "search_engine" }) { idx, preset ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val mutable = list.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx - 1, moved)
                                    list = mutable
                                    onSave(mutable)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.move_up), modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                enabled = idx < list.lastIndex,
                                onClick = {
                                    val mutable = list.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx + 1, moved)
                                    list = mutable
                                    onSave(mutable)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.move_down), modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                enabled = list.size > 1,
                                onClick = {
                                    val next = list.filterIndexed { i, _ -> i != idx }
                                    list = next
                                    onSave(next)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.remove), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
