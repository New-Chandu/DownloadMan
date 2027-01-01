package com.chandyou.downloadman.core.browser

import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.BrowserScript
import com.chandyou.downloadman.core.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockEngineTest {

    @Test
    fun extractHost_normalizesSchemeWwwAndCase() {
        assertEquals("example.com", AdblockEngine.extractHost("https://WWW.Example.COM:8443/path?a=1"))
        assertEquals("sub.domain.org", AdblockEngine.extractHost("http://sub.domain.org/file.html"))
        assertEquals("", AdblockEngine.extractHost(""))
    }

    @Test
    fun shouldBlockRequest_respectsBuiltInCustomMainFrameAndPausedSites() {
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "news.example.com",
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )

        // Never block top-level main frame navigation by ad domain list.
        assertFalse(
            AdblockEngine.shouldBlockRequest(
                pageHost = "doubleclick.net",
                requestUrl = "https://doubleclick.net/info",
                isMainFrame = true,
                adblockEnabled = true,
                aggressive = true,
                pausedHosts = emptySet(),
                customDomainRules = setOf("doubleclick.net")
            )
        )

        // Site paused via Shields disables blocking on that host.
        assertFalse(
            AdblockEngine.shouldBlockRequest(
                pageHost = "news.example.com",
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = true,
                pausedHosts = setOf("news.example.com"),
                customDomainRules = emptySet()
            )
        )

        // Custom domain rule blocks subdomains too.
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "example.com",
                requestUrl = "https://metrics.customtracker.io/collect",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = setOf("customtracker.io")
            )
        )
    }

    @Test
    fun shouldBlockRequest_aggressiveMatchesAdPathFragments() {
        assertFalse(
            AdblockEngine.shouldBlockRequest(
                pageHost = "example.com",
                requestUrl = "https://cdn.example.com/assets/ad_banner_top.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "example.com",
                requestUrl = "https://cdn.example.com/assets/ad_banner_top.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = true,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
    }

    @Test
    fun buildCosmeticCss_mergesGlobalAndHostSpecificRules() {
        val rules = listOf(
            AdblockRule(id = 1, host = "example.com", ruleType = AdblockRule.TYPE_CSS, pattern = "#sticky-promo"),
            AdblockRule(id = 2, host = AdblockRule.HOST_ALL, ruleType = AdblockRule.TYPE_CSS, pattern = ".cookie-wall"),
            AdblockRule(id = 3, host = "other.com", ruleType = AdblockRule.TYPE_CSS, pattern = "#other-only"),
            AdblockRule(id = 4, host = "example.com", ruleType = AdblockRule.TYPE_CSS, pattern = "#disabled-rule", enabled = false)
        )

        val css = AdblockEngine.buildCosmeticCss(
            pageHost = "sub.example.com",
            customRules = rules,
            adblockEnabled = true,
            cosmeticEnabled = true,
            aggressive = false,
            pausedHosts = emptySet()
        )
        assertNotNull(css)
        assertTrue(css!!.contains("#sticky-promo"))
        assertTrue(css.contains(".cookie-wall"))
        assertFalse(css.contains("#other-only"))
        assertFalse(css.contains("#disabled-rule"))

        assertNull(
            AdblockEngine.buildCosmeticCss(
                pageHost = "sub.example.com",
                customRules = rules,
                adblockEnabled = true,
                cosmeticEnabled = true,
                aggressive = false,
                pausedHosts = setOf("sub.example.com")
            )
        )
    }

    @Test
    fun parseFilterLines_supportsAbpCosmeticAbpDomainAndHostsFormat() {
        val raw = """
            ! comment line
            # another comment
            example.com#@#.ignored-exception
            example.com##+js(abort-on-property-read)
            @@||trusted.com^
            ||example.com/ads/banner.js^
            
            example.com##div.promo-box
            ##.global-annoyance
            ||ads.tracker.org^
            0.0.0.0 metrics.badhost.net
        """.trimIndent()

        val parsed = AdblockEngine.parseFilterLines(raw, sourceId = 7L)
        assertEquals(6, parsed.size)
        assertEquals(listOf(AdblockRule.HOST_ALL, AdblockRule.TYPE_ALLOW, "||trusted.com^", 7L), listOf(parsed[0].host, parsed[0].ruleType, parsed[0].pattern, parsed[0].sourceId))
        assertEquals(listOf(AdblockRule.HOST_ALL, AdblockRule.TYPE_URL, "||example.com/ads/banner.js", 7L), listOf(parsed[1].host, parsed[1].ruleType, parsed[1].pattern, parsed[1].sourceId))
        assertEquals(listOf("example.com", AdblockRule.TYPE_CSS, "div.promo-box", 7L), listOf(parsed[2].host, parsed[2].ruleType, parsed[2].pattern, parsed[2].sourceId))
        assertEquals(listOf(AdblockRule.HOST_ALL, AdblockRule.TYPE_CSS, ".global-annoyance", 7L), listOf(parsed[3].host, parsed[3].ruleType, parsed[3].pattern, parsed[3].sourceId))
        assertEquals(listOf(AdblockRule.HOST_ALL, AdblockRule.TYPE_DOMAIN, "ads.tracker.org", 7L), listOf(parsed[4].host, parsed[4].ruleType, parsed[4].pattern, parsed[4].sourceId))
        assertEquals(listOf(AdblockRule.HOST_ALL, AdblockRule.TYPE_DOMAIN, "metrics.badhost.net", 7L), listOf(parsed[5].host, parsed[5].ruleType, parsed[5].pattern, parsed[5].sourceId))
    }

    @Test
    fun userscripts_matchHostPatternsAndSkipDisabled() {
        assertTrue(AdblockEngine.matchesHostPattern("sub.example.com", "*"))
        assertTrue(AdblockEngine.matchesHostPattern("sub.example.com", "*.example.com"))
        assertTrue(AdblockEngine.matchesHostPattern("example.com", "foo.org, example.com"))
        assertFalse(AdblockEngine.matchesHostPattern("other.com", "example.com"))

        val scripts = listOf(
            BrowserScript(id = 1, name = "Global", hostPattern = "*", code = "console.log('a');", enabled = true),
            BrowserScript(id = 2, name = "Site", hostPattern = "example.com", code = "console.log('b');", enabled = true),
            BrowserScript(id = 3, name = "Disabled", hostPattern = "*", code = "console.log('c');", enabled = false)
        )
        val payload = AdblockEngine.buildUserscriptsPayload("app.example.com", scripts)
        assertNotNull(payload)
        assertTrue(payload!!.contains("console.log('a');"))
        assertTrue(payload.contains("console.log('b');"))
        assertFalse(payload.contains("console.log('c');"))
    }

    @Test
    fun buildDarkModeScript_supportsZeroFlickerSmartHighContrastInvertAndCleanup() {
        val smartScript = AdblockEngine.buildDarkModeScript(enable = true, style = "SMART", skipNativeDark = true)
        assertTrue(smartScript.contains("dataset.dmKey === key"))
        assertTrue(smartScript.contains("color-scheme: dark !important;"))
        assertFalse(smartScript.contains("MutationObserver"))

        val oledScript = AdblockEngine.buildDarkModeScript(enable = true, style = "HIGH_CONTRAST", brightness = 90, contrast = 110)
        assertTrue(oledScript.contains("brightness(0.9)"))
        assertTrue(oledScript.contains("contrast("))
        assertTrue(oledScript.contains("invert(1)"))

        val invertScript = AdblockEngine.buildDarkModeScript(enable = true, style = "INVERT")
        assertTrue(invertScript.contains("picture img, picture source, video *"))

        val disabledScript = AdblockEngine.buildDarkModeScript(enable = false)
        assertTrue(disabledScript.contains("clearDmDark()"))
    }

    @Test
    fun youtubeAdblock_blocksAdEndpointsCosmeticsAndPrunesPlayerAds() {
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "m.youtube.com",
                requestUrl = "https://m.youtube.com/youtubei/v1/player/ad_break?key=123",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "youtube.com",
                requestUrl = "https://rr1---sn.googlevideo.com/videoplayback?ctier=L&mime=video/mp4",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        assertFalse(
            AdblockEngine.shouldBlockRequest(
                pageHost = "m.youtube.com",
                requestUrl = "https://rr1---sn.googlevideo.com/videoplayback?mime=video/mp4&itag=18",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        val ytCss = AdblockEngine.buildCosmeticCss(
            pageHost = "m.youtube.com",
            customRules = emptyList(),
            adblockEnabled = true,
            cosmeticEnabled = true,
            aggressive = false,
            pausedHosts = emptySet()
        )
        assertNotNull(ytCss)
        assertTrue(ytCss!!.contains("ytd-ad-slot-renderer"))
        assertTrue(ytCss.contains("ytm-ad-slot-renderer"))
        assertTrue(ytCss.contains("ytm-reel-ad-slot-renderer"))
        assertTrue(ytCss.contains("ytm-promoted-sparkles-web-renderer"))
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "example.com",
                requestUrl = "https://cdn.adsterra.com/banner.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )

        val script = AdblockEngine.buildYouTubeAdblockScript(true)
        assertTrue(script.contains("adPlacements"))
        assertTrue(script.contains("playerAds"))
        assertTrue(script.contains("onYouTubePlayerJson"))
        assertTrue(script.contains(".ytp-ad-skip-button"))
        assertTrue(AdblockEngine.YOUTUBE_DOC_START_ADBLOCK_JS.contains("Object.defineProperty"))
        assertTrue(AdblockEngine.YOUTUBE_DOC_START_ADBLOCK_JS.contains("ytInitialData"))
        assertTrue(AdblockEngine.buildYouTubeAdblockScript(false).contains("__dmYtActive=false"))
    }

    @Test
    fun elementPickerAndSiteProtections_generateExpectedScriptsAndHostOverrides() {
        val pickerJs = AdblockEngine.buildElementPickerStartJs(0xFF3B82F6.toInt())
        assertTrue(pickerJs.contains("[59, 130, 246]"))
        assertTrue(pickerJs.contains("__dmPickerOverlay"))
        assertTrue(pickerJs.contains("clearSelection()"))
        assertTrue(pickerJs.contains("__dmPickerSetDepth"))

        val timerOn = AdblockEngine.buildTimerSkipperScript(true)
        assertTrue(timerOn.contains("__dmTimerSkipActive = true"))
        assertTrue(AdblockEngine.buildTimerSkipperScript(false).contains("__dmTimerSkipActive=false"))

        val hijackOn = AdblockEngine.buildClickHijackScript(true)
        assertTrue(hijackOn.contains("__dmHijackActive = true"))
        assertTrue(hijackOn.contains("HTMLAnchorElement.prototype.click"))
        assertTrue(AdblockEngine.buildClickHijackScript(false).contains("__dmHijackActive=false"))

        val settings = AppSettings(
            browserAllowPopupWindows = true,
            browserForceDarkMode = true,
            browserDarkModeExcludedHosts = setOf("github.com"),
            sitePopupBlockedHosts = setOf("popups.bad"),
            sitePopupAllowedHosts = setOf("safe.good"),
            timerSkipperHosts = setOf("slow.dl"),
            clickHijackBlockedHosts = setOf("ads.site"),
            lastNumPieces = 99
        ).normalized()
        assertEquals(16, settings.lastNumPieces)
        assertEquals(64, settings.copy(maxThreads = 64, lastNumPieces = 99).normalized().lastNumPieces)
        assertEquals(128, settings.copy(maxThreads = 128, lastNumPieces = 999).normalized().lastNumPieces)
        assertTrue(settings.isPopupBlockedForHost("www.popups.bad"))
        assertFalse(settings.isPopupBlockedForHost("safe.good"))
        assertTrue(settings.isTimerSkipperEnabledForHost("www.slow.dl"))
        assertTrue(settings.isClickHijackBlockedForHost("www.ads.site"))
        assertFalse(settings.isDarkModeEnabledForHost("www.github.com"))
        assertTrue(settings.isDarkModeEnabledForHost("example.com"))
    }

    @Test
    fun desktopSpoofAndHardenedTimerSkipper_preserveNetworkWatchdogsAndRespectDefaults() {
        val spoofOn = AdblockEngine.buildDesktopSpoofScript(true)
        assertTrue(spoofOn.contains("__dmDesktopSpoofActive = true"))
        assertTrue(spoofOn.contains("'Linux x86_64'"))
        assertTrue(spoofOn.contains("'userAgentData'"))
        assertTrue(AdblockEngine.buildDesktopSpoofScript(false).contains("__dmDesktopSpoofActive=false"))

        val timerOn = AdblockEngine.buildTimerSkipperScript(true)
        assertTrue(timerOn.contains("shouldAccelerateTimer(fn,"))
        assertTrue(timerOn.contains("abort|timeout"))
        assertTrue(timerOn.contains("xhr|fetch|network|offline"))
        assertTrue(timerOn.contains("heartbeat"))

        val persistedDefaults = AppSettings(
            browserDefaultTimerSkipper = true,
            browserDefaultClickHijack = true,
            browserSpoofDesktopUa = true,
            timerSkipperDisabledHosts = setOf("trusted.org"),
            clickHijackAllowedHosts = setOf("safe.org")
        ).normalized()
        assertTrue(persistedDefaults.isTimerSkipperEnabledForHost("any.example.com"))
        assertFalse(persistedDefaults.isTimerSkipperEnabledForHost("www.trusted.org"))
        assertTrue(persistedDefaults.isClickHijackBlockedForHost("any.example.com"))
        assertFalse(persistedDefaults.isClickHijackBlockedForHost("www.safe.org"))
        assertTrue(persistedDefaults.browserSpoofDesktopUa)
    }

    @Test
    fun mediaSnifferAndTouchScrollGate_buildExpectedScripts() {
        val gateJs = AdblockEngine.buildTouchScrollGateJs(120f, 340f)
        assertTrue(gateJs.contains("elementFromPoint"))
        assertTrue(gateJs.contains("playlist"))
        assertTrue(gateJs.contains("engagement-panel"))
        assertTrue(gateJs.contains("overscrollBehaviorY"))

        val sniffer = AdblockEngine.INSTALL_MEDIA_SNIFFER_JS
        assertTrue(sniffer.contains("onYouTubePlayerJson"))
        assertTrue(sniffer.contains("onExtractedMedia"))
        assertTrue(sniffer.contains("onEmbedUrls"))
        assertTrue(sniffer.contains("onDrmDetected"))
        assertTrue(sniffer.contains("PerformanceObserver"))
        assertTrue(sniffer.contains("shadowRoot"))

        val stopJs = AdblockEngine.buildStopVideoJs(1, "https://cdn.example.com/v'1.mp4")
        assertTrue(stopJs.contains("i === 1"))
        assertTrue(stopJs.contains("v\\'1.mp4"))
        assertTrue(stopJs.contains("v.removeAttribute('src')"))
        assertTrue(stopJs.contains("src.indexOf('blob:') === 0"))
        assertTrue(sniffer.contains("bytestart"))
        assertTrue(sniffer.contains("scheduleTapRescans"))
    }

    @Test
    fun smartProtections_preserveHttpRedirectsPlayerOverlaysAndFirstPartyMeta() {
        val timerJs = AdblockEngine.buildTimerSkipperScript(true)
        assertTrue(timerJs.contains("skipBlockRe"))
        assertTrue(timerJs.contains("countdownRe"))
        assertTrue(timerJs.contains("overlay"))

        val hijackJs = AdblockEngine.buildClickHijackScript(true)
        assertTrue(hijackJs.contains("querySelector('video')"))

        // HTTP server redirects and same base-domain navigation should not be canceled.
        assertFalse(
            AdblockEngine.shouldBlockNavigationRedirect(
                currentPageHost = "www.example.com",
                targetUrl = "https://other.example.org/landing",
                isMainFrame = true,
                hasGesture = false,
                isRedirect = true,
                clickHijackBlocked = true,
                adblockEnabled = true,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        assertFalse(
            AdblockEngine.shouldBlockNavigationRedirect(
                currentPageHost = "www.instagram.com",
                targetUrl = "https://l.instagram.com/reel/abc",
                isMainFrame = true,
                hasGesture = false,
                isRedirect = false,
                clickHijackBlocked = true,
                adblockEnabled = true,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        // Ungestured non-redirect script navigation to an external host IS blocked.
        assertTrue(
            AdblockEngine.shouldBlockNavigationRedirect(
                currentPageHost = "stream.example.com",
                targetUrl = "https://sketchy-external.example.net/offer",
                isMainFrame = true,
                hasGesture = false,
                isRedirect = false,
                clickHijackBlocked = true,
                adblockEnabled = true,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )

        // Allow connect.facebook.net inside Instagram/Facebook while blocking it on third-party sites.
        assertFalse(
            AdblockEngine.shouldBlockRequest(
                pageHost = "www.instagram.com",
                requestUrl = "https://connect.facebook.net/en_US/sdk.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
        assertTrue(
            AdblockEngine.shouldBlockRequest(
                pageHost = "news.example.com",
                requestUrl = "https://connect.facebook.net/en_US/fbevents.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                customDomainRules = emptySet()
            )
        )
    }

    @Test
    fun docStartTimerFastHostCosmeticIndexAndPerSiteShieldsWorkCleanly() {
        assertEquals("sub.example.com", AdblockEngine.extractHost("https://user@www.sub.example.com:8443/path?a=1#frag"))
        assertEquals("example.com", AdblockEngine.extractHost("http://www.example.com"))
        assertEquals("", AdblockEngine.extractHost("about:blank"))

        // Doc-start scripts must avoid synchronous @JavascriptInterface IPC stalls on startup.
        assertFalse(AdblockEngine.TIMER_SKIPPER_DOC_START_JS.contains("DownloadManBridge.isTimerSkipEnabled"))
        assertFalse(AdblockEngine.ADBLOCK_DOC_START_JS.contains("DownloadManBridge.isAdblockActive"))
        assertTrue(AdblockEngine.TIMER_SKIPPER_DOC_START_JS.contains("window.__dmTimerSkipActive = false"))
        assertTrue(AdblockEngine.YOUTUBE_DOC_START_ADBLOCK_JS.contains("setInterval(skipActiveAd, 1000)"))
        assertTrue(AdblockEngine.YOUTUBE_DOC_START_ADBLOCK_JS.contains("if (!document.querySelector('video')) return;"))
        assertTrue(AdblockEngine.TIMER_SKIPPER_DOC_START_JS.contains("classlist|visibility|transition"))

        val rules = listOf(
            com.chandyou.downloadman.core.model.AdblockRule(host = "*", ruleType = com.chandyou.downloadman.core.model.AdblockRule.TYPE_CSS, pattern = ".ad-global", sourceId = 0L),
            com.chandyou.downloadman.core.model.AdblockRule(host = "example.com", ruleType = com.chandyou.downloadman.core.model.AdblockRule.TYPE_CSS, pattern = ".site-banner", sourceId = 0L)
        )
        val index = AdblockEngine.indexCosmeticRules(rules)
        assertEquals(1, AdblockEngine.countCustomCssForHost("sub.example.com", index))
        val css = AdblockEngine.buildCosmeticCssFromIndex("sub.example.com", index, true, true, false, emptySet())
        assertTrue(css!!.contains(".ad-global"))
        assertTrue(css.contains(".site-banner"))

        val perSite = AppSettings(
            adblockAggressiveHosts = setOf("agg.example.com"),
            siteDarkModeEnabledHosts = setOf("dark.example.com"),
            spoofDesktopHosts = setOf("desk.example.com")
        )
        assertTrue(perSite.isAggressiveEnabledForHost("www.agg.example.com"))
        assertFalse(perSite.isAggressiveEnabledForHost("other.example.com"))
        assertTrue(perSite.isDarkModeEnabledForHost("dark.example.com"))
        assertFalse(perSite.isDarkModeEnabledForHost("other.example.com"))
        assertTrue(perSite.isSpoofDesktopForHost("desk.example.com"))
        assertFalse(perSite.isSpoofDesktopForHost("other.example.com"))
    }

    @Test
    fun strictRefererAndReplayHeaderSanitization_workCleanly() {
        assertEquals(
            "https://sub.news.com/articles/secret?id=9",
            AdblockEngine.trimCrossOriginReferer(
                pageUrl = "https://sub.news.com/articles/secret?id=9",
                targetUrl = "https://cdn.news.com/video.mp4",
                strictEnabled = true
            )
        )
        assertEquals(
            "https://sub.news.com/",
            AdblockEngine.trimCrossOriginReferer(
                pageUrl = "https://sub.news.com/articles/secret?id=9",
                targetUrl = "https://thirdparty.tracker.net/pixel.png",
                strictEnabled = true
            )
        )
        assertTrue(AdblockEngine.buildStrictRefererScript(true).contains("strict-origin-when-cross-origin"))

        val sanitized = com.chandyou.downloadman.service.sanitizeReplayHeaders(
            capturedHeaders = mapOf(
                "Range" to "bytes=0-100",
                "Host" to "cdn.example.com",
                "X-Token" to "abc123"
            ),
            pageUrl = "https://watch.example.org/v/42",
            playUrl = "https://cdn.example.org/stream.m3u8",
            userAgent = "CustomUA/1.0",
            cookieHeader = "sid=xyz",
            strategy = com.chandyou.downloadman.service.HeaderStrategy.FULL_CAPTURED
        )
        assertFalse(sanitized.containsKey("Range"))
        assertFalse(sanitized.containsKey("Host"))
        assertEquals("abc123", sanitized["X-Token"])
        assertEquals("https://watch.example.org/v/42", sanitized["Referer"])
        assertEquals("https://watch.example.org", sanitized["Origin"])
        assertEquals("sid=xyz", sanitized["Cookie"])
        assertEquals("CustomUA/1.0", sanitized["User-Agent"])
    }

    @Test
    fun timerSkipperAndMediaSniffer_guardMediaPlayerIntervals() {
        assertTrue(AdblockEngine.TIMER_SKIPPER_DOC_START_JS.contains("if (isInterval) return countdownRe.test(s)"))
        assertTrue(AdblockEngine.TIMER_SKIPPER_DOC_START_JS.contains("readystate|networkstate|currenttime"))
        assertTrue(AdblockEngine.INSTALL_MEDIA_SNIFFER_JS.contains("requestQueuedScan"))
    }

    @Test
    fun parseAndBlock_supportsUrlPathWildcardAllowAndThirdPartyRules() {
        val raw = """
            ! comment
            ||cdn.example.com/ads/*
            ||tracker.net^${'$'}third-party
            @@||cdn.example.com/ads/allowed.js
            /banner_promo/*
        """.trimIndent()
        val parsed = AdblockEngine.parseFilterLines(raw)
        val index = AdblockEngine.indexNetworkRules(parsed)

        assertTrue(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "news.org",
                requestUrl = "https://cdn.example.com/ads/box.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                networkRules = index
            )
        )
        // Exception @@ overrides URL block rule.
        assertFalse(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "news.org",
                requestUrl = "https://cdn.example.com/ads/allowed.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                networkRules = index
            )
        )
        // $third-party blocks cross-site but allows first-party.
        assertTrue(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "other.com",
                requestUrl = "https://tracker.net/pixel",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                networkRules = index
            )
        )
        assertFalse(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "tracker.net",
                requestUrl = "https://tracker.net/app.js",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = false,
                pausedHosts = emptySet(),
                networkRules = index
            )
        )
        // Document-start JS pre-load blocker uses zero-IPC local regex (no synchronous IPC stalls).
        assertFalse(AdblockEngine.ADBLOCK_DOC_START_JS.contains("shouldBlockPreload"))
        assertTrue(AdblockEngine.ADBLOCK_DOC_START_JS.contains("adHostRe"))
        assertTrue(AdblockEngine.ADBLOCK_DOC_START_JS.contains("sendBeacon"))
        assertTrue(AdblockEngine.DEFAULT_AD_DOMAINS.contains("imasdk.googleapis.com"))
    }

    @Test
    fun streamingSafetyAndFirstPartyAdScriptlet_protectInstagramAndTeraBoxPlayback() {
        // Media sniffer must never clone/buffer chunked or missing Content-Length media streams.
        assertTrue(
            AdblockEngine.INSTALL_MEDIA_SNIFFER_JS.contains(
                "cl > 0 && cl <= 512000 && ct.indexOf('application/json') !== -1"
            )
        )
        assertTrue(AdblockEngine.INSTALL_MEDIA_SNIFFER_JS.contains("xhr.responseText.length <= 512000"))

        // First-party native ad scriptlet targets Instagram JSON/sponsored cards and TeraBox promos.
        assertTrue(AdblockEngine.FIRST_PARTY_AD_SCRIPTLET_JS.contains("pruneIgJson"))
        assertTrue(AdblockEngine.FIRST_PARTY_AD_SCRIPTLET_JS.contains("dm-tb-native-ad-style"))
        assertTrue(AdblockEngine.buildFirstPartyAdScript(true).contains("__dmNativeAdActive=true"))
        assertTrue(AdblockEngine.buildFirstPartyAdScript(false).contains("__dmNativeAdActive=false"))

        val emptyIndex = AdblockEngine.IndexedNetworkRules()
        // Instagram Reels CDN playback must never be blocked even in aggressive mode.
        assertFalse(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "www.instagram.com",
                requestUrl = "https://scontent.cdninstagram.com/o1/v/t16/f2/m82/reel_ad_segment.mp4",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = true,
                pausedHosts = emptySet(),
                networkRules = emptyIndex
            )
        )
        // TeraBox first-party streaming endpoint must never be blocked even in aggressive mode.
        assertFalse(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "www.terabox.com",
                requestUrl = "https://www.terabox.com/share/streaming?uk=123&ad_token=xyz",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = true,
                pausedHosts = emptySet(),
                networkRules = emptyIndex
            )
        )
        // Protected media paths on generic sites are shielded from aggressive URL-fragment blocking.
        assertFalse(
            AdblockEngine.shouldBlockRequestIndexed(
                pageHost = "videos.example.com",
                requestUrl = "https://cdn.example.com/streams/header_banner.m3u8",
                isMainFrame = false,
                adblockEnabled = true,
                aggressive = true,
                pausedHosts = emptySet(),
                networkRules = emptyIndex
            )
        )

        // CSS injection guard rejects braces, semicolons, @import, and url().
        assertFalse(AdblockEngine.isSafeCosmeticSelector(".ad { background: url(https://evil.com); }"))
        assertFalse(AdblockEngine.isSafeCosmeticSelector("@import url(https://evil.com/x.css)"))
        assertTrue(AdblockEngine.isSafeCosmeticSelector("div.promo-banner[data-ad]"))

        // buildStopVideoJs escapes JS line terminators so URLs cannot break out of quotes.
        val stopJs = AdblockEngine.buildStopVideoJs(0, "https://example.com/v.mp4'\nalert(1)//\u2028")
        assertFalse(stopJs.contains("'\nalert(1)"))
        assertTrue(stopJs.contains("\\n"))
        assertTrue(stopJs.contains("\\u2028"))

        // First-party ad scriptlet returns immediately on non-IG/non-TeraBox hosts.
        assertTrue(AdblockEngine.FIRST_PARTY_AD_SCRIPTLET_JS.contains("if (!isIg && !isTb) return;"))
    }

    @Test
    fun preloadBlockingCookieAppBannersAndGithubPresets_areWiredCleanly() {
        val js = AdblockEngine.ADBLOCK_DOC_START_JS
        assertTrue(js.contains("window.fetch = function"))
        assertTrue(js.contains("XMLHttpRequest.prototype.open"))
        assertTrue(js.contains("hookSrc(HTMLImageElement.prototype)"))
        assertTrue(js.contains("Element.prototype.setAttribute"))
        assertTrue(js.contains(AdblockEngine.COOKIE_STYLE_ID))
        assertTrue(js.contains(AdblockEngine.APP_BANNER_STYLE_ID))

        val emptyIndex = AdblockEngine.indexCosmeticRules(emptyList())
        val withBoth = AdblockEngine.buildCosmeticCssFromIndex(
            pageHost = "example.com",
            index = emptyIndex,
            adblockEnabled = true,
            cosmeticEnabled = true,
            aggressive = false,
            pausedHosts = emptySet(),
            blockCookiePopups = true,
            blockAppPopups = true
        )!!
        assertTrue(withBoth.contains("#onetrust-consent-sdk"))
        assertTrue(withBoth.contains(".smartbanner"))

        val withoutBoth = AdblockEngine.buildCosmeticCssFromIndex(
            pageHost = "example.com",
            index = emptyIndex,
            adblockEnabled = true,
            cosmeticEnabled = true,
            aggressive = false,
            pausedHosts = emptySet(),
            blockCookiePopups = false,
            blockAppPopups = false
        )
        assertEquals(null, withoutBoth)

        val presetUrls = AdblockListSyncer.DEFAULT_PRESETS.map { it.url }
        assertTrue(presetUrls.any { it.contains("raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances-cookies.txt") })
        assertTrue(presetUrls.any { it.contains("raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances.txt") })
        assertTrue(presetUrls.any { it.contains("raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/light.txt") })
        assertTrue(presetUrls.any { it.contains("raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/pro.txt") })
        assertTrue(presetUrls.any { it.contains("raw.githubusercontent.com/StevenBlack/hosts/master/hosts") })

        val now = 1_000_000_000L
        assertTrue(AdblockListSyncer.shouldAutoUpdate(0L, now))
        assertFalse(AdblockListSyncer.shouldAutoUpdate(now - 60_000L, now))
        assertTrue(AdblockListSyncer.shouldAutoUpdate(now - AdblockListSyncer.AUTO_UPDATE_INTERVAL_MS, now))
    }
}
