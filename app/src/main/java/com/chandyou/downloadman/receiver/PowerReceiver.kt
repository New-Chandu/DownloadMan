package com.chandyou.downloadman.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.chandyou.downloadman.DownloadManApp
import kotlinx.coroutines.launch

class PowerReceiver : BroadcastReceiver() {
    private var lastBatteryCheckMs = 0L
    private var lastLevel = -1
    private var lastPlugged = -1

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BATTERY_CHANGED) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
            if (level == lastLevel && plugged == lastPlugged) return
            val now = System.currentTimeMillis()
            if (now - lastBatteryCheckMs < 15_000L && plugged == lastPlugged) return
            lastLevel = level
            lastPlugged = plugged
            lastBatteryCheckMs = now
        }
        val app = context.applicationContext as DownloadManApp
        val settings = app.settingsStore.settings.value
        if (!settings.onlyCharging && !settings.batteryControl) return

        app.engine.pauseActiveForConstraints()
        val pending = goAsync()
        app.appScope.launch {
            try {
                app.engine.rescheduleWaitingDownloads()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun intentFilter(): IntentFilter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
    }
}
