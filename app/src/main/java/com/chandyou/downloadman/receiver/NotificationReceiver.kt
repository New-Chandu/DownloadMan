package com.chandyou.downloadman.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.service.DownloadService
import kotlinx.coroutines.launch
import java.util.UUID

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as DownloadManApp
        val id = intent.getStringExtra(EXTRA_DOWNLOAD_ID)
            ?.let { runCatching { UUID.fromString(it) }.getOrNull() }

        when (action) {
            ACTION_PAUSE_RESUME -> if (id != null) {
                val pending = goAsync()
                app.appScope.launch {
                    try {
                        val info = app.repository.getInfoById(id) ?: return@launch
                        if (StatusCode.isStatusStoppedOrPaused(info.statusCode) ||
                            info.statusCode == StatusCode.STATUS_PENDING ||
                            info.statusCode == StatusCode.STATUS_WAITING_FOR_NETWORK ||
                            info.statusCode == StatusCode.STATUS_WAITING_TO_RETRY
                        ) {
                            DownloadService.startDownload(context.applicationContext, id)
                        } else {
                            app.engine.pauseDownload(id)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_CANCEL -> if (id != null) {
                val pending = goAsync()
                app.appScope.launch {
                    try {
                        app.engine.stopDownload(id)
                        app.repository.getInfoById(id)?.let { app.repository.deleteInfo(it, withFile = true) }
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_PAUSE_ALL -> app.engine.pauseAllDownloads()
            ACTION_RESUME_ALL -> DownloadService.resumeAll(context.applicationContext, ignorePaused = false)
            ACTION_SHUTDOWN -> DownloadService.shutdown(context.applicationContext)
        }
    }

    companion object {
        const val ACTION_PAUSE_RESUME = "com.chandyou.downloadman.receiver.PAUSE_RESUME"
        const val ACTION_CANCEL = "com.chandyou.downloadman.receiver.CANCEL"
        const val ACTION_PAUSE_ALL = "com.chandyou.downloadman.receiver.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.chandyou.downloadman.receiver.RESUME_ALL"
        const val ACTION_SHUTDOWN = "com.chandyou.downloadman.receiver.SHUTDOWN"
        const val EXTRA_DOWNLOAD_ID = "download_id"
    }
}
