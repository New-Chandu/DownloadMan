package com.chandyou.downloadman.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsValidationTest {

    @Test
    fun normalized_clampsOutOfBoundsSettings() {
        val raw = AppSettings(
            customBatteryControlValue = 2,
            maxActiveDownloads = 99,
            maxRetries = -5,
            speedLimitKbps = -100,
            timeoutSeconds = 2
        )
        val normalized = raw.normalized()
        assertEquals(10, normalized.customBatteryControlValue)
        assertEquals(10, normalized.maxActiveDownloads)
        assertEquals(0, normalized.maxRetries)
        assertEquals(0, normalized.speedLimitKbps)
        assertEquals(5, normalized.timeoutSeconds)

        val lowActiveHighTimeout = AppSettings(
            customBatteryControlValue = 99,
            maxActiveDownloads = 0,
            maxRetries = 50,
            timeoutSeconds = 999
        ).normalized()
        assertEquals(80, lowActiveHighTimeout.customBatteryControlValue)
        assertEquals(1, lowActiveHighTimeout.maxActiveDownloads)
        assertEquals(20, lowActiveHighTimeout.maxRetries)
        assertEquals(120, lowActiveHighTimeout.timeoutSeconds)
    }

    @Test
    fun normalized_preservesRememberedDownloadAndShieldPreferences() {
        val prefs = AppSettings(
            lastNumPieces = 0,
            lastRetryOnError = false,
            lastReplaceExisting = true,
            lastUncompressArchive = true,
            lastUnmeteredOnly = true,
            lastDownloadDir = "content://downloads/tree/custom",
            browserDefaultTimerSkipper = true,
            browserDefaultClickHijack = true,
            browserSpoofDesktopUa = true
        ).normalized()
        assertEquals(1, prefs.lastNumPieces)
        assertEquals(false, prefs.lastRetryOnError)
        assertEquals(true, prefs.lastReplaceExisting)
        assertEquals(true, prefs.lastUncompressArchive)
        assertEquals(true, prefs.lastUnmeteredOnly)
        assertEquals("content://downloads/tree/custom", prefs.lastDownloadDir)
        assertEquals(true, prefs.browserDefaultTimerSkipper)
        assertEquals(true, prefs.browserDefaultClickHijack)
        assertEquals(true, prefs.browserSpoofDesktopUa)
        assertFalse(AppSettings().downloadShowThumbnails)
        assertFalse(AppSettings().downloadGridView)
        assertEquals(8, AppSettings().lastNumPieces)
        assertEquals(16, AppSettings().maxThreads)
        assertEquals("https://search.brave.com/search?q={searchTerms}", AppSettings().browserSearchEngine)
        assertEquals(16, AppSettings(maxThreads = 99).normalized().maxThreads)
        assertEquals(32, AppSettings(maxThreads = 32, lastNumPieces = 32).normalized().lastNumPieces)
        assertEquals(128, AppSettings(maxThreads = 128, lastNumPieces = 200).normalized().lastNumPieces)
    }

    @Test
    fun withSearchEngineSelection_keepsDefaultAndCustomStartPage() {
        val google = AppSettings.SEARCH_ENGINES.first { it.name == "Google" }
        val duckDuckGo = AppSettings.SEARCH_ENGINES.first { it.name == "DuckDuckGo" }
        val names = AppSettings.SEARCH_ENGINES.map { it.name }.toSet()
        assertFalse("Startpage" in names)
        assertFalse("Perplexity" in names)
        assertFalse("Qwant" in names)
        assertFalse("Yahoo" in names)

        assertTrue(AppSettings.isDefaultStartPage(AppSettings().browserStartPage))
        val updatedToGoogle = AppSettings().withSearchEngineSelection(google.urlTemplate)
        assertEquals(google.urlTemplate, updatedToGoogle.browserSearchEngine)
        assertEquals(AppSettings.DEFAULT_START_PAGE, updatedToGoogle.browserStartPage)

        val withCustomStart = updatedToGoogle.copy(browserStartPage = "https://news.ycombinator.com")
        val keptCustom = withCustomStart.withSearchEngineSelection(duckDuckGo.urlTemplate)
        assertEquals(duckDuckGo.urlTemplate, keptCustom.browserSearchEngine)
        assertEquals("https://news.ycombinator.com", keptCustom.browserStartPage)

        val revertedToDefault = keptCustom.copy(browserStartPage = "").normalized()
        assertEquals(AppSettings.DEFAULT_START_PAGE, revertedToDefault.browserStartPage)
        assertTrue(AppSettings.isDefaultStartPage(revertedToDefault.browserStartPage))

        val strippedPersisted = AppSettings(
            browserSearchEngine = "https://www.qwant.com/?q={searchTerms}",
            searchEngines = listOf(
                SearchEnginePreset("Startpage", "https://www.startpage.com/sp/search?query={searchTerms}"),
                SearchEnginePreset("Perplexity", "https://www.perplexity.ai/search?q={searchTerms}"),
                SearchEnginePreset("Qwant", "https://www.qwant.com/?q={searchTerms}"),
                SearchEnginePreset("Yahoo", "https://search.yahoo.com/search?p={searchTerms}"),
                google
            )
        ).normalized()
        assertEquals(AppSettings.SEARCH_TEMPLATE, strippedPersisted.browserSearchEngine)
        assertEquals(listOf("Google"), strippedPersisted.searchEngines.map { it.name })
    }

    @Test
    fun perHostZoomPermissionsCookiesRefererAndAutoClear_behavePredictably() {
        var settings = AppSettings(
            browserDefaultTextZoom = 110,
            browserBlockThirdPartyCookies = true,
            browserStrictReferer = false
        ).normalized()

        assertEquals(110, settings.textZoomForHost("www.example.com"))
        settings = settings.withHostTextZoom("www.example.com", 140)
        assertEquals(140, settings.textZoomForHost("example.com"))
        assertEquals(110, settings.textZoomForHost("other.com"))

        // Clamp zoom out-of-bounds
        settings = settings.withHostTextZoom("tiny.example", 15).normalized()
        assertEquals(50, settings.textZoomForHost("tiny.example"))

        // Default Protected Media = ALLOW, default Camera = ASK
        assertEquals(SitePermissionDecision.ALLOW, settings.permissionForHost("media.example", SitePermissionType.PROTECTED_MEDIA))
        assertEquals(SitePermissionDecision.ASK, settings.permissionForHost("media.example", SitePermissionType.CAMERA))

        settings = settings
            .withHostPermission("www.media.example", SitePermissionType.CAMERA, SitePermissionDecision.ALLOW)
            .withHostPermission("www.media.example", SitePermissionType.PROTECTED_MEDIA, SitePermissionDecision.BLOCK)
        assertEquals(SitePermissionDecision.ALLOW, settings.permissionForHost("media.example", SitePermissionType.CAMERA))
        assertEquals(SitePermissionDecision.BLOCK, settings.permissionForHost("media.example", SitePermissionType.PROTECTED_MEDIA))

        // Per-host 3rd-party cookies & strict referer overrides
        val cookieOverrides = settings.copy(
            siteAllowThirdPartyCookiesHosts = setOf("auth.example.com"),
            siteStrictRefererHosts = setOf("strict.example.com"),
            autoClearSiteDataHosts = setOf("ephemeral.example.com"),
            httpsExceptionsHosts = setOf("legacy.example.com")
        )
        assertFalse(cookieOverrides.isThirdPartyCookiesBlockedForHost("www.auth.example.com"))
        assertTrue(cookieOverrides.isThirdPartyCookiesBlockedForHost("tracker.example.com"))
        assertTrue(cookieOverrides.isStrictRefererForHost("www.strict.example.com"))
        assertTrue(cookieOverrides.isAutoClearSiteDataForHost("www.ephemeral.example.com"))
        assertTrue(cookieOverrides.isHttpsExceptionForHost("www.legacy.example.com"))
    }

    @Test
    fun appLockSettings_clampPinLengthAndRelockTimeout() {
        val normalized = AppSettings(
            biometricAppLock = true,
            appLockMethod = AppLockMethod.FINGERPRINT_AND_PIN,
            appPinSource = AppPinSource.APP_PIN,
            appPinLength = 5,
            appLockTimeoutMs = 123_456L
        ).normalized()
        assertEquals(4, normalized.appPinLength)
        assertEquals(0L, normalized.appLockTimeoutMs)

        val valid6 = AppSettings(
            appPinLength = 6,
            appLockTimeoutMs = 900_000L
        ).normalized()
        assertEquals(6, valid6.appPinLength)
        assertEquals(900_000L, valid6.appLockTimeoutMs)
    }

    @Test
    fun startPageSettings_clampFontScaleAndPreserveToggles() {
        val low = AppSettings(
            startPageFontScale = 40,
            startPageShowClipboard = false,
            startPageShowEngines = false,
            startPageBgColor = 0xFF0E1B2A.toInt()
        ).normalized()
        assertEquals(80, low.startPageFontScale)
        assertFalse(low.startPageShowClipboard)
        assertFalse(low.startPageShowEngines)
        assertEquals(0xFF0E1B2A.toInt(), low.startPageBgColor)

        val high = AppSettings(startPageFontScale = 250).normalized()
        assertEquals(130, high.startPageFontScale)
    }

    @Test
    fun mainUiSettings_defaultsAndClampPromptCount() {
        val defaults = AppSettings()
        assertTrue(defaults.pasteLinkAutoPaste)
        assertEquals(0, defaults.browserDisabledPromptCount)

        assertEquals(2, AppSettings(browserDisabledPromptCount = 9).normalized().browserDisabledPromptCount)
        assertEquals(0, AppSettings(browserDisabledPromptCount = -3).normalized().browserDisabledPromptCount)
        assertFalse(AppSettings(pasteLinkAutoPaste = false).normalized().pasteLinkAutoPaste)
        assertTrue(defaults.showStartWidgets)
        assertFalse(AppSettings(showStartWidgets = false).normalized().showStartWidgets)
    }

    @Test
    fun siteIconFetcher_extractBrandNameCleansPrefixesAndDomain() {
        assertEquals("Xyz", com.chandyou.downloadman.core.browser.SiteIconFetcher.extractBrandName("www.xyz.com"))
        assertEquals("Example", com.chandyou.downloadman.core.browser.SiteIconFetcher.extractBrandName("https://m.example.co.uk/path"))
        assertEquals("Github", com.chandyou.downloadman.core.browser.SiteIconFetcher.extractBrandName("https://github.com/repo"))
    }

    @Test
    fun videoDetectorPerHost_defaultsOffNormalizesAndClears() {
        val defaults = AppSettings()
        assertTrue(defaults.videoDetectorEnabledHosts.isEmpty())
        assertFalse(defaults.isVideoDetectorEnabledForHost("example.com"))

        val enabled = defaults.withVideoDetectorForHost("WWW.Example.com", true)
        assertTrue(enabled.isVideoDetectorEnabledForHost("example.com"))
        assertTrue(enabled.isVideoDetectorEnabledForHost("www.example.com"))
        assertFalse(enabled.isVideoDetectorEnabledForHost("other.com"))

        val cleared = enabled.withoutHostOverrides("www.example.com")
        assertFalse(cleared.isVideoDetectorEnabledForHost("example.com"))

        val disabled = enabled.withVideoDetectorForHost("example.com", false)
        assertFalse(disabled.isVideoDetectorEnabledForHost("example.com"))
    }
}
