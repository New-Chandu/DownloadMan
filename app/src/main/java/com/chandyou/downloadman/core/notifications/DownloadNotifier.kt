package com.chandyou.downloadman.core.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.chandyou.downloadman.MainActivity
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.SettingsStore
import com.chandyou.downloadman.core.storage.DownloadRepository
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.receiver.NotificationReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadNotifier(
    private val appContext: Context,
    private val repo: DownloadRepository,
    private val settingsStore: SettingsStore
) {
    private val manager: NotificationManager? = appContext.getSystemService(NotificationManager::class.java)
    private val lastProgressUpdate = ConcurrentHashMap<UUID, Long>()
    private val lastPostedStatus = ConcurrentHashMap<UUID, Int>()
    private val activeTags = ConcurrentHashMap.newKeySet<UUID>()
    private val notifiedCompleted = ConcurrentHashMap.newKeySet<UUID>()
    private var initialized = false

    fun createChannels() {
        val nm = manager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_ACTIVE_ID,
                appContext.getString(R.string.notification_channel_active),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) },
            NotificationChannel(
                CHANNEL_PENDING_ID,
                appContext.getString(R.string.notification_channel_pending),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) },
            NotificationChannel(
                CHANNEL_COMPLETE_SOUND_VIBRATE_ID,
                appContext.getString(R.string.notification_channel_complete_sound_vibrate),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                enableVibration(true)
                enableLights(true)
            }
        )
        nm.deleteNotificationChannel(LEGACY_CHANNEL_COMPLETE_ID)
        nm.deleteNotificationChannel(CHANNEL_COMPLETE_SOUND_ID)
        nm.deleteNotificationChannel(CHANNEL_COMPLETE_VIBRATE_ID)
        nm.deleteNotificationChannel(CHANNEL_COMPLETE_SILENT_ID)
        nm.createNotificationChannels(channels)
    }

    fun startObserving(scope: CoroutineScope) {
        scope.launch(Dispatchers.Default) {
            repo.observeAllInfoAndPieces().collectLatest { list ->
                val settings = settingsStore.settings.value
                handleUpdate(list, settings)
            }
        }
    }

    fun notifyPostProcessError(id: UUID, fileName: String, message: String, isUncompress: Boolean) {
        if (!hasNotifyPermission()) return
        val nm = manager ?: return
        val text = if (isUncompress) {
            appContext.getString(R.string.uncompress_error_msg, message)
        } else {
            appContext.getString(R.string.move_error_msg, message)
        }
        val notification = NotificationCompat.Builder(appContext, CHANNEL_COMPLETE_SOUND_VIBRATE_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(fileName)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        nm.notify("post_${id}", id.hashCode(), notification)
    }

    private fun handleUpdate(list: List<InfoAndPieces>, settings: AppSettings) {
        val nm = manager ?: return
        if (!initialized) {
            initialized = true
            list.forEach {
                if (StatusCode.isStatusCompleted(it.info.statusCode)) {
                    notifiedCompleted.add(it.info.id)
                }
            }
        }

        val presentIds = list.map { it.info.id }.toSet()
        activeTags.filter { it !in presentIds }.forEach { removedId ->
            nm.cancel(tagFor(removedId), removedId.hashCode())
            activeTags.remove(removedId)
            lastProgressUpdate.remove(removedId)
            lastPostedStatus.remove(removedId)
        }

        if (!hasNotifyPermission()) return
        val now = System.currentTimeMillis()

        list.forEach { item ->
            val info = item.info
            val status = info.statusCode
            val isRunning = status == StatusCode.STATUS_RUNNING || status == StatusCode.STATUS_FETCH_METADATA
            val isPendingOrPaused = status == StatusCode.STATUS_PAUSED ||
                status == StatusCode.STATUS_PENDING ||
                status == StatusCode.STATUS_WAITING_FOR_NETWORK ||
                status == StatusCode.STATUS_WAITING_TO_RETRY

            when {
                isRunning -> {
                    notifiedCompleted.remove(info.id)
                    if (!settings.progressNotify) {
                        cancelOngoing(nm, info.id)
                    } else {
                        val prevStatus = lastPostedStatus[info.id]
                        val lastTime = lastProgressUpdate[info.id] ?: 0L
                        if (prevStatus != status || now - lastTime >= MIN_PROGRESS_INTERVAL_MS) {
                            nm.notify(tagFor(info.id), info.id.hashCode(), buildProgressNotification(item))
                            activeTags.add(info.id)
                            lastProgressUpdate[info.id] = now
                            lastPostedStatus[info.id] = status
                        }
                    }
                }
                isPendingOrPaused -> {
                    notifiedCompleted.remove(info.id)
                    if (!settings.pendingNotify) {
                        cancelOngoing(nm, info.id)
                    } else if (lastPostedStatus[info.id] != status) {
                        nm.notify(tagFor(info.id), info.id.hashCode(), buildPendingNotification(item))
                        activeTags.add(info.id)
                        lastPostedStatus[info.id] = status
                    }
                }
                StatusCode.isStatusCompleted(status) -> {
                    cancelOngoing(nm, info.id)
                    if (notifiedCompleted.add(info.id) && settings.finishNotify) {
                        nm.notify(doneTagFor(info.id), info.id.hashCode(), buildCompletedNotification(item))
                    }
                }
                else -> {
                    cancelOngoing(nm, info.id)
                }
            }
        }
    }

    private fun cancelOngoing(nm: NotificationManager, id: UUID) {
        activeTags.remove(id)
        nm.cancel(tagFor(id), id.hashCode())
        lastProgressUpdate.remove(id)
        lastPostedStatus.remove(id)
    }

    private fun buildProgressNotification(item: InfoAndPieces): Notification {
        val info = item.info
        val totalBytes = info.totalBytes
        val downloaded = item.downloadedBytes
        val fraction = item.progressFraction
        val progress = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) } ?: 0
        val indeterminate = info.statusCode == StatusCode.STATUS_FETCH_METADATA || totalBytes <= 0L

        val text = if (info.statusCode == StatusCode.STATUS_FETCH_METADATA) {
            appContext.getString(R.string.fetching_metadata)
        } else {
            val downText = Formatter.formatFileSize(appContext, downloaded)
            val totalText = if (totalBytes > 0L) Formatter.formatFileSize(appContext, totalBytes) else appContext.getString(R.string.not_available)
            val speed = item.totalSpeedBytesPerSec
            val eta = DownloadUtils.calcEtaSeconds(totalBytes, downloaded, speed)
            val etaText = if (eta >= 0L) DateUtils.formatElapsedTime(eta) else "∞"
            "$downText / $totalText • $etaText"
        }

        return NotificationCompat.Builder(appContext, CHANNEL_ACTIVE_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(info.fileName)
            .setContentText(text)
            .setProgress(100, progress, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openAppIntent())
            .addAction(0, appContext.getString(R.string.pause), actionIntent(NotificationReceiver.ACTION_PAUSE_RESUME, info.id, 1))
            .addAction(0, appContext.getString(R.string.cancel), actionIntent(NotificationReceiver.ACTION_CANCEL, info.id, 2))
            .build()
    }

    private fun buildPendingNotification(item: InfoAndPieces): Notification {
        val info = item.info
        val statusText = when (info.statusCode) {
            StatusCode.STATUS_PAUSED -> appContext.getString(R.string.paused)
            StatusCode.STATUS_WAITING_FOR_NETWORK -> appContext.getString(R.string.waiting_for_network)
            StatusCode.STATUS_WAITING_TO_RETRY -> appContext.getString(R.string.waiting_for_retry)
            else -> appContext.getString(R.string.pending)
        }
        return NotificationCompat.Builder(appContext, CHANNEL_PENDING_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(info.fileName)
            .setContentText(statusText)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openAppIntent())
            .addAction(0, appContext.getString(R.string.resume), actionIntent(NotificationReceiver.ACTION_PAUSE_RESUME, info.id, 3))
            .addAction(0, appContext.getString(R.string.cancel), actionIntent(NotificationReceiver.ACTION_CANCEL, info.id, 4))
            .build()
    }

    private fun buildCompletedNotification(item: InfoAndPieces): Notification {
        val info = item.info
        val isSuccess = StatusCode.isStatusSuccess(info.statusCode)
        val channelId = CHANNEL_COMPLETE_SOUND_VIBRATE_ID

        val contentText = if (isSuccess) {
            val sizeText = if (info.totalBytes >= 0L) Formatter.formatFileSize(appContext, info.totalBytes) else ""
            if (sizeText.isNotEmpty()) "${appContext.getString(R.string.download_finished)} • $sizeText"
            else appContext.getString(R.string.download_finished)
        } else {
            info.statusMsg ?: appContext.getString(R.string.error)
        }

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(if (isSuccess) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(info.fileName)
            .setContentText(contentText)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openAppIntent())
        return builder.build()
    }

    private val cachedOpenAppIntent: PendingIntent by lazy {
        PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun openAppIntent(): PendingIntent = cachedOpenAppIntent

    private fun actionIntent(action: String, id: UUID, reqOffset: Int): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            id.hashCode() * 10 + reqOffset,
            Intent(appContext, NotificationReceiver::class.java).apply {
                this.action = action
                putExtra(NotificationReceiver.EXTRA_DOWNLOAD_ID, id.toString())
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun hasNotifyPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun tagFor(id: UUID): String = "dl_$id"
    private fun doneTagFor(id: UUID): String = "done_$id"

    companion object {
        const val CHANNEL_ACTIVE_ID = "download_active"
        private const val CHANNEL_PENDING_ID = "download_pending"
        private const val LEGACY_CHANNEL_COMPLETE_ID = "download_complete"
        private const val CHANNEL_COMPLETE_SOUND_VIBRATE_ID = "download_complete_sv"
        private const val CHANNEL_COMPLETE_SOUND_ID = "download_complete_s"
        private const val CHANNEL_COMPLETE_VIBRATE_ID = "download_complete_v"
        private const val CHANNEL_COMPLETE_SILENT_ID = "download_complete_silent"
        private const val MIN_PROGRESS_INTERVAL_MS = 500L
    }
}
