package com.chandyou.downloadman

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.util.Log
import android.webkit.CookieManager
import com.chandyou.downloadman.core.browser.AdblockListSyncer
import com.chandyou.downloadman.core.crash.CrashLogger
import com.chandyou.downloadman.core.engine.DownloadEngine
import com.chandyou.downloadman.core.engine.EngineConfig
import com.chandyou.downloadman.core.notifications.DownloadNotifier
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.core.settings.SettingsStore
import com.chandyou.downloadman.core.storage.AppDatabase
import com.chandyou.downloadman.core.storage.DownloadRepository
import com.chandyou.downloadman.core.system.AndroidFileStorage
import com.chandyou.downloadman.receiver.PowerReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DownloadManApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }
    val fileStorage: AndroidFileStorage by lazy { AndroidFileStorage(this) }
    val repository: DownloadRepository by lazy {
        val db = AppDatabase.getInstance(this)
        DownloadRepository(
            db.downloadDao(),
            fileStorage,
            db.userAgentDao(),
            db.browserBookmarkDao(),
            db.adblockRuleDao(),
            db.adblockSourceDao(),
            db.browserScriptDao()
        )
    }
    val notifier: DownloadNotifier by lazy {
        DownloadNotifier(this, repository, settingsStore)
    }
    val engine: DownloadEngine by lazy {
        DownloadEngine(
            repo = repository,
            storage = fileStorage,
            configProvider = {
                val s = settingsStore.settings.value
                EngineConfig(
                    timeoutMs = s.timeoutSeconds * 1000,
                    maxRetries = s.maxRetries,
                    speedLimitKbps = s.speedLimitKbps,
                    maxActiveDownloads = s.maxActiveDownloads,
                    deleteFileIfError = s.deleteFileIfError,
                    preallocateDiskSpace = s.preallocateDiskSpace,
                    moveAfterDownloadDir = if (s.moveAfterDownload) s.moveAfterDownloadDir else null,
                    isNetworkAvailable = { unmeteredOnly ->
                        checkNetworkAvailable(unmeteredOnly || s.defaultUnmeteredOnly, s.enableRoaming)
                    },
                    isPowerConstraintSatisfied = { checkPowerConstraints(s) },
                    cookieProvider = { url -> runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull() },
                    onPostProcessError = { id, fileName, message, isUncompress ->
                        notifier.notifyPostProcessError(id, fileName, message, isUncompress)
                    }
                )
            }
        )
    }

    private var powerReceiver: PowerReceiver? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val trimMemoryListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    @Volatile
    private var lastNetworkState: Triple<Boolean, Boolean, Boolean>? = null

    fun addTrimMemoryListener(listener: () -> Unit) {
        trimMemoryListeners.add(listener)
    }

    fun removeTrimMemoryListener(listener: () -> Unit) {
        trimMemoryListeners.remove(listener)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            trimMemoryListeners.forEach { runCatching { it() } }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val initial = settingsStore.settings.value
        CrashLogger.install(this)
        notifier.createChannels()
        notifier.startObserving(appScope)
        syncConstraintListeners(initial)
        syncBrowserComponents(this, initial.browserDisableFromSystem, initial.browserLauncherIcon)
        if (initial.adblockEnabled && initial.adblockAutoUpdate &&
            AdblockListSyncer.shouldAutoUpdate(initial.adblockLastAutoUpdateMs)
        ) {
            appScope.launch {
                val summary = AdblockListSyncer.syncEnabledSources(repository)
                if (summary.syncedSources > 0) {
                    settingsStore.update { it.copy(adblockLastAutoUpdateMs = System.currentTimeMillis()) }
                    Log.i("ADBLOCK", "Auto-updated ${summary.syncedSources} source(s), ${summary.totalRules} rules")
                }
            }
        }
        appScope.launch {
            settingsStore.settings.collect { s ->
                syncConstraintListeners(s)
            }
        }
    }

    @Synchronized
    private fun syncConstraintListeners(settings: AppSettings) {
        val needsPower = settings.onlyCharging || settings.batteryControl
        if (needsPower && powerReceiver == null) {
            val receiver = PowerReceiver()
            runCatching {
                registerReceiver(receiver, PowerReceiver.intentFilter(), Context.RECEIVER_NOT_EXPORTED)
                powerReceiver = receiver
            }
        } else if (!needsPower && powerReceiver != null) {
            val receiver = powerReceiver
            powerReceiver = null
            if (receiver != null) runCatching { unregisterReceiver(receiver) }
        }

        val needsNetwork = settings.autoConnect
        if (needsNetwork && networkCallback == null) {
            registerNetworkCallback()
        } else if (!needsNetwork && networkCallback != null) {
            val cb = networkCallback
            networkCallback = null
            if (cb != null) {
                runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
            }
            lastNetworkState = null
        }
    }

    companion object {
        fun syncBrowserComponents(
            context: Context,
            disableFromSystem: Boolean,
            enableLauncherIcon: Boolean
        ) {
            val prefs = context.applicationContext.getSharedPreferences("downloadman_components", Context.MODE_PRIVATE)
            val key = "$disableFromSystem|$enableLauncherIcon"
            if (prefs.getString("last_browser_alias_state", null) == key) return
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                ComponentName(context, "${context.packageName}.BrowserAlias"),
                if (disableFromSystem) {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                },
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                ComponentName(context, "${context.packageName}.BrowserIconAlias"),
                if (enableLauncherIcon) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP
            )
            prefs.edit().putString("last_browser_alias_state", key).apply()
        }
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (settingsStore.settings.value.autoConnect) {
                    appScope.launch { engine.rescheduleWaitingDownloads() }
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val state = Triple(
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
                )
                if (state == lastNetworkState) return
                lastNetworkState = state
                appScope.launch {
                    pauseActiveForNetworkConstraints()
                    if (state.first && settingsStore.settings.value.autoConnect) {
                        engine.rescheduleWaitingDownloads()
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    /** Pauses active downloads when the current network violates global unmetered/roaming settings. */
    suspend fun pauseActiveForNetworkConstraints() {
        val activeIds = engine.activeIds.value
        if (activeIds.isEmpty()) return
        val s = settingsStore.settings.value
        val items = repository.observeAllInfoAndPieces().first()
        items.forEach { item ->
            if (item.info.id in activeIds) {
                val needUnmetered = item.info.unmeteredConnectionsOnly || s.defaultUnmeteredOnly
                if (!checkNetworkAvailable(needUnmetered, s.enableRoaming)) {
                    engine.pauseDownload(item.info.id)
                }
            }
        }
    }

    private fun checkNetworkAvailable(unmeteredOnly: Boolean, enableRoaming: Boolean): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (!enableRoaming && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)) return false
        return if (unmeteredOnly) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } else {
            true
        }
    }

    private fun checkPowerConstraints(settings: AppSettings): Boolean {
        val bm = getSystemService(BatteryManager::class.java) ?: return true
        if (settings.onlyCharging) return bm.isCharging
        if (settings.batteryControl) {
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val threshold = if (settings.customBatteryControl) settings.customBatteryControlValue else 15
            if (pct in 0..100 && pct < threshold) return false
        }
        return true
    }
}
