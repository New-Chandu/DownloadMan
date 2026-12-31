package com.chandyou.downloadman.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chandyou.downloadman.DownloadManApp
import com.chandyou.downloadman.service.DownloadService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            val app = context.applicationContext as DownloadManApp
            if (app.settingsStore.settings.value.autostart) {
                DownloadService.resumeAll(app, ignorePaused = true)
            }
        }
    }
}
