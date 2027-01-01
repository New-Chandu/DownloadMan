package com.chandyou.downloadman.ui.main

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.core.utils.MimeCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val THUMBNAIL_TARGET_PX = 128

private object DownloadThumbnailCache {
    private val cache = LruCache<String, Bitmap>(64)

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
internal fun DownloadItemIcon(
    info: DownloadInfo,
    isError: Boolean,
    showThumbnails: Boolean,
    allowThumbnail: Boolean,
    slotSize: Dp = 34.dp,
    iconSize: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val category = DownloadUtils.getMimeCategory(info.mimeType)
    val canLoadThumb = showThumbnails && allowThumbnail && !isError &&
        (category == MimeCategory.APK || category == MimeCategory.VIDEO || category == MimeCategory.IMAGE)

    val cacheKey = "${info.id}_${info.lastModify}_${info.dirPath}_${info.fileName}"
    val thumbnail = if (canLoadThumb) {
        produceState<Bitmap?>(initialValue = DownloadThumbnailCache.get(cacheKey), key1 = cacheKey) {
            if (value != null) return@produceState
            val loaded = withContext(Dispatchers.IO) {
                loadThumbnail(context, info, category)
            }
            if (loaded != null) {
                DownloadThumbnailCache.put(cacheKey, loaded)
                value = loaded
            }
        }.value
    } else {
        null
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(slotSize)
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail.asImageBitmap(),
                contentDescription = null,
                contentScale = if (category == MimeCategory.APK) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Icon(
                painter = painterResource(
                    if (isError) R.drawable.ic_download_failed else categoryIconRes(info.mimeType)
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

private fun loadThumbnail(context: Context, info: DownloadInfo, category: MimeCategory): Bitmap? {
    val app = context.applicationContext as? DownloadManApp ?: return null
    val rawUri = runCatching { app.fileStorage.getFileUri(info.dirPath, info.fileName) }.getOrNull() ?: return null
    val uri = rawUri.toUri()
    return runCatching {
        when (category) {
            MimeCategory.APK -> loadApkIcon(context, uri)
            MimeCategory.IMAGE -> loadImageThumbnail(context, uri)
            MimeCategory.VIDEO -> loadVideoFrame(context, uri)
            else -> null
        }
    }.getOrNull()
}

private fun loadApkIcon(context: Context, uri: Uri): Bitmap? {
    val pm = context.packageManager
    var tempFile: File? = null
    return try {
        val archivePath = when (uri.scheme) {
            "file" -> uri.path
            "content" -> {
                val tmp = File.createTempFile("dm_apk_icon_", ".apk", context.cacheDir)
                tempFile = tmp
                val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
                if (copied) tmp.absolutePath else null
            }
            else -> null
        } ?: return null

        val pkgInfo = pm.getPackageArchiveInfo(
            archivePath,
            PackageManager.PackageInfoFlags.of(0)
        ) ?: return null
        val appInfo = pkgInfo.applicationInfo ?: return null
        appInfo.sourceDir = archivePath
        appInfo.publicSourceDir = archivePath
        val drawable = appInfo.loadIcon(pm) ?: return null
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            drawable.bitmap
        } else {
            val w = drawable.intrinsicWidth.coerceIn(1, THUMBNAIL_TARGET_PX)
            val h = drawable.intrinsicHeight.coerceIn(1, THUMBNAIL_TARGET_PX)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp
        }
    } finally {
        tempFile?.delete()
    }
}

private fun loadImageThumbnail(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= THUMBNAIL_TARGET_PX &&
        bounds.outHeight / (sample * 2) >= THUMBNAIL_TARGET_PX
    ) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, opts)
    }
}

private fun loadVideoFrame(context: Context, uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            retriever.setDataSource(uri.path)
        } else {
            retriever.setDataSource(context, uri)
        }
        val frame = retriever.getScaledFrameAtTime(
            1_000_000L,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            THUMBNAIL_TARGET_PX,
            THUMBNAIL_TARGET_PX
        ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        frame
    } finally {
        runCatching { retriever.release() }
    }
}
