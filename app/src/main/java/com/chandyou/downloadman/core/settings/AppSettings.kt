package com.chandyou.downloadman.core.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class SitePermissionType {
    CAMERA,
    MICROPHONE,
    LOCATION,
    CLIPBOARD,
    PROTECTED_MEDIA
}

enum class SitePermissionDecision {
    ASK,
    ALLOW,
    BLOCK
}

enum class AppLockMethod {
    PIN_ONLY,
    FINGERPRINT_AND_PIN
}

enum class AppPinSource {
    APP_PIN,
    DEVICE_PIN
}

data class SearchEnginePreset(val name: String, val urlTemplate: String)

data class FavoriteSite(val name: String, val url: String, val iconPath: String = "")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val progressNotify: Boolean = true,
    val finishNotify: Boolean = true,
    val pendingNotify: Boolean = true,
    val defaultSaveDir: String = "",
    val moveAfterDownload: Boolean = false,
    val moveAfterDownloadDir: String = "",
    val preallocateDiskSpace: Boolean = false,
    val defaultUnmeteredOnly: Boolean = false,
    val enableRoaming: Boolean = true,
    val autostart: Boolean = false,
    val cpuDoNotSleep: Boolean = false,
    val onlyCharging: Boolean = false,
    val batteryControl: Boolean = false,
    val customBatteryControl: Boolean = false,
    val customBatteryControlValue: Int = 30,
    val autoConnect: Boolean = true,
    val defaultRetry: Boolean = true,
    val replaceDuplicateDownloads: Boolean = false,
    val maxActiveDownloads: Int = 3,
    val maxRetries: Int = 5,
    val maxThreads: Int = 16,
    val lastNumPieces: Int = 8,
    val lastRetryOnError: Boolean = true,
    val lastReplaceExisting: Boolean = false,
    val lastUncompressArchive: Boolean = false,
    val lastUnmeteredOnly: Boolean = false,
    val lastDownloadDir: String = "",
    val speedLimitKbps: Int = 0,
    val timeoutSeconds: Int = 20,
    val deleteFileIfError: Boolean = false,
    val browserStartPage: String = DEFAULT_START_PAGE,
    val browserSearchEngine: String = SEARCH_TEMPLATE,
    val browserJavaScript: Boolean = true,
    val browserAllowPopupWindows: Boolean = false,
    val browserEnableCaching: Boolean = true,
    val browserCookies: Boolean = true,
    val browserDoNotTrack: Boolean = true,
    val browserSpoofDesktopUa: Boolean = false,
    val browserHideMenuIcon: Boolean = false,
    val browserDisabledPromptCount: Int = 0,
    val browserDisableFromSystem: Boolean = false,
    val browserLauncherIcon: Boolean = false,
    val pasteLinkAutoPaste: Boolean = true,
    val browserForceDarkMode: Boolean = false,
    val browserDarkModeStyle: String = DARK_STYLE_SMART,
    val browserDarkModeBrightness: Int = 100,
    val browserDarkModeContrast: Int = 100,
    val browserDarkModeExcludedHosts: Set<String> = emptySet(),
    val adblockEnabled: Boolean = true,
    val adblockAggressive: Boolean = false,
    val cosmeticBlockingEnabled: Boolean = true,
    val adblockAutoUpdate: Boolean = true,
    val adblockLastAutoUpdateMs: Long = 0L,
    val adblockBlockCookiePopups: Boolean = true,
    val adblockBlockAppPopups: Boolean = true,
    val adblockPausedHosts: Set<String> = emptySet(),
    val adblockAggressiveHosts: Set<String> = emptySet(),
    val adblockAggressiveDisabledHosts: Set<String> = emptySet(),
    val siteDarkModeEnabledHosts: Set<String> = emptySet(),
    val spoofDesktopHosts: Set<String> = emptySet(),
    val spoofDesktopDisabledHosts: Set<String> = emptySet(),
    val browserHighlightColor: Int = DEFAULT_HIGHLIGHT_COLOR,
    val browserDefaultTimerSkipper: Boolean = false,
    val browserDefaultClickHijack: Boolean = false,
    val sitePopupBlockedHosts: Set<String> = emptySet(),
    val sitePopupAllowedHosts: Set<String> = emptySet(),
    val timerSkipperHosts: Set<String> = emptySet(),
    val timerSkipperDisabledHosts: Set<String> = emptySet(),
    val clickHijackBlockedHosts: Set<String> = emptySet(),
    val clickHijackAllowedHosts: Set<String> = emptySet(),
    val videoDetectorEnabledHosts: Set<String> = emptySet(),
    val askDisableBatteryOptimization: Boolean = true,
    val browserHttpsOnly: Boolean = false,
    val httpsExceptionsHosts: Set<String> = emptySet(),
    val browserDefaultTextZoom: Int = 100,
    val siteTextZoomByHost: Map<String, Int> = emptyMap(),
    val sitePermissions: Map<String, SitePermissionDecision> = emptyMap(),
    val browserBlockThirdPartyCookies: Boolean = false,
    val siteBlockThirdPartyCookiesHosts: Set<String> = emptySet(),
    val siteAllowThirdPartyCookiesHosts: Set<String> = emptySet(),
    val browserStrictReferer: Boolean = false,
    val siteStrictRefererHosts: Set<String> = emptySet(),
    val siteStrictRefererDisabledHosts: Set<String> = emptySet(),
    val browserClearSiteDataOnTabClose: Boolean = false,
    val autoClearSiteDataHosts: Set<String> = emptySet(),
    val biometricAppLock: Boolean = false,
    val appLockMethod: AppLockMethod = AppLockMethod.PIN_ONLY,
    val appPinSource: AppPinSource = AppPinSource.APP_PIN,
    val appPinLength: Int = 4,
    val appPinHash: String = "",
    val appLockTimeoutMs: Long = 0L,
    val downloadShowThumbnails: Boolean = false,
    val downloadGridView: Boolean = false,
    val favoriteSites: List<FavoriteSite> = emptyList(),
    val bookmarkIconPaths: Map<String, String> = emptyMap(),
    val searchEngines: List<SearchEnginePreset> = SEARCH_ENGINES,
    val startPageShowClipboard: Boolean = true,
    val showStartWidgets: Boolean = true,
    val showStartFavorites: Boolean = true,
    val showStartBookmarks: Boolean = true,
    val startPageShowEngines: Boolean = true,
    val startPageBgColor: Int = 0,
    val startPageFontScale: Int = 100,
    val onboardingCompleted: Boolean = false
) {
    fun isPopupBlockedForHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("www.")
        if (h.isNotEmpty()) {
            if (h in sitePopupBlockedHosts) return true
            if (h in sitePopupAllowedHosts) return false
        }
        return !browserAllowPopupWindows
    }

    fun isTimerSkipperEnabledForHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("www.")
        if (h.isNotEmpty()) {
            if (h in timerSkipperHosts) return true
            if (h in timerSkipperDisabledHosts) return false
        }
        return browserDefaultTimerSkipper
    }

    fun isClickHijackBlockedForHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("www.")
        if (h.isNotEmpty()) {
            if (h in clickHijackBlockedHosts) return true
            if (h in clickHijackAllowedHosts) return false
        }
        return browserDefaultClickHijack
    }

    fun isVideoDetectorEnabledForHost(host: String): Boolean {
        val h = normalizeHostKey(host)
        return h.isNotEmpty() && h in videoDetectorEnabledHosts
    }

    fun withVideoDetectorForHost(host: String, enabled: Boolean): AppSettings {
        val h = normalizeHostKey(host)
        if (h.isEmpty()) return this
        val updated = if (enabled) videoDetectorEnabledHosts + h else videoDetectorEnabledHosts - h
        return copy(videoDetectorEnabledHosts = updated)
    }

    fun isDarkModeEnabledForHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("www.")
        if (h.isNotEmpty()) {
            if (h in siteDarkModeEnabledHosts) return true
            if (h in browserDarkModeExcludedHosts) return false
        }
        return browserForceDarkMode
    }

    fun isAggressiveEnabledForHost(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("www.")
        if (h.isNotEmpty()) {
            if (h in adblockAggressiveHosts) return true
            if (h in adblockAggressiveDisabledHosts) return false
        }
        return adblockAggressive
    }

    fun isSpoofDesktopForHost(host: String): Boolean {
        val h = normalizeHostKey(host)
        if (h.isNotEmpty()) {
            if (h in spoofDesktopHosts) return true
            if (h in spoofDesktopDisabledHosts) return false
        }
        return browserSpoofDesktopUa
    }

    fun textZoomForHost(host: String): Int {
        val h = normalizeHostKey(host)
        if (h.isNotEmpty()) {
            siteTextZoomByHost[h]?.let { return it.coerceIn(50, 200) }
        }
        return browserDefaultTextZoom.coerceIn(50, 200)
    }

    fun withHostTextZoom(host: String, zoomPercent: Int): AppSettings {
        val h = normalizeHostKey(host)
        if (h.isEmpty()) return copy(browserDefaultTextZoom = zoomPercent.coerceIn(50, 200))
        val clamped = zoomPercent.coerceIn(50, 200)
        val updated = LinkedHashMap(siteTextZoomByHost)
        if (clamped == browserDefaultTextZoom.coerceIn(50, 200)) {
            updated.remove(h)
        } else {
            updated[h] = clamped
        }
        return copy(siteTextZoomByHost = updated)
    }

    fun permissionForHost(host: String, type: SitePermissionType): SitePermissionDecision {
        val h = normalizeHostKey(host)
        if (h.isNotEmpty()) {
            sitePermissions[permissionKey(h, type)]?.let { return it }
        }
        return if (type == SitePermissionType.PROTECTED_MEDIA) SitePermissionDecision.ALLOW else SitePermissionDecision.ASK
    }

    fun withHostPermission(
        host: String,
        type: SitePermissionType,
        decision: SitePermissionDecision
    ): AppSettings {
        val h = normalizeHostKey(host)
        if (h.isEmpty()) return this
        val updated = LinkedHashMap(sitePermissions)
        val key = permissionKey(h, type)
        val defaultDecision = if (type == SitePermissionType.PROTECTED_MEDIA) SitePermissionDecision.ALLOW else SitePermissionDecision.ASK
        if (decision == defaultDecision) {
            updated.remove(key)
        } else {
            updated[key] = decision
        }
        return copy(sitePermissions = updated)
    }

    fun permissionsSummaryForHost(host: String): Map<SitePermissionType, SitePermissionDecision> {
        val h = normalizeHostKey(host)
        if (h.isEmpty()) return emptyMap()
        return SitePermissionType.entries.associateWith { type -> permissionForHost(h, type) }
    }

    fun isHttpsExceptionForHost(host: String): Boolean {
        val h = normalizeHostKey(host)
        return h.isNotEmpty() && h in httpsExceptionsHosts
    }

    fun isThirdPartyCookiesBlockedForHost(host: String): Boolean {
        val h = normalizeHostKey(host)
        if (h.isNotEmpty()) {
            if (h in siteBlockThirdPartyCookiesHosts) return true
            if (h in siteAllowThirdPartyCookiesHosts) return false
        }
        return browserBlockThirdPartyCookies
    }

    fun isStrictRefererForHost(host: String): Boolean {
        val h = normalizeHostKey(host)
        if (h.isNotEmpty()) {
            if (h in siteStrictRefererHosts) return true
            if (h in siteStrictRefererDisabledHosts) return false
        }
        return browserStrictReferer
    }

    fun isAutoClearSiteDataForHost(host: String): Boolean {
        val h = normalizeHostKey(host)
        return browserClearSiteDataOnTabClose || (h.isNotEmpty() && h in autoClearSiteDataHosts)
    }

    fun withoutHostOverrides(host: String): AppSettings {
        val h = normalizeHostKey(host)
        if (h.isEmpty()) return this
        val prefix = "$h|"
        return copy(
            sitePermissions = sitePermissions.filterKeys { !it.startsWith(prefix) },
            siteTextZoomByHost = siteTextZoomByHost - h,
            sitePopupBlockedHosts = sitePopupBlockedHosts - h,
            sitePopupAllowedHosts = sitePopupAllowedHosts - h,
            timerSkipperHosts = timerSkipperHosts - h,
            timerSkipperDisabledHosts = timerSkipperDisabledHosts - h,
            clickHijackBlockedHosts = clickHijackBlockedHosts - h,
            clickHijackAllowedHosts = clickHijackAllowedHosts - h,
            siteBlockThirdPartyCookiesHosts = siteBlockThirdPartyCookiesHosts - h,
            siteAllowThirdPartyCookiesHosts = siteAllowThirdPartyCookiesHosts - h,
            siteStrictRefererHosts = siteStrictRefererHosts - h,
            siteStrictRefererDisabledHosts = siteStrictRefererDisabledHosts - h,
            autoClearSiteDataHosts = autoClearSiteDataHosts - h,
            httpsExceptionsHosts = httpsExceptionsHosts - h,
            adblockPausedHosts = adblockPausedHosts - h,
            adblockAggressiveHosts = adblockAggressiveHosts - h,
            adblockAggressiveDisabledHosts = adblockAggressiveDisabledHosts - h,
            siteDarkModeEnabledHosts = siteDarkModeEnabledHosts - h,
            browserDarkModeExcludedHosts = browserDarkModeExcludedHosts - h,
            spoofDesktopHosts = spoofDesktopHosts - h,
            spoofDesktopDisabledHosts = spoofDesktopDisabledHosts - h,
            videoDetectorEnabledHosts = videoDetectorEnabledHosts - h
        )
    }

    fun normalized(): AppSettings {
        val filteredEngines = searchEngines
            .filterNot { isRemovedSearchEngine(it.urlTemplate) }
            .ifEmpty { SEARCH_ENGINES }
        val rawSearchEngine = browserSearchEngine.trim()
        val resolvedSearchEngine = if (rawSearchEngine.isBlank() || isRemovedSearchEngine(rawSearchEngine)) {
            SEARCH_TEMPLATE
        } else {
            rawSearchEngine
        }
        val safeMaxThreads = if (maxThreads in VALID_MAX_THREADS) maxThreads else 16
        return copy(
            customBatteryControlValue = customBatteryControlValue.coerceIn(10, 80),
            maxActiveDownloads = maxActiveDownloads.coerceIn(1, 10),
            maxRetries = maxRetries.coerceIn(0, 20),
            maxThreads = safeMaxThreads,
            lastNumPieces = lastNumPieces.coerceIn(1, safeMaxThreads),
            speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
            timeoutSeconds = timeoutSeconds.coerceIn(5, 120),
            browserStartPage = browserStartPage.trim().ifBlank { DEFAULT_START_PAGE },
            browserSearchEngine = resolvedSearchEngine,
            browserDarkModeStyle = browserDarkModeStyle.takeIf {
                it == DARK_STYLE_SMART || it == DARK_STYLE_INVERT || it == DARK_STYLE_HIGH_CONTRAST
            } ?: DARK_STYLE_SMART,
            browserDarkModeBrightness = browserDarkModeBrightness.coerceIn(70, 120),
            browserDarkModeContrast = browserDarkModeContrast.coerceIn(80, 130),
            browserDefaultTextZoom = browserDefaultTextZoom.coerceIn(50, 200),
            siteTextZoomByHost = siteTextZoomByHost.mapValues { it.value.coerceIn(50, 200) },
            appPinLength = if (appPinLength == 6) 6 else 4,
            appLockTimeoutMs = if (appLockTimeoutMs in VALID_LOCK_TIMEOUTS_MS) appLockTimeoutMs else 0L,
            searchEngines = filteredEngines,
            startPageFontScale = startPageFontScale.coerceIn(80, 130),
            browserDisabledPromptCount = browserDisabledPromptCount.coerceIn(0, 2)
        )
    }

    fun withSearchEngineSelection(urlTemplate: String): AppSettings {
        val nextEngine = urlTemplate.trim().ifBlank { SEARCH_TEMPLATE }
        return copy(browserSearchEngine = nextEngine)
    }

    companion object {
        fun normalizeHostKey(host: String): String =
            host.trim().lowercase().removePrefix("www.")

        fun permissionKey(host: String, type: SitePermissionType): String =
            "${normalizeHostKey(host)}|${type.name}"

        fun isDefaultStartPage(url: String): Boolean {
            val clean = url.trim().lowercase()
            return clean.isEmpty() || clean == DEFAULT_START_PAGE
        }

        const val DARK_STYLE_SMART = "SMART"
        const val DARK_STYLE_INVERT = "INVERT"
        const val DARK_STYLE_HIGH_CONTRAST = "HIGH_CONTRAST"
        const val DEFAULT_HIGHLIGHT_COLOR = 0xFFFF5500.toInt()
        val HIGHLIGHT_COLORS = listOf(
            0xFFFF5500.toInt(),
            0xFF3B82F6.toInt(),
            0xFF10B981.toInt(),
            0xFFEC4899.toInt(),
            0xFFF59E0B.toInt(),
            0xFF8B5CF6.toInt()
        )
        const val DEFAULT_START_PAGE = "about:blank"
        const val SEARCH_TEMPLATE = "https://search.brave.com/search?q={searchTerms}"
        val VALID_MAX_THREADS = listOf(16, 32, 64, 128)
        val VALID_LOCK_TIMEOUTS_MS = listOf(0L, 60_000L, 300_000L, 600_000L, 900_000L)
        val START_PAGE_BG_COLORS = listOf(
            0, // Theme default
            0xFF000000.toInt(),
            0xFF0F1116.toInt(),
            0xFF0E1B2A.toInt(),
            0xFF0E2119.toInt(),
            0xFF211319.toInt(),
            0xFFF5F6F8.toInt()
        )

        private val REMOVED_SEARCH_ENGINE_HOSTS = setOf(
            "startpage.com",
            "perplexity.ai",
            "qwant.com",
            "search.yahoo.com"
        )

        private fun isRemovedSearchEngine(urlTemplate: String): Boolean {
            val lower = urlTemplate.trim().lowercase()
            return REMOVED_SEARCH_ENGINE_HOSTS.any { host -> lower.contains(host) }
        }

        val SEARCH_ENGINES = listOf(
            SearchEnginePreset("Google", "https://google.com/search?ie=UTF-8&source=android-browser&q={searchTerms}"),
            SearchEnginePreset("Brave Search", "https://search.brave.com/search?q={searchTerms}"),
            SearchEnginePreset("DuckDuckGo", "https://duckduckgo.com/?q={searchTerms}"),
            SearchEnginePreset("Bing", "https://www.bing.com/search?q={searchTerms}"),
            SearchEnginePreset("Ecosia", "https://www.ecosia.org/search?q={searchTerms}"),
            SearchEnginePreset("Yandex", "https://yandex.com/?q={searchTerms}"),
            SearchEnginePreset("Swisscows", "https://swisscows.ch/web?query={searchTerms}")
        )
    }
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        val themeName = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
        val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
        return AppSettings(
            themeMode = theme,
            progressNotify = prefs.getBoolean(KEY_PROGRESS_NOTIFY, true),
            finishNotify = prefs.getBoolean(KEY_FINISH_NOTIFY, true),
            pendingNotify = prefs.getBoolean(KEY_PENDING_NOTIFY, true),
            defaultSaveDir = prefs.getString(KEY_SAVE_DIR, "").orEmpty(),
            moveAfterDownload = prefs.getBoolean(KEY_MOVE_AFTER, false),
            moveAfterDownloadDir = prefs.getString(KEY_MOVE_AFTER_DIR, "").orEmpty(),
            preallocateDiskSpace = prefs.getBoolean(KEY_PREALLOCATE, false),
            defaultUnmeteredOnly = prefs.getBoolean(KEY_UNMETERED, false),
            enableRoaming = prefs.getBoolean(KEY_ROAMING, true),
            autostart = prefs.getBoolean(KEY_AUTOSTART, false),
            cpuDoNotSleep = prefs.getBoolean(KEY_CPU_WAKELOCK, false),
            onlyCharging = prefs.getBoolean(KEY_ONLY_CHARGING, false),
            batteryControl = prefs.getBoolean(KEY_BATTERY_CONTROL, false),
            customBatteryControl = prefs.getBoolean(KEY_CUSTOM_BATTERY_CONTROL, false),
            customBatteryControlValue = prefs.getInt(KEY_BATTERY_THRESHOLD, 30),
            autoConnect = prefs.getBoolean(KEY_AUTO_CONNECT, true),
            defaultRetry = prefs.getBoolean(KEY_RETRY, true),
            replaceDuplicateDownloads = prefs.getBoolean(KEY_REPLACE_DUP, false),
            maxActiveDownloads = prefs.getInt(KEY_MAX_ACTIVE, 3),
            maxRetries = prefs.getInt(KEY_MAX_RETRIES, 5),
            maxThreads = prefs.getInt(KEY_MAX_THREADS, 16),
            lastNumPieces = prefs.getInt(KEY_LAST_NUM_PIECES, 8),
            lastRetryOnError = prefs.getBoolean(KEY_LAST_RETRY, prefs.getBoolean(KEY_RETRY, true)),
            lastReplaceExisting = prefs.getBoolean(KEY_LAST_REPLACE, prefs.getBoolean(KEY_REPLACE_DUP, false)),
            lastUncompressArchive = prefs.getBoolean(KEY_LAST_UNCOMPRESS, false),
            lastUnmeteredOnly = prefs.getBoolean(KEY_LAST_UNMETERED, prefs.getBoolean(KEY_UNMETERED, false)),
            lastDownloadDir = prefs.getString(KEY_LAST_DIR, "").orEmpty(),
            speedLimitKbps = prefs.getInt(KEY_SPEED_LIMIT, 0),
            timeoutSeconds = prefs.getInt(KEY_TIMEOUT_SEC, 20),
            deleteFileIfError = prefs.getBoolean(KEY_DELETE_ON_ERROR, false),
            browserStartPage = prefs.getString(KEY_BROWSER_START, AppSettings.DEFAULT_START_PAGE).orEmpty(),
            browserSearchEngine = prefs.getString(KEY_BROWSER_SEARCH_ENGINE, AppSettings.SEARCH_TEMPLATE).orEmpty(),
            browserJavaScript = prefs.getBoolean(KEY_BROWSER_JS, true),
            browserAllowPopupWindows = prefs.getBoolean(KEY_BROWSER_POPUPS, false),
            browserEnableCaching = prefs.getBoolean(KEY_BROWSER_CACHING, true),
            browserCookies = prefs.getBoolean(KEY_BROWSER_COOKIES, true),
            browserDoNotTrack = prefs.getBoolean(KEY_BROWSER_DNT, true),
            browserSpoofDesktopUa = prefs.getBoolean(KEY_BROWSER_SPOOF_DESKTOP_UA, false),
            browserHideMenuIcon = prefs.getBoolean(KEY_BROWSER_HIDE_ICON, false),
            browserDisabledPromptCount = prefs.getInt(KEY_BROWSER_DISABLED_PROMPT_COUNT, 0),
            browserDisableFromSystem = prefs.getBoolean(KEY_BROWSER_DISABLE_SYSTEM, false),
            browserLauncherIcon = prefs.getBoolean(KEY_BROWSER_LAUNCHER_ICON, false),
            pasteLinkAutoPaste = prefs.getBoolean(KEY_PASTE_LINK_AUTO_PASTE, true),
            browserForceDarkMode = prefs.getBoolean(KEY_BROWSER_FORCE_DARK, false),
            browserDarkModeStyle = prefs.getString(KEY_DARK_STYLE, AppSettings.DARK_STYLE_SMART).orEmpty(),
            browserDarkModeBrightness = prefs.getInt(KEY_DARK_BRIGHTNESS, 100),
            browserDarkModeContrast = prefs.getInt(KEY_DARK_CONTRAST, 100),
            browserDarkModeExcludedHosts = prefs.getStringSet(KEY_DARK_EXCLUDED_HOSTS, emptySet()).orEmpty().toHashSet(),
            adblockEnabled = prefs.getBoolean(KEY_ADBLOCK_ENABLED, true),
            adblockAggressive = prefs.getBoolean(KEY_ADBLOCK_AGGRESSIVE, false),
            cosmeticBlockingEnabled = prefs.getBoolean(KEY_ADBLOCK_COSMETIC, true),
            adblockAutoUpdate = prefs.getBoolean(KEY_ADBLOCK_AUTO_UPDATE, true),
            adblockLastAutoUpdateMs = prefs.getLong(KEY_ADBLOCK_LAST_AUTO_UPDATE_MS, 0L),
            adblockBlockCookiePopups = prefs.getBoolean(KEY_ADBLOCK_BLOCK_COOKIES, true),
            adblockBlockAppPopups = prefs.getBoolean(KEY_ADBLOCK_BLOCK_APP_POPUPS, true),
            adblockPausedHosts = prefs.getStringSet(KEY_ADBLOCK_PAUSED_HOSTS, emptySet()).orEmpty().toHashSet(),
            adblockAggressiveHosts = prefs.getStringSet(KEY_ADBLOCK_AGGRESSIVE_HOSTS, emptySet()).orEmpty().toHashSet(),
            adblockAggressiveDisabledHosts = prefs.getStringSet(KEY_ADBLOCK_AGGRESSIVE_DISABLED, emptySet()).orEmpty().toHashSet(),
            siteDarkModeEnabledHosts = prefs.getStringSet(KEY_SITE_DARK_ENABLED_HOSTS, emptySet()).orEmpty().toHashSet(),
            spoofDesktopHosts = prefs.getStringSet(KEY_SPOOF_DESKTOP_HOSTS, emptySet()).orEmpty().toHashSet(),
            spoofDesktopDisabledHosts = prefs.getStringSet(KEY_SPOOF_DESKTOP_DISABLED, emptySet()).orEmpty().toHashSet(),
            browserHighlightColor = prefs.getInt(KEY_BROWSER_HIGHLIGHT_COLOR, AppSettings.DEFAULT_HIGHLIGHT_COLOR),
            browserDefaultTimerSkipper = prefs.getBoolean(KEY_DEFAULT_TIMER_SKIPPER, false),
            browserDefaultClickHijack = prefs.getBoolean(KEY_DEFAULT_CLICK_HIJACK, false),
            sitePopupBlockedHosts = prefs.getStringSet(KEY_SITE_POPUP_BLOCKED, emptySet()).orEmpty().toHashSet(),
            sitePopupAllowedHosts = prefs.getStringSet(KEY_SITE_POPUP_ALLOWED, emptySet()).orEmpty().toHashSet(),
            timerSkipperHosts = prefs.getStringSet(KEY_TIMER_SKIPPER_HOSTS, emptySet()).orEmpty().toHashSet(),
            timerSkipperDisabledHosts = prefs.getStringSet(KEY_TIMER_SKIPPER_DISABLED, emptySet()).orEmpty().toHashSet(),
            clickHijackBlockedHosts = prefs.getStringSet(KEY_CLICK_HIJACK_HOSTS, emptySet()).orEmpty().toHashSet(),
            clickHijackAllowedHosts = prefs.getStringSet(KEY_CLICK_HIJACK_ALLOWED, emptySet()).orEmpty().toHashSet(),
            videoDetectorEnabledHosts = prefs.getStringSet(KEY_VIDEO_DETECTOR_ENABLED_HOSTS, emptySet()).orEmpty().toHashSet(),
            askDisableBatteryOptimization = prefs.getBoolean(KEY_ASK_BATTERY_OPT, true),
            browserHttpsOnly = prefs.getBoolean(KEY_BROWSER_HTTPS_ONLY, false),
            httpsExceptionsHosts = prefs.getStringSet(KEY_HTTPS_EXCEPTIONS, emptySet()).orEmpty().toHashSet(),
            browserDefaultTextZoom = prefs.getInt(KEY_DEFAULT_TEXT_ZOOM, 100),
            siteTextZoomByHost = decodeHostZoomMap(prefs.getStringSet(KEY_SITE_TEXT_ZOOM, emptySet())),
            sitePermissions = decodeSitePermissions(prefs.getStringSet(KEY_SITE_PERMISSIONS, emptySet())),
            browserBlockThirdPartyCookies = prefs.getBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, false),
            siteBlockThirdPartyCookiesHosts = prefs.getStringSet(KEY_SITE_BLOCK_3P_COOKIES, emptySet()).orEmpty().toHashSet(),
            siteAllowThirdPartyCookiesHosts = prefs.getStringSet(KEY_SITE_ALLOW_3P_COOKIES, emptySet()).orEmpty().toHashSet(),
            browserStrictReferer = prefs.getBoolean(KEY_STRICT_REFERER, false),
            siteStrictRefererHosts = prefs.getStringSet(KEY_SITE_STRICT_REFERER, emptySet()).orEmpty().toHashSet(),
            siteStrictRefererDisabledHosts = prefs.getStringSet(KEY_SITE_STRICT_REFERER_DISABLED, emptySet()).orEmpty().toHashSet(),
            browserClearSiteDataOnTabClose = prefs.getBoolean(KEY_CLEAR_SITE_DATA_ON_CLOSE, false),
            autoClearSiteDataHosts = prefs.getStringSet(KEY_AUTO_CLEAR_SITE_HOSTS, emptySet()).orEmpty().toHashSet(),
            biometricAppLock = prefs.getBoolean(KEY_BIOMETRIC_APP_LOCK, false),
            appLockMethod = prefs.getString(KEY_APP_LOCK_METHOD, AppLockMethod.PIN_ONLY.name)
                ?.let { raw -> AppLockMethod.entries.firstOrNull { it.name == raw } }
                ?: AppLockMethod.PIN_ONLY,
            appPinSource = prefs.getString(KEY_APP_PIN_SOURCE, AppPinSource.APP_PIN.name)
                ?.let { raw -> AppPinSource.entries.firstOrNull { it.name == raw } }
                ?: AppPinSource.APP_PIN,
            appPinLength = prefs.getInt(KEY_APP_PIN_LENGTH, 4),
            appPinHash = prefs.getString(KEY_APP_PIN_HASH, "") ?: "",
            appLockTimeoutMs = prefs.getLong(KEY_APP_LOCK_TIMEOUT_MS, 0L),
            downloadShowThumbnails = prefs.getBoolean(KEY_DOWNLOAD_SHOW_THUMBNAILS, false),
            downloadGridView = prefs.getBoolean(KEY_DOWNLOAD_GRID_VIEW, false),
            favoriteSites = decodeFavoriteSites(prefs.getString(KEY_FAVORITE_SITES, null)),
            bookmarkIconPaths = decodeStringMap(prefs.getString(KEY_BOOKMARK_ICON_PATHS, null)),
            searchEngines = decodeSearchEngines(prefs.getString(KEY_SEARCH_ENGINES, null)),
            startPageShowClipboard = prefs.getBoolean(KEY_START_SHOW_CLIPBOARD, true),
            showStartWidgets = prefs.getBoolean(KEY_SHOW_START_WIDGETS, true),
            showStartFavorites = prefs.getBoolean(KEY_SHOW_START_FAVORITES, true),
            showStartBookmarks = prefs.getBoolean(KEY_SHOW_START_BOOKMARKS, true),
            startPageShowEngines = prefs.getBoolean(KEY_START_SHOW_ENGINES, true),
            startPageBgColor = prefs.getInt(KEY_START_BG_COLOR, 0),
            startPageFontScale = prefs.getInt(KEY_START_FONT_SCALE, 100),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        ).normalized()
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val prev = _settings.value
        val next = transform(prev).normalized()
        if (next == prev) return
        _settings.value = next
        prefs.edit {
            if (prev.themeMode != next.themeMode) putString(KEY_THEME, next.themeMode.name)
            if (prev.progressNotify != next.progressNotify) putBoolean(KEY_PROGRESS_NOTIFY, next.progressNotify)
            if (prev.finishNotify != next.finishNotify) putBoolean(KEY_FINISH_NOTIFY, next.finishNotify)
            if (prev.pendingNotify != next.pendingNotify) putBoolean(KEY_PENDING_NOTIFY, next.pendingNotify)
            if (prev.defaultSaveDir != next.defaultSaveDir) putString(KEY_SAVE_DIR, next.defaultSaveDir)
            if (prev.moveAfterDownload != next.moveAfterDownload) putBoolean(KEY_MOVE_AFTER, next.moveAfterDownload)
            if (prev.moveAfterDownloadDir != next.moveAfterDownloadDir) putString(KEY_MOVE_AFTER_DIR, next.moveAfterDownloadDir)
            if (prev.preallocateDiskSpace != next.preallocateDiskSpace) putBoolean(KEY_PREALLOCATE, next.preallocateDiskSpace)
            if (prev.defaultUnmeteredOnly != next.defaultUnmeteredOnly) putBoolean(KEY_UNMETERED, next.defaultUnmeteredOnly)
            if (prev.enableRoaming != next.enableRoaming) putBoolean(KEY_ROAMING, next.enableRoaming)
            if (prev.autostart != next.autostart) putBoolean(KEY_AUTOSTART, next.autostart)
            if (prev.cpuDoNotSleep != next.cpuDoNotSleep) putBoolean(KEY_CPU_WAKELOCK, next.cpuDoNotSleep)
            if (prev.onlyCharging != next.onlyCharging) putBoolean(KEY_ONLY_CHARGING, next.onlyCharging)
            if (prev.batteryControl != next.batteryControl) putBoolean(KEY_BATTERY_CONTROL, next.batteryControl)
            if (prev.customBatteryControl != next.customBatteryControl) putBoolean(KEY_CUSTOM_BATTERY_CONTROL, next.customBatteryControl)
            if (prev.customBatteryControlValue != next.customBatteryControlValue) putInt(KEY_BATTERY_THRESHOLD, next.customBatteryControlValue)
            if (prev.autoConnect != next.autoConnect) putBoolean(KEY_AUTO_CONNECT, next.autoConnect)
            if (prev.defaultRetry != next.defaultRetry) putBoolean(KEY_RETRY, next.defaultRetry)
            if (prev.replaceDuplicateDownloads != next.replaceDuplicateDownloads) putBoolean(KEY_REPLACE_DUP, next.replaceDuplicateDownloads)
            if (prev.maxActiveDownloads != next.maxActiveDownloads) putInt(KEY_MAX_ACTIVE, next.maxActiveDownloads)
            if (prev.maxRetries != next.maxRetries) putInt(KEY_MAX_RETRIES, next.maxRetries)
            if (prev.maxThreads != next.maxThreads) putInt(KEY_MAX_THREADS, next.maxThreads)
            if (prev.lastNumPieces != next.lastNumPieces) putInt(KEY_LAST_NUM_PIECES, next.lastNumPieces)
            if (prev.lastRetryOnError != next.lastRetryOnError) putBoolean(KEY_LAST_RETRY, next.lastRetryOnError)
            if (prev.lastReplaceExisting != next.lastReplaceExisting) putBoolean(KEY_LAST_REPLACE, next.lastReplaceExisting)
            if (prev.lastUncompressArchive != next.lastUncompressArchive) putBoolean(KEY_LAST_UNCOMPRESS, next.lastUncompressArchive)
            if (prev.lastUnmeteredOnly != next.lastUnmeteredOnly) putBoolean(KEY_LAST_UNMETERED, next.lastUnmeteredOnly)
            if (prev.lastDownloadDir != next.lastDownloadDir) putString(KEY_LAST_DIR, next.lastDownloadDir)
            if (prev.speedLimitKbps != next.speedLimitKbps) putInt(KEY_SPEED_LIMIT, next.speedLimitKbps)
            if (prev.timeoutSeconds != next.timeoutSeconds) putInt(KEY_TIMEOUT_SEC, next.timeoutSeconds)
            if (prev.deleteFileIfError != next.deleteFileIfError) putBoolean(KEY_DELETE_ON_ERROR, next.deleteFileIfError)
            if (prev.browserStartPage != next.browserStartPage) putString(KEY_BROWSER_START, next.browserStartPage)
            if (prev.browserSearchEngine != next.browserSearchEngine) putString(KEY_BROWSER_SEARCH_ENGINE, next.browserSearchEngine)
            if (prev.browserJavaScript != next.browserJavaScript) putBoolean(KEY_BROWSER_JS, next.browserJavaScript)
            if (prev.browserAllowPopupWindows != next.browserAllowPopupWindows) putBoolean(KEY_BROWSER_POPUPS, next.browserAllowPopupWindows)
            if (prev.browserEnableCaching != next.browserEnableCaching) putBoolean(KEY_BROWSER_CACHING, next.browserEnableCaching)
            if (prev.browserCookies != next.browserCookies) putBoolean(KEY_BROWSER_COOKIES, next.browserCookies)
            if (prev.browserDoNotTrack != next.browserDoNotTrack) putBoolean(KEY_BROWSER_DNT, next.browserDoNotTrack)
            if (prev.browserSpoofDesktopUa != next.browserSpoofDesktopUa) putBoolean(KEY_BROWSER_SPOOF_DESKTOP_UA, next.browserSpoofDesktopUa)
            if (prev.browserHideMenuIcon != next.browserHideMenuIcon) putBoolean(KEY_BROWSER_HIDE_ICON, next.browserHideMenuIcon)
            if (prev.browserDisabledPromptCount != next.browserDisabledPromptCount) putInt(KEY_BROWSER_DISABLED_PROMPT_COUNT, next.browserDisabledPromptCount)
            if (prev.browserDisableFromSystem != next.browserDisableFromSystem) putBoolean(KEY_BROWSER_DISABLE_SYSTEM, next.browserDisableFromSystem)
            if (prev.browserLauncherIcon != next.browserLauncherIcon) putBoolean(KEY_BROWSER_LAUNCHER_ICON, next.browserLauncherIcon)
            if (prev.pasteLinkAutoPaste != next.pasteLinkAutoPaste) putBoolean(KEY_PASTE_LINK_AUTO_PASTE, next.pasteLinkAutoPaste)
            if (prev.browserForceDarkMode != next.browserForceDarkMode) putBoolean(KEY_BROWSER_FORCE_DARK, next.browserForceDarkMode)
            if (prev.browserDarkModeStyle != next.browserDarkModeStyle) putString(KEY_DARK_STYLE, next.browserDarkModeStyle)
            if (prev.browserDarkModeBrightness != next.browserDarkModeBrightness) putInt(KEY_DARK_BRIGHTNESS, next.browserDarkModeBrightness)
            if (prev.browserDarkModeContrast != next.browserDarkModeContrast) putInt(KEY_DARK_CONTRAST, next.browserDarkModeContrast)
            if (prev.browserDarkModeExcludedHosts != next.browserDarkModeExcludedHosts) putStringSet(KEY_DARK_EXCLUDED_HOSTS, HashSet(next.browserDarkModeExcludedHosts))
            if (prev.adblockEnabled != next.adblockEnabled) putBoolean(KEY_ADBLOCK_ENABLED, next.adblockEnabled)
            if (prev.adblockAggressive != next.adblockAggressive) putBoolean(KEY_ADBLOCK_AGGRESSIVE, next.adblockAggressive)
            if (prev.cosmeticBlockingEnabled != next.cosmeticBlockingEnabled) putBoolean(KEY_ADBLOCK_COSMETIC, next.cosmeticBlockingEnabled)
            if (prev.adblockAutoUpdate != next.adblockAutoUpdate) putBoolean(KEY_ADBLOCK_AUTO_UPDATE, next.adblockAutoUpdate)
            if (prev.adblockLastAutoUpdateMs != next.adblockLastAutoUpdateMs) putLong(KEY_ADBLOCK_LAST_AUTO_UPDATE_MS, next.adblockLastAutoUpdateMs)
            if (prev.adblockBlockCookiePopups != next.adblockBlockCookiePopups) putBoolean(KEY_ADBLOCK_BLOCK_COOKIES, next.adblockBlockCookiePopups)
            if (prev.adblockBlockAppPopups != next.adblockBlockAppPopups) putBoolean(KEY_ADBLOCK_BLOCK_APP_POPUPS, next.adblockBlockAppPopups)
            if (prev.adblockPausedHosts != next.adblockPausedHosts) putStringSet(KEY_ADBLOCK_PAUSED_HOSTS, HashSet(next.adblockPausedHosts))
            if (prev.adblockAggressiveHosts != next.adblockAggressiveHosts) putStringSet(KEY_ADBLOCK_AGGRESSIVE_HOSTS, HashSet(next.adblockAggressiveHosts))
            if (prev.adblockAggressiveDisabledHosts != next.adblockAggressiveDisabledHosts) putStringSet(KEY_ADBLOCK_AGGRESSIVE_DISABLED, HashSet(next.adblockAggressiveDisabledHosts))
            if (prev.siteDarkModeEnabledHosts != next.siteDarkModeEnabledHosts) putStringSet(KEY_SITE_DARK_ENABLED_HOSTS, HashSet(next.siteDarkModeEnabledHosts))
            if (prev.spoofDesktopHosts != next.spoofDesktopHosts) putStringSet(KEY_SPOOF_DESKTOP_HOSTS, HashSet(next.spoofDesktopHosts))
            if (prev.spoofDesktopDisabledHosts != next.spoofDesktopDisabledHosts) putStringSet(KEY_SPOOF_DESKTOP_DISABLED, HashSet(next.spoofDesktopDisabledHosts))
            if (prev.browserHighlightColor != next.browserHighlightColor) putInt(KEY_BROWSER_HIGHLIGHT_COLOR, next.browserHighlightColor)
            if (prev.browserDefaultTimerSkipper != next.browserDefaultTimerSkipper) putBoolean(KEY_DEFAULT_TIMER_SKIPPER, next.browserDefaultTimerSkipper)
            if (prev.browserDefaultClickHijack != next.browserDefaultClickHijack) putBoolean(KEY_DEFAULT_CLICK_HIJACK, next.browserDefaultClickHijack)
            if (prev.sitePopupBlockedHosts != next.sitePopupBlockedHosts) putStringSet(KEY_SITE_POPUP_BLOCKED, HashSet(next.sitePopupBlockedHosts))
            if (prev.sitePopupAllowedHosts != next.sitePopupAllowedHosts) putStringSet(KEY_SITE_POPUP_ALLOWED, HashSet(next.sitePopupAllowedHosts))
            if (prev.timerSkipperHosts != next.timerSkipperHosts) putStringSet(KEY_TIMER_SKIPPER_HOSTS, HashSet(next.timerSkipperHosts))
            if (prev.timerSkipperDisabledHosts != next.timerSkipperDisabledHosts) putStringSet(KEY_TIMER_SKIPPER_DISABLED, HashSet(next.timerSkipperDisabledHosts))
            if (prev.clickHijackBlockedHosts != next.clickHijackBlockedHosts) putStringSet(KEY_CLICK_HIJACK_HOSTS, HashSet(next.clickHijackBlockedHosts))
            if (prev.clickHijackAllowedHosts != next.clickHijackAllowedHosts) putStringSet(KEY_CLICK_HIJACK_ALLOWED, HashSet(next.clickHijackAllowedHosts))
            if (prev.videoDetectorEnabledHosts != next.videoDetectorEnabledHosts) putStringSet(KEY_VIDEO_DETECTOR_ENABLED_HOSTS, HashSet(next.videoDetectorEnabledHosts))
            if (prev.askDisableBatteryOptimization != next.askDisableBatteryOptimization) putBoolean(KEY_ASK_BATTERY_OPT, next.askDisableBatteryOptimization)
            if (prev.browserHttpsOnly != next.browserHttpsOnly) putBoolean(KEY_BROWSER_HTTPS_ONLY, next.browserHttpsOnly)
            if (prev.httpsExceptionsHosts != next.httpsExceptionsHosts) putStringSet(KEY_HTTPS_EXCEPTIONS, HashSet(next.httpsExceptionsHosts))
            if (prev.browserDefaultTextZoom != next.browserDefaultTextZoom) putInt(KEY_DEFAULT_TEXT_ZOOM, next.browserDefaultTextZoom)
            if (prev.siteTextZoomByHost != next.siteTextZoomByHost) putStringSet(KEY_SITE_TEXT_ZOOM, encodeHostZoomMap(next.siteTextZoomByHost))
            if (prev.sitePermissions != next.sitePermissions) putStringSet(KEY_SITE_PERMISSIONS, encodeSitePermissions(next.sitePermissions))
            if (prev.browserBlockThirdPartyCookies != next.browserBlockThirdPartyCookies) putBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, next.browserBlockThirdPartyCookies)
            if (prev.siteBlockThirdPartyCookiesHosts != next.siteBlockThirdPartyCookiesHosts) putStringSet(KEY_SITE_BLOCK_3P_COOKIES, HashSet(next.siteBlockThirdPartyCookiesHosts))
            if (prev.siteAllowThirdPartyCookiesHosts != next.siteAllowThirdPartyCookiesHosts) putStringSet(KEY_SITE_ALLOW_3P_COOKIES, HashSet(next.siteAllowThirdPartyCookiesHosts))
            if (prev.browserStrictReferer != next.browserStrictReferer) putBoolean(KEY_STRICT_REFERER, next.browserStrictReferer)
            if (prev.siteStrictRefererHosts != next.siteStrictRefererHosts) putStringSet(KEY_SITE_STRICT_REFERER, HashSet(next.siteStrictRefererHosts))
            if (prev.siteStrictRefererDisabledHosts != next.siteStrictRefererDisabledHosts) putStringSet(KEY_SITE_STRICT_REFERER_DISABLED, HashSet(next.siteStrictRefererDisabledHosts))
            if (prev.browserClearSiteDataOnTabClose != next.browserClearSiteDataOnTabClose) putBoolean(KEY_CLEAR_SITE_DATA_ON_CLOSE, next.browserClearSiteDataOnTabClose)
            if (prev.autoClearSiteDataHosts != next.autoClearSiteDataHosts) putStringSet(KEY_AUTO_CLEAR_SITE_HOSTS, HashSet(next.autoClearSiteDataHosts))
            if (prev.biometricAppLock != next.biometricAppLock) putBoolean(KEY_BIOMETRIC_APP_LOCK, next.biometricAppLock)
            if (prev.appLockMethod != next.appLockMethod) putString(KEY_APP_LOCK_METHOD, next.appLockMethod.name)
            if (prev.appPinSource != next.appPinSource) putString(KEY_APP_PIN_SOURCE, next.appPinSource.name)
            if (prev.appPinLength != next.appPinLength) putInt(KEY_APP_PIN_LENGTH, next.appPinLength)
            if (prev.appPinHash != next.appPinHash) putString(KEY_APP_PIN_HASH, next.appPinHash)
            if (prev.appLockTimeoutMs != next.appLockTimeoutMs) putLong(KEY_APP_LOCK_TIMEOUT_MS, next.appLockTimeoutMs)
            if (prev.downloadShowThumbnails != next.downloadShowThumbnails) putBoolean(KEY_DOWNLOAD_SHOW_THUMBNAILS, next.downloadShowThumbnails)
            if (prev.downloadGridView != next.downloadGridView) putBoolean(KEY_DOWNLOAD_GRID_VIEW, next.downloadGridView)
            if (prev.favoriteSites != next.favoriteSites) putString(KEY_FAVORITE_SITES, encodeFavoriteSites(next.favoriteSites))
            if (prev.bookmarkIconPaths != next.bookmarkIconPaths) putString(KEY_BOOKMARK_ICON_PATHS, encodeStringMap(next.bookmarkIconPaths))
            if (prev.searchEngines != next.searchEngines) putString(KEY_SEARCH_ENGINES, encodeSearchEngines(next.searchEngines))
            if (prev.startPageShowClipboard != next.startPageShowClipboard) putBoolean(KEY_START_SHOW_CLIPBOARD, next.startPageShowClipboard)
            if (prev.showStartWidgets != next.showStartWidgets) putBoolean(KEY_SHOW_START_WIDGETS, next.showStartWidgets)
            if (prev.showStartFavorites != next.showStartFavorites) putBoolean(KEY_SHOW_START_FAVORITES, next.showStartFavorites)
            if (prev.showStartBookmarks != next.showStartBookmarks) putBoolean(KEY_SHOW_START_BOOKMARKS, next.showStartBookmarks)
            if (prev.startPageShowEngines != next.startPageShowEngines) putBoolean(KEY_START_SHOW_ENGINES, next.startPageShowEngines)
            if (prev.startPageBgColor != next.startPageBgColor) putInt(KEY_START_BG_COLOR, next.startPageBgColor)
            if (prev.startPageFontScale != next.startPageFontScale) putInt(KEY_START_FONT_SCALE, next.startPageFontScale)
            if (prev.onboardingCompleted != next.onboardingCompleted) putBoolean(KEY_ONBOARDING_COMPLETED, next.onboardingCompleted)
        }
    }

    private fun decodeFavoriteSites(raw: String?): List<FavoriteSite> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FavoriteSite>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.isEmpty()) continue
                val name = obj.optString("name").trim().ifBlank { url }
                val iconPath = obj.optString("iconPath").trim()
                out.add(FavoriteSite(name = name, url = url, iconPath = iconPath))
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun encodeFavoriteSites(sites: List<FavoriteSite>): String {
        val arr = JSONArray()
        sites.take(24).forEach { site ->
            arr.put(JSONObject().apply {
                put("name", site.name.trim())
                put("url", site.url.trim())
                if (site.iconPath.isNotBlank()) put("iconPath", site.iconPath.trim())
            })
        }
        return arr.toString()
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k).trim()
                if (k.isNotBlank() && v.isNotBlank()) out[k] = v
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.entries.take(64).forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) obj.put(k, v)
        }
        return obj.toString()
    }

    private fun decodeSearchEngines(raw: String?): List<SearchEnginePreset> {
        if (raw.isNullOrBlank()) return AppSettings.SEARCH_ENGINES
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<SearchEnginePreset>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val tpl = obj.optString("urlTemplate").trim()
                if (name.isEmpty() || tpl.isEmpty()) continue
                out.add(SearchEnginePreset(name = name, urlTemplate = tpl))
            }
            if (out.isEmpty()) AppSettings.SEARCH_ENGINES else out
        }.getOrDefault(AppSettings.SEARCH_ENGINES)
    }

    private fun encodeSearchEngines(engines: List<SearchEnginePreset>): String {
        val arr = JSONArray()
        engines.take(24).forEach { preset ->
            arr.put(JSONObject().apply {
                put("name", preset.name.trim())
                put("urlTemplate", preset.urlTemplate.trim())
            })
        }
        return arr.toString()
    }

    private fun decodeHostZoomMap(raw: Set<String>?): Map<String, Int> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        raw.forEach { entry ->
            val idx = entry.lastIndexOf('=')
            if (idx > 0) {
                val host = AppSettings.normalizeHostKey(entry.substring(0, idx))
                val zoom = entry.substring(idx + 1).toIntOrNull()
                if (host.isNotEmpty() && zoom != null) {
                    out[host] = zoom.coerceIn(50, 200)
                }
            }
        }
        return out
    }

    private fun encodeHostZoomMap(map: Map<String, Int>): HashSet<String> =
        map.entries.mapTo(HashSet()) { "${it.key}=${it.value.coerceIn(50, 200)}" }

    private fun decodeSitePermissions(raw: Set<String>?): Map<String, SitePermissionDecision> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, SitePermissionDecision>()
        raw.forEach { entry ->
            val eq = entry.lastIndexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq)
                val decName = entry.substring(eq + 1)
                val dec = SitePermissionDecision.entries.firstOrNull { it.name == decName }
                if (key.contains('|') && dec != null) {
                    out[key] = dec
                }
            }
        }
        return out
    }

    private fun encodeSitePermissions(map: Map<String, SitePermissionDecision>): HashSet<String> =
        map.entries.mapTo(HashSet()) { "${it.key}=${it.value.name}" }

    companion object {
        private const val PREFS_NAME = "downloadman_settings"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_PROGRESS_NOTIFY = "progress_notify"
        private const val KEY_FINISH_NOTIFY = "finish_notify"
        private const val KEY_PENDING_NOTIFY = "pending_notify"
        private const val KEY_SAVE_DIR = "default_save_dir"
        private const val KEY_MOVE_AFTER = "move_after_download"
        private const val KEY_MOVE_AFTER_DIR = "move_after_download_dir"
        private const val KEY_PREALLOCATE = "preallocate_disk_space"
        private const val KEY_UNMETERED = "default_unmetered"
        private const val KEY_ROAMING = "enable_roaming"
        private const val KEY_AUTOSTART = "autostart"
        private const val KEY_CPU_WAKELOCK = "cpu_do_not_sleep"
        private const val KEY_ONLY_CHARGING = "only_charging"
        private const val KEY_BATTERY_CONTROL = "battery_control"
        private const val KEY_CUSTOM_BATTERY_CONTROL = "custom_battery_control"
        private const val KEY_BATTERY_THRESHOLD = "custom_battery_threshold"
        private const val KEY_AUTO_CONNECT = "auto_connect"
        private const val KEY_RETRY = "default_retry"
        private const val KEY_REPLACE_DUP = "replace_duplicate"
        private const val KEY_MAX_ACTIVE = "max_active_downloads"
        private const val KEY_MAX_RETRIES = "max_retries"
        private const val KEY_LAST_NUM_PIECES = "last_num_pieces"
        private const val KEY_LAST_RETRY = "last_retry_on_error"
        private const val KEY_LAST_REPLACE = "last_replace_existing"
        private const val KEY_LAST_UNCOMPRESS = "last_uncompress_archive"
        private const val KEY_MAX_THREADS = "max_threads"
        private const val KEY_LAST_UNMETERED = "last_unmetered_only"
        private const val KEY_LAST_DIR = "last_download_dir"
        private const val KEY_SPEED_LIMIT = "speed_limit_kbps"
        private const val KEY_TIMEOUT_SEC = "timeout_seconds"
        private const val KEY_DELETE_ON_ERROR = "delete_file_if_error"
        private const val KEY_BROWSER_START = "browser_start_page"
        private const val KEY_BROWSER_SEARCH_ENGINE = "browser_search_engine"
        private const val KEY_BROWSER_JS = "browser_js"
        private const val KEY_BROWSER_POPUPS = "browser_allow_popups"
        private const val KEY_BROWSER_CACHING = "browser_enable_caching"
        private const val KEY_BROWSER_COOKIES = "browser_cookies"
        private const val KEY_BROWSER_DNT = "browser_dnt"
        private const val KEY_BROWSER_SPOOF_DESKTOP_UA = "browser_spoof_desktop_ua"
        private const val KEY_BROWSER_HIDE_ICON = "browser_hide_menu_icon"
        private const val KEY_BROWSER_DISABLED_PROMPT_COUNT = "browser_disabled_prompt_count"
        private const val KEY_BROWSER_DISABLE_SYSTEM = "browser_disable_from_system"
        private const val KEY_BROWSER_LAUNCHER_ICON = "browser_launcher_icon"
        private const val KEY_PASTE_LINK_AUTO_PASTE = "paste_link_auto_paste"
        private const val KEY_BROWSER_FORCE_DARK = "browser_force_dark"
        private const val KEY_DARK_STYLE = "browser_dark_style"
        private const val KEY_DARK_BRIGHTNESS = "browser_dark_brightness"
        private const val KEY_DARK_CONTRAST = "browser_dark_contrast"
        private const val KEY_DARK_EXCLUDED_HOSTS = "browser_dark_excluded_hosts"
        private const val KEY_ADBLOCK_ENABLED = "adblock_enabled"
        private const val KEY_ADBLOCK_AGGRESSIVE = "adblock_aggressive"
        private const val KEY_ADBLOCK_COSMETIC = "adblock_cosmetic"
        private const val KEY_ADBLOCK_AUTO_UPDATE = "adblock_auto_update"
        private const val KEY_ADBLOCK_LAST_AUTO_UPDATE_MS = "adblock_last_auto_update_ms"
        private const val KEY_ADBLOCK_BLOCK_COOKIES = "adblock_block_cookie_popups"
        private const val KEY_ADBLOCK_BLOCK_APP_POPUPS = "adblock_block_app_popups"
        private const val KEY_ADBLOCK_PAUSED_HOSTS = "adblock_paused_hosts"
        private const val KEY_ADBLOCK_AGGRESSIVE_HOSTS = "adblock_aggressive_hosts"
        private const val KEY_ADBLOCK_AGGRESSIVE_DISABLED = "adblock_aggressive_disabled"
        private const val KEY_SITE_DARK_ENABLED_HOSTS = "site_dark_enabled_hosts"
        private const val KEY_SPOOF_DESKTOP_HOSTS = "spoof_desktop_hosts"
        private const val KEY_SPOOF_DESKTOP_DISABLED = "spoof_desktop_disabled"
        private const val KEY_BROWSER_HIGHLIGHT_COLOR = "browser_highlight_color"
        private const val KEY_DEFAULT_TIMER_SKIPPER = "browser_default_timer_skipper"
        private const val KEY_DEFAULT_CLICK_HIJACK = "browser_default_click_hijack"
        private const val KEY_SITE_POPUP_BLOCKED = "site_popup_blocked_hosts"
        private const val KEY_SITE_POPUP_ALLOWED = "site_popup_allowed_hosts"
        private const val KEY_TIMER_SKIPPER_HOSTS = "timer_skipper_hosts"
        private const val KEY_TIMER_SKIPPER_DISABLED = "timer_skipper_disabled_hosts"
        private const val KEY_CLICK_HIJACK_HOSTS = "click_hijack_blocked_hosts"
        private const val KEY_CLICK_HIJACK_ALLOWED = "click_hijack_allowed_hosts"
        private const val KEY_VIDEO_DETECTOR_ENABLED_HOSTS = "video_detector_enabled_hosts"
        private const val KEY_ASK_BATTERY_OPT = "ask_disable_battery_opt"
        private const val KEY_BROWSER_HTTPS_ONLY = "browser_https_only"
        private const val KEY_HTTPS_EXCEPTIONS = "https_exceptions_hosts"
        private const val KEY_DEFAULT_TEXT_ZOOM = "browser_default_text_zoom"
        private const val KEY_SITE_TEXT_ZOOM = "site_text_zoom"
        private const val KEY_SITE_PERMISSIONS = "site_permissions"
        private const val KEY_BLOCK_THIRD_PARTY_COOKIES = "block_third_party_cookies"
        private const val KEY_SITE_BLOCK_3P_COOKIES = "site_block_3p_cookies"
        private const val KEY_SITE_ALLOW_3P_COOKIES = "site_allow_3p_cookies"
        private const val KEY_STRICT_REFERER = "browser_strict_referer"
        private const val KEY_SITE_STRICT_REFERER = "site_strict_referer"
        private const val KEY_SITE_STRICT_REFERER_DISABLED = "site_strict_referer_disabled"
        private const val KEY_CLEAR_SITE_DATA_ON_CLOSE = "clear_site_data_on_close"
        private const val KEY_AUTO_CLEAR_SITE_HOSTS = "auto_clear_site_hosts"
        private const val KEY_BIOMETRIC_APP_LOCK = "biometric_app_lock"
        private const val KEY_APP_LOCK_METHOD = "app_lock_method"
        private const val KEY_APP_PIN_SOURCE = "app_pin_source"
        private const val KEY_APP_PIN_LENGTH = "app_pin_length"
        private const val KEY_APP_PIN_HASH = "app_pin_hash"
        private const val KEY_APP_LOCK_TIMEOUT_MS = "app_lock_timeout_ms"
        private const val KEY_DOWNLOAD_SHOW_THUMBNAILS = "download_show_thumbnails"
        private const val KEY_DOWNLOAD_GRID_VIEW = "download_grid_view"
        private const val KEY_FAVORITE_SITES = "browser_favorite_sites"
        private const val KEY_BOOKMARK_ICON_PATHS = "browser_bookmark_icon_paths"
        private const val KEY_SEARCH_ENGINES = "browser_search_engines"
        private const val KEY_START_SHOW_CLIPBOARD = "browser_start_show_clipboard"
        private const val KEY_SHOW_START_WIDGETS = "browser_show_start_widgets"
        private const val KEY_SHOW_START_FAVORITES = "browser_show_start_favorites"
        private const val KEY_SHOW_START_BOOKMARKS = "browser_show_start_bookmarks"
        private const val KEY_START_SHOW_ENGINES = "browser_start_show_engines"
        private const val KEY_START_BG_COLOR = "browser_start_bg_color"
        private const val KEY_START_FONT_SCALE = "browser_start_font_scale"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    }
}
