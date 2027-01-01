package com.chandyou.downloadman.ui.browser

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.media.MediaMetadataRetriever
import android.os.Message
import android.text.format.Formatter
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.webkit.CookieManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.PlayerView
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockEngine
import com.chandyou.downloadman.core.browser.DetectedMediaItem
import android.util.Log
import com.chandyou.downloadman.core.browser.VideoExtractor
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.service.HeaderStrategy
import com.chandyou.downloadman.service.sanitizeReplayHeaders
import com.chandyou.downloadman.ui.components.appleRubberBandOverscroll
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FloatingDownloadsCard(
    downloads: List<InfoAndPieces>,
    onPause: (java.util.UUID) -> Unit,
    onResume: (java.util.UUID) -> Unit,
    onCancel: (com.chandyou.downloadman.core.model.DownloadInfo) -> Unit,
    onDelete: (com.chandyou.downloadman.core.model.DownloadInfo) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp)
    ) {
        if (downloads.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp)
            ) {
                Text(
                    text = stringResource(R.string.empty_session_downloads),
                    style = MaterialTheme.typography.bodyMedium,
                    color = BrowserSheetMuted
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.browser_downloads),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = BrowserSheetInk
                )
                Surface(
                    shape = CircleShape,
                    color = BrowserSheetControlBg,
                    contentColor = BrowserSheetInk
                ) {
                    Text(
                        text = downloads.size.toString(),
                        style = TabularNumeralStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = BrowserSheetInk,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 0.7.dp, color = BrowserSheetDivider)
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .appleRubberBandOverscroll()
            ) {
                items(downloads, key = { it.info.id }, contentType = { "session_download" }) { item ->
                    val info = item.info
                    val done = StatusCode.isStatusCompleted(info.statusCode)
                    val pausedOrStopped = StatusCode.isStatusStoppedOrPaused(info.statusCode)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BrowserSheetControlBg,
                        contentColor = BrowserSheetInk,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Text(
                                text = info.fileName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = BrowserSheetInk,
                                maxLines = 1,
                                overflow = TextOverflow.MiddleEllipsis
                            )
                            item.progressFraction?.let { frac ->
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = BrowserSheetInk,
                                    trackColor = Color(0xFF333333),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val sizeLabel = if (info.totalBytes > 0L) {
                                    "${Formatter.formatShortFileSize(context, item.downloadedBytes)} / ${Formatter.formatShortFileSize(context, info.totalBytes)}"
                                } else {
                                    Formatter.formatShortFileSize(context, item.downloadedBytes)
                                }
                                val speedLabel = if (!done && item.totalSpeedBytesPerSec > 0L) {
                                    " â€¢ ${Formatter.formatShortFileSize(context, item.totalSpeedBytesPerSec)}/s"
                                } else ""
                                Text(
                                    text = sizeLabel + speedLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrowserSheetMuted,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (!done) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFF303030),
                                            contentColor = BrowserSheetInk,
                                            modifier = Modifier
                                                .size(30.dp)
                                                .bounceClickable(shape = CircleShape) {
                                                    if (pausedOrStopped) onResume(info.id) else onPause(info.id)
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(if (pausedOrStopped) R.drawable.ic_play else R.drawable.ic_pause),
                                                    contentDescription = stringResource(if (pausedOrStopped) R.string.resume else R.string.pause),
                                                    tint = BrowserSheetInk,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFF303030),
                                            contentColor = BrowserSheetInk,
                                            modifier = Modifier
                                                .size(30.dp)
                                                .bounceClickable(shape = CircleShape) { onCancel(info) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_close),
                                                    contentDescription = stringResource(R.string.cancel),
                                                    tint = BrowserSheetInk,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF303030),
                                        contentColor = BrowserSheetInk,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .bounceClickable(shape = CircleShape) { onDelete(info) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_delete),
                                                contentDescription = stringResource(R.string.delete),
                                                tint = BrowserSheetInk,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoThumbnail(
    item: DetectedMediaItem,
    userAgent: String,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, item.url, item.thumbnailUrl, item.pageUrl, userAgent) {
        value = withContext(Dispatchers.IO) {
            val cacheKey = item.thumbnailUrl.ifBlank { item.url }
            VIDEO_THUMB_CACHE.get(cacheKey)?.let { return@withContext it }
            val thumb = item.thumbnailUrl
            if (thumb.startsWith("data:image/", ignoreCase = true) && thumb.contains("base64,")) {
                val decoded = runCatching {
                    val b64 = thumb.substringAfter("base64,")
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }.getOrNull()
                if (decoded != null) {
                    VIDEO_THUMB_CACHE.put(cacheKey, decoded)
                    return@withContext decoded
                }
            }
            if (thumb.startsWith("http://", ignoreCase = true) || thumb.startsWith("https://", ignoreCase = true)) {
                val fetched = runCatching {
                    val conn = URL(thumb).openConnection().apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        if (userAgent.isNotBlank()) setRequestProperty("User-Agent", userAgent)
                        if (item.pageUrl.isNotBlank()) setRequestProperty("Referer", item.pageUrl)
                    }
                    conn.getInputStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                if (fetched != null) {
                    VIDEO_THUMB_CACHE.put(cacheKey, fetched)
                    return@withContext fetched
                }
            }
            if (item.isPlayableInApp &&
                !item.url.contains(".m3u8", ignoreCase = true) &&
                !item.url.contains(".mpd", ignoreCase = true)
            ) {
                val retriever = MediaMetadataRetriever()
                try {
                    val rawHeaders = LinkedHashMap<String, String>()
                    rawHeaders.putAll(item.capturedHeaders)
                    if ("Referer" !in rawHeaders && item.pageUrl.isNotBlank()) rawHeaders["Referer"] = item.pageUrl
                    if ("User-Agent" !in rawHeaders && userAgent.isNotBlank()) rawHeaders["User-Agent"] = userAgent
                    if (item.pageUrl.isBlank() || VideoExtractor.isSameRegistrableDomain(item.url, item.pageUrl)) {
                        runCatching { CookieManager.getInstance().getCookie(item.url) }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?.let { rawHeaders["Cookie"] = it }
                    }
                    val headers = VideoExtractor.sanitizeHeadersForOrigin(item.url, item.pageUrl.ifBlank { item.url }, rawHeaders)
                    retriever.setDataSource(item.url, headers)
                    val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) VIDEO_THUMB_CACHE.put(cacheKey, frame)
                    frame
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                null
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 92.dp, height = 56.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.16f))
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_video),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
internal fun FloatingDetectedVideosCard(
    mediaList: List<DetectedMediaItem>,
    userAgent: String,
    playbackState: com.chandyou.downloadman.service.VideoPlaybackUiState,
    onRescan: () -> Unit,
    onForceExtract: () -> Unit,
    onClearList: () -> Unit,
    onRemoveFromList: (DetectedMediaItem) -> Unit,
    onWatchInline: (DetectedMediaItem) -> Unit,
    onExpandFullscreen: () -> Unit,
    onStopInline: () -> Unit,
    onTogglePagePlayPause: (DetectedMediaItem) -> Unit,
    onStopVideo: (DetectedMediaItem) -> Unit,
    onDownload: (DetectedMediaItem, String, String) -> Unit,
    onShare: (DetectedMediaItem) -> Unit,
    onCopy: (DetectedMediaItem) -> Unit
) {
    val playableList = remember(mediaList) { mediaList.filter { VideoExtractor.isValidPlayableMedia(it) } }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            Text(
                text = "${stringResource(R.string.browser_videos)} (${playableList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onForceExtract,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = stringResource(R.string.force_extract_video),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (playableList.isNotEmpty()) {
                    TextButton(
                        onClick = onClearList,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.clear),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(32.dp)
                        .bounceClickable(shape = CircleShape, onClick = onRescan)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_retry),
                            contentDescription = stringResource(R.string.reload),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Spacer(modifier = Modifier.height(10.dp))
        if (playableList.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp)
            ) {
                Text(
                    text = stringResource(R.string.browser_videos_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .appleRubberBandOverscroll()
            ) {
                items(playableList, key = { "${it.domIndex}_${it.url}" }, contentType = { "detected_media" }) { item ->
                    var selectedVariantIdx by remember(item.url, item.variants.size) { mutableIntStateOf(0) }
                    val activeVariant = item.variants.getOrNull(selectedVariantIdx)
                    val activeUrl = activeVariant?.url ?: item.url
                    val activeAudio = activeVariant?.audioUrl ?: item.audioUrl
                    val activeRes = activeVariant?.resolution?.ifBlank { item.resolution } ?: item.resolution
                    val details = buildList {
                        add(item.sourceType)
                        if (activeVariant != null) add(activeVariant.label)
                        else if (item.qualityLabel.isNotBlank()) add(item.qualityLabel)
                        if (activeRes.isNotBlank()) add(activeRes)
                        if (item.durationSec > 0) {
                            add(String.format("%d:%02d", item.durationSec / 60, item.durationSec % 60))
                        }
                    }.joinToString(" â€¢ ")
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(animationSpec = tween(220))
                                .padding(12.dp)
                        ) {
                            val isPlayingThisInline = playbackState.isInlineVisible &&
                                playbackState.item?.let { VideoExtractor.mediaSessionKey(it.url) } == VideoExtractor.mediaSessionKey(activeUrl)
                            if (isPlayingThisInline) {
                                InlineDetectedVideoPlayer(
                                    state = playbackState,
                                    onExpandFullscreen = onExpandFullscreen,
                                    onDownload = { onDownload(item, playbackState.playUrl, playbackState.playAudioUrl) },
                                    onStop = onStopInline
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = item.isPlayableInApp) {
                                                onWatchInline(
                                                    item.copy(
                                                        url = activeUrl,
                                                        audioUrl = activeAudio,
                                                        resolution = activeRes
                                                    )
                                                )
                                            }
                                    ) {
                                        VideoThumbnail(item = item, userAgent = userAgent)
                                        if (item.isPlayableInApp) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.Black.copy(alpha = 0.62f),
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_play),
                                                        contentDescription = stringResource(R.string.watch_video),
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = details,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.isPlayableInApp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                        )
                                        if (item.statusNote.isNotBlank()) {
                                            Text(
                                                text = item.statusNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Text(
                                            text = activeUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        IconButton(
                                            onClick = { onRemoveFromList(item) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteSweep,
                                                contentDescription = stringResource(R.string.remove),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onStopVideo(item) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_close),
                                                contentDescription = stringResource(R.string.stop_video),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (item.variants.size > 1) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    item.variants.take(6).forEachIndexed { idx, variant ->
                                        FilterChip(
                                            selected = selectedVariantIdx == idx,
                                            onClick = { selectedVariantIdx = idx },
                                            label = { Text(variant.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (item.isPlayableInApp) {
                                    val isPlayingThisInline = playbackState.isInlineVisible &&
                                        playbackState.item?.let { VideoExtractor.mediaSessionKey(it.url) } == VideoExtractor.mediaSessionKey(activeUrl)
                                    Button(
                                        onClick = {
                                            if (isPlayingThisInline) {
                                                onExpandFullscreen()
                                            } else {
                                                onWatchInline(
                                                    item.copy(
                                                        url = activeUrl,
                                                        audioUrl = activeAudio,
                                                        resolution = activeRes
                                                    )
                                                )
                                            }
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.onSurface,
                                            contentColor = MaterialTheme.colorScheme.surface
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_play),
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            stringResource(if (isPlayingThisInline) R.string.open else R.string.watch_video),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                if (item.domIndex >= 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .size(30.dp)
                                            .bounceClickable(shape = CircleShape) { onTogglePagePlayPause(item) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(if (item.isPaused) R.drawable.ic_play else R.drawable.ic_pause),
                                                contentDescription = stringResource(if (item.isPaused) R.string.resume else R.string.pause),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                                if (item.isPlayableInApp) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        contentColor = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .bounceClickable(shape = CircleShape) { onDownload(item, activeUrl, activeAudio) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_download),
                                                contentDescription = stringResource(R.string.download_from_link),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .size(30.dp)
                                        .bounceClickable(shape = CircleShape) { onShare(item) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_share),
                                            contentDescription = stringResource(R.string.share_url),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .size(30.dp)
                                        .bounceClickable(shape = CircleShape) { onCopy(item) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.copy),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoOnlyPlayerPage(
    initialUrl: String,
    mediaList: List<DetectedMediaItem>,
    extraction: VideoOnlyExtractionState,
    userAgent: String,
    onLoadUrl: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var urlText by remember(initialUrl) { mutableStateOf(initialUrl) }
    var selectedItem by remember(initialUrl) { mutableStateOf<DetectedMediaItem?>(null) }
    val playableMedia = mediaList.filter { it.isPlayableInApp }

    LaunchedEffect(mediaList) {
        val selectedKey = selectedItem?.let { VideoExtractor.mediaSessionKey(it.url) }
        if (selectedKey == null || mediaList.none { VideoExtractor.mediaSessionKey(it.url) == selectedKey }) {
            selectedItem = playableMedia.firstOrNull()
        }
    }

    Surface(
        color = Color.Black,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back))
                    }
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        label = { Text("Video URL") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                val clip = context.getSystemService(ClipboardManager::class.java)
                                    ?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                if (!clip.isNullOrBlank()) urlText = clip
                            }) {
                                Icon(painterResource(R.drawable.ic_paste), contentDescription = stringResource(R.string.paste))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onLoadUrl(urlText.trim()) },
                        enabled = urlText.trim().startsWith("http", ignoreCase = true)
                    ) {
                        Text("Load")
                    }
                }
                if (extraction.isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
            ) {
                val item = selectedItem
                if (item != null) {
                    VideoOnlyExoPlayer(item = item, userAgent = userAgent)
                } else if (extraction.isLoading) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Text(
                        extraction.error ?: "No playable video found",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }

            if (extraction.error != null && playableMedia.isNotEmpty()) {
                Text(
                    extraction.error.orEmpty(),
                    color = Color.LightGray,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            if (mediaList.isNotEmpty()) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(8.dp)
                ) {
                    items(mediaList, key = { "video-only-${it.url}" }, contentType = { "video_only_media" }) { item ->
                        val isSelected = selectedItem?.let {
                            VideoExtractor.mediaSessionKey(it.url) == VideoExtractor.mediaSessionKey(item.url)
                        } == true
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { if (item.isPlayableInApp) selectedItem = item },
                                    onLongClick = { if (item.isPlayableInApp) selectedItem = item }
                                )
                                .padding(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(painterResource(R.drawable.ic_video), contentDescription = null)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOf(item.sourceType, item.qualityLabel, item.resolution)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" â€¢ "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isPlayableInApp) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                }
                                if (item.isPlayableInApp) {
                                    Icon(painterResource(R.drawable.ic_play), contentDescription = stringResource(R.string.watch_video))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun buildConfiguredExoPlayer(
    context: Context,
    playUrl: String,
    playAudioUrl: String,
    sourceType: String,
    pageUrl: String,
    capturedHeaders: Map<String, String>,
    userAgent: String,
    strategy: HeaderStrategy = HeaderStrategy.FULL_CAPTURED,
    forceHlsFallback: Boolean = false,
    disableHlsOverride: Boolean = false
): ExoPlayer {
    val mergedCookies = linkedSetOf<String>()
    val cookieTargets = if (pageUrl.isNotBlank() && VideoExtractor.isSameRegistrableDomain(playUrl, pageUrl)) {
        listOf(playUrl, pageUrl)
    } else {
        listOf(playUrl)
    }
    cookieTargets.filter { it.isNotBlank() }.forEach { target ->
        runCatching { CookieManager.getInstance().getCookie(target) }
            .getOrNull()
            ?.split(';')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.let { mergedCookies.addAll(it) }
    }
    val rawHeaders = sanitizeReplayHeaders(
        capturedHeaders = capturedHeaders,
        pageUrl = pageUrl,
        playUrl = playUrl,
        userAgent = userAgent,
        cookieHeader = mergedCookies.takeIf { it.isNotEmpty() }?.joinToString("; "),
        strategy = strategy
    )
    val headers = VideoExtractor.sanitizeHeadersForOrigin(playUrl, pageUrl.ifBlank { playUrl }, rawHeaders)
    val httpFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(false)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .apply {
            val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value ?: userAgent
            if (ua.isNotBlank()) setUserAgent(ua)
            if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
        }
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
    val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
    val lower = playUrl.lowercase()
    val itemBuilder = MediaItem.Builder().setUri(playUrl)
    val looksHlsUrl = ".m3u8" in lower || "format=m3u8" in lower || "type=m3u8" in lower
    val isStreamHint = sourceType == "Stream" && ".mpd" !in lower && playAudioUrl.isBlank() && "/dlink" !in lower
    when {
        !disableHlsOverride && (forceHlsFallback || looksHlsUrl || isStreamHint) -> {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        ".mpd" in lower -> {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
    }
    val audioAttrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(audioAttrs, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            if (playAudioUrl.isNotBlank()) {
                setMediaSource(
                    MergingMediaSource(
                        mediaSourceFactory.createMediaSource(itemBuilder.build()),
                        mediaSourceFactory.createMediaSource(MediaItem.fromUri(playAudioUrl))
                    )
                )
            } else {
                setMediaItem(itemBuilder.build())
            }
            playWhenReady = true
            prepare()
        }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoOnlyExoPlayer(
    item: DetectedMediaItem,
    userAgent: String
) {
    val context = LocalContext.current
    var isBuffering by remember(item.url, item.audioUrl) { mutableStateOf(true) }
    var errorText by remember(item.url, item.audioUrl) { mutableStateOf<String?>(null) }
    var attemptCount by remember(item.url, item.audioUrl) { mutableIntStateOf(0) }
    val playUrl = item.url
    val playAudioUrl = item.audioUrl
    val exoPlayer = remember(playUrl, playAudioUrl, item.pageUrl, userAgent, attemptCount) {
        val strategy = when (attemptCount) {
            0 -> HeaderStrategy.FULL_CAPTURED
            1 -> HeaderStrategy.ORIGIN_REFERER_ONLY
            else -> HeaderStrategy.UA_COOKIES_ONLY
        }
        val lower = playUrl.lowercase()
        val canTryProgressive = item.sourceType == "Stream" &&
            playAudioUrl.isBlank() &&
            ".m3u8" !in lower &&
            "format=m3u8" !in lower &&
            "type=m3u8" !in lower
        buildConfiguredExoPlayer(
            context = context,
            playUrl = playUrl,
            playAudioUrl = playAudioUrl,
            sourceType = item.sourceType,
            pageUrl = item.pageUrl,
            capturedHeaders = item.capturedHeaders,
            userAgent = userAgent,
            strategy = strategy,
            forceHlsFallback = attemptCount == 3 && !canTryProgressive && ".mp4" !in lower && ".webm" !in lower,
            disableHlsOverride = attemptCount == 3 && canTryProgressive
        )
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) errorText = null
            }

            override fun onPlayerError(error: PlaybackException) {
                val host = AdblockEngine.extractHost(playUrl).ifBlank { playUrl }
                if (attemptCount < 3) {
                    Log.w("VIDEO_ONLY", "Retry ${attemptCount + 1} on $host: ${error.errorCodeName} - ${error.message}")
                    attemptCount++
                    errorText = null
                    isBuffering = true
                } else {
                    Log.e("VIDEO_ONLY", "Failed permanently on $host: ${error.errorCodeName} - ${error.message}", error)
                    isBuffering = false
                    errorText = error.localizedMessage ?: context.getString(R.string.video_player_error)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.media3_texture_player_view, null) as PlayerView).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            update = { view -> if (view.player !== exoPlayer) view.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )
        if (isBuffering) CircularProgressIndicator(color = Color.White)
        if (errorText != null) {
            Text(
                errorText.orEmpty(),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            )
        }
    }
}
