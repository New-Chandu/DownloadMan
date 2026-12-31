package com.chandyou.downloadman.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.MainActivity
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.notifications.DownloadNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.UUID

class DownloadService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile
    private var isStopping = false

    private val app: DownloadManApp
        get() = application as DownloadManApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isStopping = false
        startForegroundCompat(buildNotification(activeCount = app.engine.activeIds.value.size.coerceAtLeast(1)))

        when (intent?.action) {
            ACTION_START_DOWNLOAD -> {
                val id = intent.getStringExtra(EXTRA_DOWNLOAD_ID)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                if (id != null) {
                    app.engine.startDownload(id)
                }
                if (app.engine.activeIds.value.isEmpty()) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                ensureMonitoring()
            }
            ACTION_RESUME_ALL -> {
                val ignorePaused = intent.getBooleanExtra(EXTRA_IGNORE_PAUSED, false)
                serviceScope.launch {
                    val count = app.engine.resumeAllDownloads(ignorePaused)
                    if (count == 0 && app.engine.activeIds.value.isEmpty()) {
                        stopSelfCleanly()
                    } else {
                        ensureMonitoring()
                    }
                }
            }
            ACTION_PAUSE_ALL -> {
                app.engine.pauseAllDownloads()
                if (app.engine.activeIds.value.isEmpty()) {
                    stopSelfCleanly()
                } else {
                    ensureMonitoring()
                }
            }
            ACTION_SHUTDOWN -> {
                app.engine.stopAllDownloads()
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            else -> {
                if (app.engine.activeIds.value.isEmpty()) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                ensureMonitoring()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureMonitoring() {
        if (isStopping || monitorJob?.isActive == true) return
        val notifyManager = getSystemService(NotificationManager::class.java)
        monitorJob = serviceScope.launch {
            app.engine.activeIds.collectLatest { activeIds ->
                if (activeIds.isEmpty()) {
                    releaseWakeLock()
                    stopSelfCleanly()
                } else if (!isStopping) {
                    updateWakeLock(app.settingsStore.settings.value.cpuDoNotSleep)
                    notifyManager?.notify(FOREGROUND_NOTIFICATION_ID, buildNotification(activeIds.size))
                }
            }
        }
    }

    private fun updateWakeLock(keepAwake: Boolean) {
        if (!keepAwake) {
            releaseWakeLock()
            return
        }
        if (wakeLock == null) {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DownloadMan::DownloadWakeLock")
                ?.apply { setReferenceCounted(false) }
        }
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        startForeground(
            FOREGROUND_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun stopSelfCleanly() {
        if (isStopping) return
        isStopping = true
        monitorJob?.cancel()
        monitorJob = null
        getSystemService(NotificationManager::class.java)?.cancel(FOREGROUND_NOTIFICATION_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(activeCount: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).apply { action = ACTION_SHUTDOWN },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, DownloadNotifier.CHANNEL_ACTIVE_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(resources.getQuantityString(R.plurals.active_downloads_count, activeCount, activeCount))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        releaseWakeLock()
        monitorJob?.cancel()
        monitorJob = null
        if (app.engine.activeIds.value.isEmpty()) {
            getSystemService(NotificationManager::class.java)?.cancel(FOREGROUND_NOTIFICATION_ID)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val WAKE_LOCK_TIMEOUT_MS = 60 * 60 * 1000L
        private const val FOREGROUND_NOTIFICATION_ID = 1
        private const val ACTION_START_DOWNLOAD = "com.chandyou.downloadman.action.START_DOWNLOAD"
        private const val ACTION_PAUSE_ALL = "com.chandyou.downloadman.action.PAUSE_ALL"
        private const val ACTION_RESUME_ALL = "com.chandyou.downloadman.action.RESUME_ALL"
        private const val ACTION_SHUTDOWN = "com.chandyou.downloadman.action.SHUTDOWN"
        private const val EXTRA_DOWNLOAD_ID = "download_id"
        private const val EXTRA_IGNORE_PAUSED = "ignore_paused"

        fun startDownload(context: Context, id: UUID) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_DOWNLOAD_ID, id.toString())
            }
            context.startForegroundService(intent)
        }

        fun resumeAll(context: Context, ignorePaused: Boolean = false) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_RESUME_ALL
                putExtra(EXTRA_IGNORE_PAUSED, ignorePaused)
            }
            context.startForegroundService(intent)
        }

        fun shutdown(context: Context) {
            (context.applicationContext as? DownloadManApp)?.engine?.stopAllDownloads()
            runCatching { context.stopService(Intent(context, DownloadService::class.java)) }
        }
    }
}
