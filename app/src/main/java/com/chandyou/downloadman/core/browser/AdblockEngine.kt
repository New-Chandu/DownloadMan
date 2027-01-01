package com.chandyou.downloadman.core.browser

import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.BrowserScript
import java.net.URI
import java.util.Locale

object AdblockEngine {
    val DEFAULT_AD_DOMAINS: Set<String> = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "adnxs.com",
        "adsrvr.org",
        "adform.net",
        "advertising.com",
        "amazon-adsystem.com",
        "taboola.com",
        "outbrain.com",
        "scorecardresearch.com",
        "quantserve.com",
        "criteo.com",
        "criteo.net",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "smartadserver.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "mgid.com",
        "revcontent.com",
        "moatads.com",
        "chartbeat.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "ads.yahoo.com",
        "adcolony.com",
        "unityads.unity3d.com",
        "applovin.com",
        "vungle.com",
        "inmobi.com",
        "medianet.com",
        "media.net",
        "zedo.com",
        "bidswitch.net",
        "3lift.com",
        "sharethrough.com",
        "teads.tv",
        "spotxchange.com",
        "adroll.com",
        "clicktale.net",
        "crazyegg.com",
        "mouseflow.com",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "exelator.com",
        "rlcdn.com",
        "tapad.com",
        "googleads.g.doubleclick.net",
        "static.doubleclick.net",
        "mediavisor.doubleclick.net",
        "jnn-pa.googleapis.com",
        "ads.youtube.com",
        "2mdn.net",
        "s0.2mdn.net",
        "adtrafficquality.google",
        "fundingchoicesmessages.google.com",
        "adsafeprotected.com",
        "adsterra.com",
        "highperformanceformat.com",
        "monetag.com",
        "alwingulla.com",
        "exoclick.com",
        "realsrv.com",
        "trafficjunky.net",
        "juicyads.com",
        "hilltopads.net",
        "adcash.com",
        "admaven.com",
        "onclkds.com",
        "acscdn.com",
        "mediavine.com",
        "adthrive.com",
        "raptive.com",
        "ezoic.net",
        "ezojs.com",
        "adskeeper.com",
        "33across.com",
        "indexww.com",
        "lijit.com",
        "sovrn.com",
        "connatix.com",
        "an.yandex.ru",
        "mc.yandex.ru",
        "ads.tiktok.com",
        "analytics.tiktok.com",
        "connect.facebook.net",
        "bat.bing.com",
        "ads.twitter.com",
        "ads-twitter.com",
        "ads.linkedin.com",
        "pixel.facebook.com",
        "an.facebook.com",
        "imasdk.googleapis.com",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "tpc.googlesyndication.com",
        "pagead2.googleadservices.com",
        "syndication.realsrv.com",
        "a.realsrv.com",
        "a.exoclick.com",
        "go.oclasrv.com",
        "s.magsrv.com",
        "tsyndicate.com",
        "trafficstars.com",
        "plugrush.com",
        "popmyads.com",
        "clickadu.com",
        "rollerads.com",
        "richads.com",
        "galaksion.com",
        "kadam.net",
        "bidvertiser.com",
        "profitabledisplaynetwork.com",
        "effectivegatecpm.com",
        "highcpmgate.com",
        "creativecdn.com",
        "outbrainimg.com",
        "taboolasyndication.com",
        "histats.com",
        "adskeeper.co.uk",
        "mgid.io",
        "adsterra.net",
        "propeller-tracking.com",
        "yandexadexchange.net",
        "doubleverify.com",
        "moatpixel.com",
        "scorecardresearch.net",
        "quantcount.com",
        "clarity.ms",
        "onesignal.com",
        "pushwoosh.com",
        "izooto.com"
    )

    private val AGGRESSIVE_URL_FRAGMENTS = listOf(
        "/pagead/",
        "/pagead2",
        "/adserver",
        "/ad_banner",
        "/adbanner",
        "/banner_ads",
        "/banner_ad",
        "/ad_unit",
        "/adunit",
        "/adtag",
        "/ad-tag",
        "/popunder",
        "/popupad",
        "/interstitial",
        "/doubleclick",
        "adsense",
        "/ads/ad",
        "/ads.js",
        "/ad.js",
        "/ads.php",
        "/ad.php",
        "/pop.js",
        "/popunder.js",
        "/popup.js",
        "/vast.xml",
        "/vmap",
        "/ima3.js",
        "/gpt.js",
        "/prebid.js",
        "/show_ads",
        "/infeed_ad",
        "/native_ad",
        "/sticky_ad",
        "/outstream",
        "/midroll",
        "/preroll",
        "/postroll",
        "/pixel.gif",
        "/adsbygoogle",
        "pubads",
        "prebid"
    )

    private val YOUTUBE_AD_FRAGMENTS = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/qoe?adcontext",
        "/youtubei/v1/log_event",
        "/ptracking",
        "/get_midroll_info",
        "/youtubei/v1/player/ad_break",
        "&adformat=",
        "?adformat=",
        "&ad_type=",
        "?ad_type=",
        "&ctier=l",
        "?ctier=l",
        "&oad=",
        "?oad="
    )

    private val YOUTUBE_COSMETIC_SELECTORS = listOf(
        "ytd-ad-slot-renderer",
        "ytd-in-feed-ad-layout-renderer",
        "ytd-banner-promo-renderer",
        "ytd-statement-banner-renderer",
        "ytd-promoted-sparkles-web-renderer",
        "ytd-promoted-video-renderer",
        "ytd-display-ad-renderer",
        "ytd-companion-slot-renderer",
        "ytd-rich-item-renderer:has(ytd-ad-slot-renderer)",
        "ytd-engagement-panel-section-list-renderer[target-id=\"engagement-panel-ads\"]",
        "ytm-ad-slot-renderer",
        "ytm-reel-ad-slot-renderer",
        "ytm-in-feed-ad-layout-renderer",
        "ytm-promoted-sparkles-web-renderer",
        "ytm-promoted-sparkles-text-search-renderer",
        "ytm-promoted-video-renderer",
        "ytm-compact-promoted-video-renderer",
        "ytm-rich-item-renderer:has(ytm-ad-slot-renderer)",
        "ytm-statement-banner-renderer",
        "ytm-companion-slot-renderer",
        "ytm-player-ad-overlay-renderer",
        "ad-slot-renderer",
        "#player-ads",
        ".ytp-ad-module",
        ".ytp-ad-overlay-slot",
        ".ytp-ad-overlay-container",
        ".ytp-ad-player-overlay"
    )

    private val DEFAULT_COSMETIC_SELECTORS = listOf(
        "ins.adsbygoogle",
        "[id^=\"google_ads_iframe\"]",
        "[id^=\"div-gpt-ad\"]",
        "[id^=\"div-ad-\"]",
        "[id^=\"ad_slot\"]",
        "[id^=\"ad-slot\"]",
        "[id^=\"gpt_unit\"]",
        "[aria-label=\"Advertisement\"]",
        "[aria-label=\"Sponsored\"]",
        "iframe[src*=\"doubleclick\"]",
        "iframe[src*=\"googlesyndication\"]",
        "iframe[src*=\"adnxs\"]",
        "iframe[src*=\"exoclick\"]",
        "iframe[src*=\"realsrv\"]",
        "iframe[src*=\"popads\"]",
        "iframe[id^=\"google_ads\"]",
        ".adsbygoogle",
        ".ad-banner",
        ".ad-container",
        ".ad-wrapper",
        ".ad-unit",
        ".ad-box",
        ".ad-space",
        ".ad-zone",
        ".ads-wrapper",
        ".sponsored-content",
        ".sponsored-post",
        ".native-ad",
        ".taboola-widget",
        ".OUTBRAIN",
        ".mgbox",
        ".mgline",
        "[data-ad-slot]"
    )

    val COOKIE_CONSENT_SELECTORS: List<String> = listOf(
        "#onetrust-consent-sdk",
        "#onetrust-banner-sdk",
        ".onetrust-pc-dark-filter",
        "#CybotCookiebotDialog",
        "#CybotCookiebotDialogBodyUnderlay",
        ".qc-cmp2-container",
        ".qc-cmp2-ui",
        "#didomi-host",
        ".didomi-popup-backdrop",
        "#truste-consent-track",
        "#consent_blackbar",
        ".truste_overlay",
        ".truste_box_overlay",
        ".cky-consent-container",
        ".cky-modal",
        ".cc-window",
        ".cc-banner",
        ".cc-revoke",
        "#cookie-law-info-bar",
        "#cookie-notice",
        "#cookie-banner",
        ".cookie-banner",
        ".cookie-consent",
        ".cookie-consent-banner",
        ".cookie-popup",
        ".cookie-overlay",
        ".cookie-modal",
        ".gdpr-banner",
        ".gdpr-popup",
        "#sp_message_container_",
        "[id^=\"sp_message_container_\"]",
        "[id*=\"cookie-consent\"]",
        "[class*=\"cookie-consent\"]",
        "[aria-label*=\"cookie consent\" i]",
        "[aria-label*=\"cookie notice\" i]",
        "div[data-testid=\"cookie-policy-dialog\"]"
    )

    val MOBILE_APP_POPUP_SELECTORS: List<String> = listOf(
        ".smartbanner",
        ".smart-banner",
        "#smartbanner",
        ".smart-app-banner",
        "#smart-app-banner",
        ".app-banner",
        ".app-install-banner",
        ".open-in-app",
        ".open-in-app-banner",
        ".get-app-banner",
        ".download-app-banner",
        ".mobile-app-banner",
        "[data-testid=\"app-banner\"]",
        "[data-testid=\"open-in-app\"]",
        "[data-testid=\"get-app-button\"]",
        "shreddit-async-loader[bundlename=\"xpromo\"]",
        ".XPromoPopup",
        ".XPromoPill",
        "#branch-banner-iframe",
        ".branch-banner-is-active",
        "a[href^=\"intent://\"]",
        ".mweb-app-upsell",
        ".app-upsell-banner",
        "[aria-label*=\"open in app\" i]",
        "[aria-label*=\"download the app\" i]",
        "[aria-label*=\"get the app\" i]"
    )

    const val COOKIE_STYLE_ID = "dm-early-cookies"
    const val APP_BANNER_STYLE_ID = "dm-early-app-banners"

    fun isYouTubeHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.ROOT).removePrefix("www.")
        return h == "youtube.com" || h.endsWith(".youtube.com") || h == "youtu.be" || h == "youtube-nocookie.com"
    }

    fun extractHost(url: String): String {
        if (url.isBlank()) return ""
        val trimmed = url.trim()
        val schemeIdx = trimmed.indexOf("://")
        val start = if (schemeIdx >= 0) schemeIdx + 3 else return ""
        val end = trimmed.length
        var slashOrQuery = end
        var atIdx = -1
        for (i in start until end) {
            val c = trimmed[i]
            if (c == '/' || c == '?' || c == '#') {
                slashOrQuery = i
                break
            }
            if (c == '@') atIdx = i
        }
        val hostStart = if (atIdx in start until slashOrQuery) atIdx + 1 else start
        var authorityEnd = slashOrQuery
        if (hostStart < slashOrQuery && trimmed[hostStart] != '[') {
            val colon = trimmed.indexOf(':', hostStart)
            if (colon in (hostStart + 1) until slashOrQuery) authorityEnd = colon
        }
        if (hostStart >= authorityEnd) return ""
        return trimmed.substring(hostStart, authorityEnd).lowercase(Locale.ROOT).removePrefix("www.")
    }

    fun isSitePaused(pageHost: String, pausedHosts: Set<String>): Boolean {
        if (pageHost.isBlank() || pausedHosts.isEmpty()) return false
        val normalized = pageHost.lowercase(Locale.ROOT).removePrefix("www.")
        return normalized in pausedHosts
    }

    private fun isTeraBoxHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).removePrefix("www.")
        return h == "terabox.com" || h.endsWith(".terabox.com") ||
            h == "teraboxapp.com" || h.endsWith(".teraboxapp.com") ||
            h == "1024tera.com" || h.endsWith(".1024tera.com") ||
            h == "teraboxlink.com" || h.endsWith(".teraboxlink.com") ||
            h == "nephobox.com" || h.endsWith(".nephobox.com") ||
            h == "freeterabox.com" || h.endsWith(".freeterabox.com") ||
            h == "momerybox.com" || h.endsWith(".momerybox.com")
    }

    private fun isProtectedMediaUrl(lowerUrl: String): Boolean {
        val path = lowerUrl.substringBefore('?').substringBefore('#')
        return path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".webm") ||
            path.endsWith(".m3u8") || path.endsWith(".mpd") || path.endsWith(".ts") ||
            path.endsWith(".m4s") || path.endsWith(".aac") || path.endsWith(".mp3") ||
            "/api/streaming" in path || "/share/streaming" in path || "/dlink" in path ||
            "videoplayback" in path
    }

    private fun isMetaAppHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).removePrefix("www.")
        return h == "instagram.com" || h.endsWith(".instagram.com") ||
            h == "facebook.com" || h.endsWith(".facebook.com") ||
            h == "fb.com" || h.endsWith(".fb.com") ||
            h == "threads.net" || h.endsWith(".threads.net") ||
            h == "messenger.com" || h.endsWith(".messenger.com")
    }

    fun baseDomainHost(host: String): String {
        val parts = host.trim().lowercase(Locale.ROOT).removePrefix("www.").split('.').filter { it.isNotEmpty() }
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else parts.joinToString(".")
    }

    fun shouldBlockNavigationRedirect(
        currentPageHost: String,
        targetUrl: String,
        isMainFrame: Boolean,
        hasGesture: Boolean,
        isRedirect: Boolean,
        clickHijackBlocked: Boolean,
        adblockEnabled: Boolean,
        pausedHosts: Set<String>,
        customDomainRules: Set<String>
    ): Boolean {
        if (!clickHijackBlocked) return false
        val adBlocked = shouldBlockRequest(
            pageHost = currentPageHost,
            requestUrl = targetUrl,
            isMainFrame = false,
            adblockEnabled = adblockEnabled,
            aggressive = true,
            pausedHosts = pausedHosts,
            customDomainRules = customDomainRules
        )
        if (adBlocked) return true
        if (!isMainFrame || isRedirect || hasGesture) return false
        val srcHost = currentPageHost.trim().lowercase(Locale.ROOT).removePrefix("www.")
        val dstHost = extractHost(targetUrl)
        if (srcHost.isEmpty() || dstHost.isEmpty() || srcHost == dstHost) return false
        if (baseDomainHost(srcHost) == baseDomainHost(dstHost)) return false
        return true
    }

    data class ParsedUrlRule(
        val domainPrefix: String,
        val pathFragment: String,
        val thirdPartyOnly: Boolean = false
    ) {
        private val wildcardParts: Array<String>? = if ('*' in pathFragment) {
            pathFragment.split('*').filter { it.isNotEmpty() }.toTypedArray()
        } else {
            null
        }

        fun matches(reqHost: String, lowerUrl: String, isThirdParty: Boolean): Boolean {
            if (thirdPartyOnly && !isThirdParty) return false
            if (domainPrefix.isNotEmpty() && reqHost != domainPrefix && !reqHost.endsWith(".$domainPrefix")) {
                return false
            }
            if (pathFragment.isEmpty()) return domainPrefix.isNotEmpty()
            val parts = wildcardParts
            return if (parts != null) {
                var idx = 0
                for (part in parts) {
                    val found = lowerUrl.indexOf(part, idx)
                    if (found < 0) return false
                    idx = found + part.length
                }
                true
            } else {
                pathFragment in lowerUrl
            }
        }
    }

    data class IndexedNetworkRules(
        val domainRules: Set<String> = emptySet(),
        val urlRules: List<ParsedUrlRule> = emptyList(),
        val allowRules: List<ParsedUrlRule> = emptyList(),
        val urlRulesByDomain: Map<String, List<ParsedUrlRule>> = emptyMap(),
        val globalUrlRules: List<ParsedUrlRule> = emptyList(),
        val allowRulesByDomain: Map<String, List<ParsedUrlRule>> = emptyMap(),
        val globalAllowRules: List<ParsedUrlRule> = emptyList()
    ) {
        fun matchesAnyAllow(reqHost: String, lowerUrl: String, isThirdParty: Boolean): Boolean {
            if (globalAllowRules.any { it.matches(reqHost, lowerUrl, isThirdParty) }) return true
            if (allowRulesByDomain.isEmpty()) {
                return allowRules.any { it.matches(reqHost, lowerUrl, isThirdParty) }
            }
            return matchesHostBuckets(reqHost, lowerUrl, isThirdParty, allowRulesByDomain)
        }

        fun matchesAnyUrlBlock(reqHost: String, lowerUrl: String, isThirdParty: Boolean): Boolean {
            if (globalUrlRules.any { it.matches(reqHost, lowerUrl, isThirdParty) }) return true
            if (urlRulesByDomain.isEmpty()) {
                return urlRules.any { it.matches(reqHost, lowerUrl, isThirdParty) }
            }
            return matchesHostBuckets(reqHost, lowerUrl, isThirdParty, urlRulesByDomain)
        }

        private fun matchesHostBuckets(
            reqHost: String,
            lowerUrl: String,
            isThirdParty: Boolean,
            buckets: Map<String, List<ParsedUrlRule>>
        ): Boolean {
            var current = reqHost
            while (current.isNotEmpty()) {
                val list = buckets[current]
                if (list != null && list.any { it.matches(reqHost, lowerUrl, isThirdParty) }) {
                    return true
                }
                val dot = current.indexOf('.')
                if (dot < 0 || dot >= current.length - 1) break
                current = current.substring(dot + 1)
            }
            return false
        }
    }

    fun indexNetworkRules(rules: List<AdblockRule>): IndexedNetworkRules {
        val domains = HashSet<String>()
        val urlRules = ArrayList<ParsedUrlRule>()
        val allowRules = ArrayList<ParsedUrlRule>()
        val urlByDomain = HashMap<String, MutableList<ParsedUrlRule>>()
        val globalUrl = ArrayList<ParsedUrlRule>()
        val allowByDomain = HashMap<String, MutableList<ParsedUrlRule>>()
        val globalAllow = ArrayList<ParsedUrlRule>()
        rules.forEach { rule ->
            if (!rule.enabled) return@forEach
            val pat = rule.pattern.trim().lowercase(Locale.ROOT)
            if (pat.isEmpty()) return@forEach
            when (rule.ruleType) {
                AdblockRule.TYPE_DOMAIN -> domains.add(pat.removePrefix("www."))
                AdblockRule.TYPE_URL -> parseStoredUrlRule(pat)?.let { parsed ->
                    urlRules.add(parsed)
                    if (parsed.domainPrefix.isNotEmpty()) {
                        urlByDomain.getOrPut(parsed.domainPrefix) { ArrayList() }.add(parsed)
                    } else {
                        globalUrl.add(parsed)
                    }
                }
                AdblockRule.TYPE_ALLOW -> parseStoredUrlRule(pat)?.let { parsed ->
                    allowRules.add(parsed)
                    if (parsed.domainPrefix.isNotEmpty()) {
                        allowByDomain.getOrPut(parsed.domainPrefix) { ArrayList() }.add(parsed)
                    } else {
                        globalAllow.add(parsed)
                    }
                }
            }
        }
        return IndexedNetworkRules(
            domainRules = domains,
            urlRules = urlRules,
            allowRules = allowRules,
            urlRulesByDomain = urlByDomain,
            globalUrlRules = globalUrl,
            allowRulesByDomain = allowByDomain,
            globalAllowRules = globalAllow
        )
    }

    private fun parseStoredUrlRule(raw: String): ParsedUrlRule? {
        val thirdPartyOnly = raw.endsWith("|3p")
        val body = if (thirdPartyOnly) raw.removeSuffix("|3p") else raw
        val clean = body.trim()
        if (clean.isEmpty()) return null
        val sep = clean.indexOf('/')
        return if (clean.startsWith("||")) {
            val without = clean.removePrefix("||")
            val slashIdx = without.indexOf('/')
            if (slashIdx > 0) {
                ParsedUrlRule(
                    domainPrefix = without.substring(0, slashIdx).removePrefix("www."),
                    pathFragment = without.substring(slashIdx),
                    thirdPartyOnly = thirdPartyOnly
                )
            } else {
                ParsedUrlRule(
                    domainPrefix = without.substringBefore('^').removePrefix("www."),
                    pathFragment = "",
                    thirdPartyOnly = thirdPartyOnly
                )
            }
        } else if (sep > 0 && !clean.startsWith("/") && !clean.startsWith("*")) {
            ParsedUrlRule(
                domainPrefix = clean.substring(0, sep).removePrefix("www."),
                pathFragment = clean.substring(sep),
                thirdPartyOnly = thirdPartyOnly
            )
        } else {
            ParsedUrlRule(
                domainPrefix = "",
                pathFragment = clean,
                thirdPartyOnly = thirdPartyOnly
            )
        }
    }

    fun shouldBlockRequestIndexed(
        pageHost: String,
        requestUrl: String,
        isMainFrame: Boolean,
        adblockEnabled: Boolean,
        aggressive: Boolean,
        pausedHosts: Set<String>,
        networkRules: IndexedNetworkRules
    ): Boolean {
        if (!adblockEnabled || isMainFrame) return false
        if (isSitePaused(pageHost, pausedHosts)) return false
        val lowerUrl = requestUrl.lowercase(Locale.ROOT)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false

        val normalizedPage = pageHost.lowercase(Locale.ROOT).removePrefix("www.")
        val reqHost = extractHost(lowerUrl)
        val isThirdParty = normalizedPage.isNotEmpty() &&
            reqHost.isNotEmpty() &&
            baseDomainHost(normalizedPage) != baseDomainHost(reqHost)

        // Allow-list exceptions (@@) always win so critical site assets keep working.
        if (networkRules.allowRules.isNotEmpty() &&
            networkRules.matchesAnyAllow(reqHost, lowerUrl, isThirdParty)
        ) {
            return false
        }

        val allowMetaFirstParty = isMetaAppHost(normalizedPage) &&
            (reqHost == "connect.facebook.net" || reqHost.endsWith(".facebook.net") ||
                reqHost == "pixel.facebook.com" || reqHost.endsWith(".instagram.com") ||
                reqHost == "instagram.com" || reqHost.endsWith(".cdninstagram.com") ||
                reqHost.endsWith(".fbcdn.net"))
        if (!allowMetaFirstParty &&
            reqHost.isNotEmpty() &&
            (matchesHostSet(reqHost, DEFAULT_AD_DOMAINS) || matchesHostSet(reqHost, networkRules.domainRules))
        ) {
            return true
        }
        val isYouTubeReq = isYouTubeHost(reqHost) || isYouTubeHost(normalizedPage) ||
            reqHost == "googlevideo.com" || reqHost.endsWith(".googlevideo.com")
        if (isYouTubeReq && YOUTUBE_AD_FRAGMENTS.any { it in lowerUrl }) {
            return true
        }
        if (networkRules.urlRules.isNotEmpty() &&
            networkRules.matchesAnyUrlBlock(reqHost, lowerUrl, isThirdParty)
        ) {
            return true
        }
        val isProtectedMedia = isProtectedMediaUrl(lowerUrl) ||
            (isMetaAppHost(normalizedPage) && !isThirdParty) ||
            (isTeraBoxHost(normalizedPage) && !isThirdParty)
        if (aggressive && !isProtectedMedia) {
            if (AGGRESSIVE_URL_FRAGMENTS.any { it in lowerUrl }) return true
        }
        return false
    }

    fun shouldBlockRequest(
        pageHost: String,
        requestUrl: String,
        isMainFrame: Boolean,
        adblockEnabled: Boolean,
        aggressive: Boolean,
        pausedHosts: Set<String>,
        customDomainRules: Set<String>
    ): Boolean = shouldBlockRequestIndexed(
        pageHost = pageHost,
        requestUrl = requestUrl,
        isMainFrame = isMainFrame,
        adblockEnabled = adblockEnabled,
        aggressive = aggressive,
        pausedHosts = pausedHosts,
        networkRules = IndexedNetworkRules(domainRules = customDomainRules)
    )

    private fun matchesHostSet(host: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        var current = host
        while (current.isNotEmpty()) {
            if (current in domainSet) return true
            val dot = current.indexOf('.')
            if (dot < 0 || dot >= current.length - 1) break
            current = current.substring(dot + 1)
        }
        return false
    }

    data class IndexedCosmeticRules(
        val globalSelectors: List<String>,
        val byHostSelectors: Map<String, List<String>>,
        val customCssRuleCountsByHost: Map<String, Int>
    )

    fun indexCosmeticRules(rules: List<AdblockRule>): IndexedCosmeticRules {
        val global = LinkedHashSet<String>()
        val byHost = HashMap<String, LinkedHashSet<String>>()
        val counts = HashMap<String, Int>()
        rules.forEach { rule ->
            if (!rule.enabled || rule.ruleType != AdblockRule.TYPE_CSS) return@forEach
            val ruleHost = rule.host.lowercase(Locale.ROOT).removePrefix("www.")
            val pattern = rule.pattern.trim()
            if (pattern.isEmpty()) return@forEach
            if (ruleHost == AdblockRule.HOST_ALL) {
                global.add(pattern)
            } else {
                byHost.getOrPut(ruleHost) { LinkedHashSet() }.add(pattern)
            }
            if (rule.sourceId == 0L && ruleHost != AdblockRule.HOST_ALL) {
                counts[ruleHost] = (counts[ruleHost] ?: 0) + 1
            }
        }
        return IndexedCosmeticRules(
            globalSelectors = global.toList(),
            byHostSelectors = byHost.mapValues { it.value.toList() },
            customCssRuleCountsByHost = counts
        )
    }

    fun countCustomCssForHost(pageHost: String, index: IndexedCosmeticRules): Int {
        if (pageHost.isBlank() || index.customCssRuleCountsByHost.isEmpty()) return 0
        var total = 0
        var current = pageHost.lowercase(Locale.ROOT).removePrefix("www.")
        while (current.isNotEmpty()) {
            total += index.customCssRuleCountsByHost[current] ?: 0
            val dot = current.indexOf('.')
            if (dot < 0 || dot >= current.length - 1) break
            current = current.substring(dot + 1)
        }
        return total
    }

    fun buildCosmeticCssFromIndex(
        pageHost: String,
        index: IndexedCosmeticRules,
        adblockEnabled: Boolean,
        cosmeticEnabled: Boolean,
        aggressive: Boolean,
        pausedHosts: Set<String>,
        blockCookiePopups: Boolean = true,
        blockAppPopups: Boolean = true
    ): String? {
        if (!adblockEnabled || !cosmeticEnabled) return null
        if (isSitePaused(pageHost, pausedHosts)) return null

        val normalizedHost = pageHost.lowercase(Locale.ROOT).removePrefix("www.")
        val selectors = LinkedHashSet<String>()
        if (aggressive) {
            selectors.addAll(DEFAULT_COSMETIC_SELECTORS)
        }
        if (blockCookiePopups) {
            selectors.addAll(COOKIE_CONSENT_SELECTORS)
        }
        if (blockAppPopups) {
            selectors.addAll(MOBILE_APP_POPUP_SELECTORS)
        }
        if (isYouTubeHost(normalizedHost)) {
            selectors.addAll(YOUTUBE_COSMETIC_SELECTORS)
        }
        selectors.addAll(index.globalSelectors)
        var current = normalizedHost
        while (current.isNotEmpty()) {
            index.byHostSelectors[current]?.let { selectors.addAll(it) }
            val dot = current.indexOf('.')
            if (dot < 0 || dot >= current.length - 1) break
            current = current.substring(dot + 1)
        }
        if (selectors.isEmpty()) return null
        return selectors.joinToString(",\n") + "\n{\n  display: none !important;\n  visibility: hidden !important;\n}"
    }

    fun buildCosmeticCss(
        pageHost: String,
        customRules: List<AdblockRule>,
        adblockEnabled: Boolean,
        cosmeticEnabled: Boolean,
        aggressive: Boolean,
        pausedHosts: Set<String>,
        blockCookiePopups: Boolean = true,
        blockAppPopups: Boolean = true
    ): String? {
        if (!adblockEnabled || !cosmeticEnabled) return null
        if (isSitePaused(pageHost, pausedHosts)) return null
        return buildCosmeticCssFromIndex(
            pageHost = pageHost,
            index = indexCosmeticRules(customRules),
            adblockEnabled = true,
            cosmeticEnabled = true,
            aggressive = aggressive,
            pausedHosts = pausedHosts,
            blockCookiePopups = blockCookiePopups,
            blockAppPopups = blockAppPopups
        )
    }

    fun isSafeCosmeticSelector(selector: String): Boolean {
        if (selector.isBlank()) return false
        if (selector.startsWith("+js(") || selector.contains(":style(")) return false
        if (selector.any { it == '{' || it == '}' || it == ';' || it == '\n' || it == '\r' }) return false
        val lower = selector.lowercase(Locale.ROOT)
        if ("@import" in lower || "url(" in lower || "expression(" in lower) return false
        return true
    }

    fun parseFilterLines(
        rawText: String,
        defaultHost: String = AdblockRule.HOST_ALL,
        sourceId: Long = 0L,
        maxRules: Int = 50_000
    ): List<AdblockRule> = parseFilterLines(rawText.lineSequence(), defaultHost, sourceId, maxRules)

    fun parseFilterLines(
        lines: Sequence<String>,
        defaultHost: String = AdblockRule.HOST_ALL,
        sourceId: Long = 0L,
        maxRules: Int = 50_000
    ): List<AdblockRule> {
        val seen = HashSet<String>()
        val out = ArrayList<AdblockRule>()
        for (rawLine in lines) {
            if (out.size >= maxRules) break
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
            if ("#@#" in line || "#?#" in line || "#$#" in line) continue

            if (line.startsWith("@@")) {
                val allowBody = line.removePrefix("@@").trim()
                val thirdParty = allowBody.contains("third-party") && !allowBody.contains("~third-party")
                val cleanAllow = allowBody.substringBefore('$').trim()
                if (cleanAllow.length >= 4 && !cleanAllow.contains(" ")) {
                    val encoded = if (thirdParty) "$cleanAllow|3p" else cleanAllow
                    val key = "${AdblockRule.HOST_ALL}|${AdblockRule.TYPE_ALLOW}|$encoded"
                    if (seen.add(key)) {
                        out.add(
                            AdblockRule(
                                host = AdblockRule.HOST_ALL,
                                ruleType = AdblockRule.TYPE_ALLOW,
                                pattern = encoded.lowercase(Locale.ROOT),
                                sourceId = sourceId
                            )
                        )
                    }
                }
                continue
            }

            val cosmeticIdx = line.indexOf("##")
            if (cosmeticIdx >= 0) {
                val hostPart = line.substring(0, cosmeticIdx).trim().ifEmpty { defaultHost }
                val selector = line.substring(cosmeticIdx + 2).trim()
                if (isSafeCosmeticSelector(selector)) {
                    for (singleHost in hostPart.split(',')) {
                        val cleanHost = singleHost.trim().lowercase(Locale.ROOT).removePrefix("www.").ifEmpty { defaultHost }
                        val key = "$cleanHost|${AdblockRule.TYPE_CSS}|$selector"
                        if (seen.add(key)) {
                            out.add(
                                AdblockRule(
                                    host = cleanHost,
                                    ruleType = AdblockRule.TYPE_CSS,
                                    pattern = selector,
                                    sourceId = sourceId
                                )
                            )
                        }
                    }
                }
                continue
            }

            if (line.startsWith("#")) continue

            val optIdx = line.indexOf('$')
            val opts = if (optIdx >= 0) line.substring(optIdx + 1).lowercase(Locale.ROOT) else ""
            val thirdPartyOnly = "third-party" in opts && "~third-party" !in opts
            val clean = (if (optIdx >= 0) line.substring(0, optIdx) else line).substringBefore('#').trim()
            val domain = when {
                clean.startsWith("||") -> {
                    val afterPrefix = clean.removePrefix("||")
                    val candidate = afterPrefix.substringBefore('^')
                    if ('/' in candidate || '*' in candidate) "" else candidate
                }
                clean.startsWith("0.0.0.0 ") || clean.startsWith("127.0.0.1 ") -> {
                    clean.substringAfter(' ').trim().substringBefore(' ').substringBefore('\t')
                }
                else -> {
                    val candidate = clean.substringBefore('^')
                    if (candidate.any { it == '/' || it == '*' || it == '?' || it == '=' || it == '|' || it == '$' }) {
                        ""
                    } else {
                        candidate
                    }
                }
            }.lowercase(Locale.ROOT).removePrefix("www.")

            if (domain.isNotEmpty() &&
                '.' in domain &&
                domain != "localhost" &&
                domain.none { it.isWhitespace() } &&
                !domain.startsWith("*") &&
                !thirdPartyOnly
            ) {
                val key = "${AdblockRule.HOST_ALL}|${AdblockRule.TYPE_DOMAIN}|$domain"
                if (seen.add(key)) {
                    out.add(
                        AdblockRule(
                            host = AdblockRule.HOST_ALL,
                            ruleType = AdblockRule.TYPE_DOMAIN,
                            pattern = domain,
                            sourceId = sourceId
                        )
                    )
                }
            } else if (clean.length >= 6 &&
                clean.none { it.isWhitespace() } &&
                !clean.startsWith("0.0.0.0") &&
                !clean.startsWith("127.0.0.1") &&
                (clean.startsWith("||") || clean.startsWith("/") || '*' in clean)
            ) {
                val urlPat = (if (thirdPartyOnly) "${clean.removeSuffix("^")}|3p" else clean.removeSuffix("^"))
                    .lowercase(Locale.ROOT)
                val key = "${AdblockRule.HOST_ALL}|${AdblockRule.TYPE_URL}|$urlPat"
                if (seen.add(key)) {
                    out.add(
                        AdblockRule(
                            host = AdblockRule.HOST_ALL,
                            ruleType = AdblockRule.TYPE_URL,
                            pattern = urlPat,
                            sourceId = sourceId
                        )
                    )
                }
            }
        }
        return out
    }

    fun matchesHostPattern(pageHost: String, hostPattern: String): Boolean {
        val raw = hostPattern.trim().lowercase(Locale.ROOT)
        if (raw.isEmpty() || raw == AdblockRule.HOST_ALL) return true
        val normalizedPage = pageHost.lowercase(Locale.ROOT).removePrefix("www.")
        if (normalizedPage.isEmpty()) return false
        return raw.split(',').any { entry ->
            val token = entry.trim().removePrefix("*.").removePrefix("www.")
            token == AdblockRule.HOST_ALL ||
                (token.isNotEmpty() && (normalizedPage == token || normalizedPage.endsWith(".$token")))
        }
    }

    fun buildUserscriptsPayload(pageHost: String, scripts: List<BrowserScript>): String? {
        val matching = scripts.filter { it.enabled && it.code.isNotBlank() && matchesHostPattern(pageHost, it.hostPattern) }
        if (matching.isEmpty()) return null
        return matching.joinToString("\n") { script ->
            "(function(){\n  try {\n${script.code}\n  } catch(e) { console.error('[DM Script]', e); }\n})();"
        }
    }

    fun buildCssInjectionScript(styleId: String, css: String?): String {
        val escaped = (css ?: "")
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("$", "\\$")
        return if (css.isNullOrBlank()) {
            "(function(){var el=document.getElementById('$styleId');if(el)el.remove();})();"
        } else {
            "(function(){var el=document.getElementById('$styleId');if(!el){el=document.createElement('style');el.id='$styleId';(document.head||document.documentElement).appendChild(el);}el.textContent=`$escaped`;})();"
        }
    }

    fun buildDarkModeScript(
        enable: Boolean,
        style: String = "SMART",
        brightness: Int = 100,
        contrast: Int = 100,
        skipNativeDark: Boolean = true
    ): String {
        val cleanupFn = """
function clearDmDark() {
  var st = document.getElementById('$DARK_MODE_STYLE_ID');
  if (st) st.remove();
  if (document.documentElement) {
    document.documentElement.style.colorScheme = '';
  }
}
""".trimIndent()
        if (!enable) {
            return "(function(){$cleanupFn;clearDmDark();})();"
        }

        val brightFactor = (brightness.coerceIn(70, 120) / 100.0)
        val contrastFactor = (contrast.coerceIn(80, 130) / 100.0)
        val dmKey = "$style|$brightFactor|$contrastFactor|$skipNativeDark"
        val userToneFilter = if (brightness != 100 || contrast != 100) {
            " brightness($brightFactor) contrast($contrastFactor)"
        } else ""

        // SMART mode pairs with Chromium C++ Algorithmic Darkening (no JS DOM walk or flicker).
        val escapedSmartCss = (
            ":root, html { color-scheme: dark !important; }\n" +
                if (userToneFilter.isNotEmpty()) {
                    "html { filter:${userToneFilter.trim()} !important; }"
                } else ""
            ).trim().replace("\\", "\\\\").replace("`", "\\`")

        // Filter+ extension engine for High Contrast (#000 AMOLED) and Invert styles (zero MutationObserver loops).
        val invertAmount = if (style == "HIGH_CONTRAST") "1" else "0.92"
        val contrastBoost = if (style == "HIGH_CONTRAST") {
            (contrastFactor * 1.08).coerceAtMost(1.45)
        } else contrastFactor
        val escapedFilterPlusCss = (
            "html { background-color: #ffffff !important; min-height: 100%; " +
                "filter: invert($invertAmount) hue-rotate(180deg) brightness($brightFactor) contrast($contrastBoost) !important; " +
                "color-scheme: dark !important; }\n" +
                "img, video, picture, canvas, iframe, embed, object, [style*=\"background-image\" i] { " +
                "filter: invert(1) hue-rotate(180deg) !important; }\n" +
                "picture img, picture source, video *, iframe img, [style*=\"background-image\" i] img { " +
                "filter: none !important; }\n" +
                "input, textarea, select { caret-color: currentColor !important; }"
            ).replace("\\", "\\\\").replace("`", "\\`")

        return """
(function() {
  var id = '$DARK_MODE_STYLE_ID';
  var key = '$dmKey';
  var existing = document.getElementById(id);
  if (existing && existing.dataset.dmKey === key) return;
  $cleanupFn
  function parseLum(colorStr) {
    if (!colorStr || colorStr === 'transparent') return null;
    var m = colorStr.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?/);
    if (!m) return null;
    if (m[4] !== undefined && parseFloat(m[4]) < 0.25) return null;
    return (0.2126 * parseInt(m[1], 10) + 0.7152 * parseInt(m[2], 10) + 0.0722 * parseInt(m[3], 10)) / 255;
  }
  function isNativeDark() {
    var html = document.documentElement;
    var body = document.body;
    var bLum = body ? parseLum(getComputedStyle(body).backgroundColor) : null;
    var hLum = html ? parseLum(getComputedStyle(html).backgroundColor) : null;
    if (bLum !== null && bLum < 0.36) return true;
    if (hLum !== null && hLum < 0.36 && (bLum === null || bLum < 0.45)) return true;
    var meta = document.querySelector('meta[name="color-scheme"]');
    if (meta && (meta.content || '').toLowerCase().indexOf('dark') !== -1 && bLum !== null && bLum < 0.48) return true;
    return false;
  }
  var isFilterPlus = ('$style' === 'INVERT' || '$style' === 'HIGH_CONTRAST');
  if (isFilterPlus && ${skipNativeDark} && isNativeDark()) {
    clearDmDark();
    if (document.documentElement) document.documentElement.style.colorScheme = 'dark';
    return;
  }
  if (!existing) {
    existing = document.createElement('style');
    existing.id = id;
    (document.head || document.documentElement).appendChild(existing);
  }
  existing.dataset.dmKey = key;
  existing.textContent = isFilterPlus ? `$escapedFilterPlusCss` : `$escapedSmartCss`;
})();
""".trimIndent()
    }

    const val YOUTUBE_DOC_START_ADBLOCK_JS = """
(function() {
  var h = (location && location.hostname || '').toLowerCase();
  if (!/(^|\.)(youtube\.com|youtu\.be|youtube-nocookie\.com)$/.test(h)) return;
  if (typeof window.__dmYtActive === 'undefined') window.__dmYtActive = true;
  if (window.__dmYtHooked) return;
  window.__dmYtHooked = true;
  function pruneAds(obj, depth) {
    if (!obj || typeof obj !== 'object' || depth > 5) return obj;
    if (obj.adPlacements) obj.adPlacements = [];
    if (obj.playerAds) obj.playerAds = [];
    if (obj.adSlots) obj.adSlots = [];
    if (obj.adBreakParams) delete obj.adBreakParams;
    if (obj.adBreakHeartbeatParams) delete obj.adBreakHeartbeatParams;
    if (obj.playerResponse && typeof obj.playerResponse === 'object') pruneAds(obj.playerResponse, depth + 1);
    if (obj.response && typeof obj.response === 'object') pruneAds(obj.response, depth + 1);
    return obj;
  }
  var emittedYtKeys = {};
  function emitYtStreamingData(obj) {
    try {
      if (!window.DownloadManBridge || !window.DownloadManBridge.onYouTubePlayerJson) return;
      var target = (obj && obj.streamingData) ? obj : (obj && obj.playerResponse && obj.playerResponse.streamingData ? obj.playerResponse : null);
      if (!target || !target.streamingData) return;
      var vid = (target.videoDetails && target.videoDetails.videoId) || '';
      if (vid && emittedYtKeys[vid]) return;
      if (vid) emittedYtKeys[vid] = true;
      window.DownloadManBridge.onYouTubePlayerJson(JSON.stringify({
        videoDetails: target.videoDetails || {},
        streamingData: target.streamingData
      }));
    } catch(e) {}
  }
  function interceptGlobal(prop) {
    try {
      var stored = window[prop];
      if (stored && typeof stored === 'object') {
        if (window.__dmYtActive) pruneAds(stored, 0);
        emitYtStreamingData(stored);
      }
      Object.defineProperty(window, prop, {
        configurable: true,
        get: function() { return stored; },
        set: function(val) {
          if (val && typeof val === 'object') {
            if (window.__dmYtActive) pruneAds(val, 0);
            emitYtStreamingData(val);
          }
          stored = val;
        }
      });
    } catch(e) {}
  }
  interceptGlobal('ytInitialPlayerResponse');
  interceptGlobal('ytInitialData');
  try {
    var origParse = JSON.parse;
    JSON.parse = function(text) {
      var res = origParse.apply(this, arguments);
      if (res && typeof res === 'object') {
        if (window.__dmYtActive && (res.adPlacements || res.playerAds || res.adSlots || res.playerResponse)) {
          pruneAds(res, 0);
        }
        if (res.streamingData || (res.playerResponse && res.playerResponse.streamingData)) {
          emitYtStreamingData(res);
        }
      }
      return res;
    };
  } catch(e) {}
  try {
    var origJson = Response.prototype.json;
    Response.prototype.json = function() {
      return origJson.apply(this, arguments).then(function(data) {
        if (data && typeof data === 'object') {
          if (window.__dmYtActive) pruneAds(data, 0);
          if (data.streamingData || (data.playerResponse && data.playerResponse.streamingData)) {
            emitYtStreamingData(data);
          }
        }
        return data;
      });
    };
  } catch(e) {}
  var lastSkippedSrc = '';
  function skipActiveAd() {
    if (!window.__dmYtActive) return;
    if (!document.querySelector('video')) return;
    var player = document.querySelector('.html5-video-player.ad-showing, .html5-video-player.ad-interrupting');
    if (!player) return;
    var video = player.querySelector('video');
    if (video) {
      video.muted = true;
      if (isFinite(video.duration) && video.duration > 0.4 && video.currentTime < video.duration - 0.1) {
        try { video.currentTime = video.duration; } catch(e) {}
      }
      try { video.playbackRate = 16; } catch(e) {}
      var srcKey = video.currentSrc || video.src || 'ad';
      if (srcKey !== lastSkippedSrc) {
        lastSkippedSrc = srcKey;
        if (window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
          window.DownloadManBridge.onJsBlocked();
        }
      }
    }
    var btns = document.querySelectorAll('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-survey-answer-button');
    for (var i = 0; i < btns.length; i++) {
      try { btns[i].click(); } catch(e) {}
    }
  }
  setInterval(skipActiveAd, 1000);
})();
"""

    fun buildYouTubeAdblockScript(enable: Boolean): String {
        if (!enable) {
            return "(function(){window.__dmYtActive=false;})();"
        }
        return "(function(){window.__dmYtActive=true;})();\n" + YOUTUBE_DOC_START_ADBLOCK_JS
    }

    const val DARK_MODE_STYLE_ID = "dm-dark-mode-style"
    const val COSMETIC_STYLE_ID = "dm-cosmetic-blocker-style"

    val ADBLOCK_DOC_START_JS: String = """
(function() {
  if (window.__dmPreloadBlockerHooked) return;
  window.__dmPreloadBlockerHooked = true;
  // Local fast regex avoids synchronous @JavascriptInterface IPC stalls on parallel media fetches.
  var adHostRe = /(^|\.|\/\/)(doubleclick\.net|googlesyndication\.com|googleadservices\.com|adservice\.google\.com|imasdk\.googleapis\.com|adnxs\.com|adsrvr\.org|taboola\.com|outbrain\.com|mgid\.com|revcontent\.com|popads\.net|popcash\.net|propellerads\.com|adsterra\.com|monetag\.com|exoclick\.com|realsrv\.com|trafficjunky\.net|juicyads\.com|hilltopads\.net|adcash\.com|admaven\.com|trafficstars\.com|tsyndicate\.com|clickadu\.com|rollerads\.com|richads\.com|galaksion\.com|plugrush\.com|popmyads\.com|bidvertiser\.com|highperformanceformat\.com|effectivegatecpm\.com|highcpmgate\.com|profitabledisplaynetwork\.com|histats\.com|clarity\.ms|doubleverify\.com|moatpixel\.com|scorecardresearch\.com)(\/|:|$)/i;
  function isKnownAdUrl(rawUrl) {
    try {
      if (!rawUrl || typeof rawUrl !== 'string') return false;
      if (rawUrl.indexOf('data:') === 0 || rawUrl.indexOf('blob:') === 0) return false;
      return adHostRe.test(rawUrl);
    } catch(e) { return false; }
  }
  function isShieldActive() {
    // Zero-IPC flag: defaults active at document start; injectBatchPageRules updates asynchronously if paused.
    return typeof window.__dmEarlyActive === 'boolean' ? window.__dmEarlyActive : true;
  }
  function notifyBlocked() {
    try {
      if (window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
        window.DownloadManBridge.onJsBlocked();
      }
    } catch(e) {}
  }
  try {
    if (isShieldActive()) {
      var st = document.createElement('style');
      st.id = 'dm-early-cosmetic';
      st.textContent = '${DEFAULT_COSMETIC_SELECTORS.joinToString(",")}{display:none!important;visibility:hidden!important;}';
      (document.head || document.documentElement).appendChild(st);
      if (window.__dmBlockCookies !== false) {
        var cs = document.createElement('style');
        cs.id = '$COOKIE_STYLE_ID';
        cs.textContent = '${COOKIE_CONSENT_SELECTORS.joinToString(",")}{display:none!important;visibility:hidden!important;pointer-events:none!important;}';
        (document.head || document.documentElement).appendChild(cs);
      }
      if (window.__dmBlockAppBanners !== false) {
        var ab = document.createElement('style');
        ab.id = '$APP_BANNER_STYLE_ID';
        ab.textContent = '${MOBILE_APP_POPUP_SELECTORS.joinToString(",")}{display:none!important;visibility:hidden!important;pointer-events:none!important;}';
        (document.head || document.documentElement).appendChild(ab);
      }
    }
  } catch(e) {}
  try {
    if (typeof window.fetch === 'function') {
      var origFetch = window.fetch;
      window.fetch = function(input, init) {
        try {
          var u = typeof input === 'string' ? input : (input && input.url ? input.url : '');
          if (isShieldActive() && isKnownAdUrl(String(u || ''))) {
            notifyBlocked();
            return Promise.resolve(new Response('', { status: 204, statusText: 'No Content' }));
          }
        } catch(e) {}
        return origFetch.apply(this, arguments);
      };
    }
  } catch(e) {}
  try {
    var origXhrOpen = XMLHttpRequest.prototype.open;
    var origXhrSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function(method, url) {
      try {
        if (isShieldActive() && isKnownAdUrl(String(url || ''))) {
          this.__dmBlockedReq = true;
          notifyBlocked();
          return;
        }
        this.__dmBlockedReq = false;
      } catch(e) {}
      return origXhrOpen.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function() {
      if (this.__dmBlockedReq) {
        try {
          Object.defineProperty(this, 'readyState', { value: 4, configurable: true });
          Object.defineProperty(this, 'status', { value: 204, configurable: true });
          if (typeof this.onreadystatechange === 'function') this.onreadystatechange();
          if (typeof this.onload === 'function') this.onload();
        } catch(e) {}
        return;
      }
      return origXhrSend.apply(this, arguments);
    };
  } catch(e) {}
  try {
    if (navigator.sendBeacon) {
      var origBeacon = navigator.sendBeacon.bind(navigator);
      navigator.sendBeacon = function(url, data) {
        if (isShieldActive() && isKnownAdUrl(String(url || ''))) {
          notifyBlocked();
          return true;
        }
        return origBeacon(url, data);
      };
    }
  } catch(e) {}
  function hookSrc(proto) {
    try {
      var d = Object.getOwnPropertyDescriptor(proto, 'src');
      if (!d || !d.set) return;
      Object.defineProperty(proto, 'src', {
        configurable: true,
        get: d.get,
        set: function(v) {
          if (isShieldActive() && isKnownAdUrl(String(v || ''))) {
            notifyBlocked();
            return;
          }
          return d.set.call(this, v);
        }
      });
    } catch(e) {}
  }
  hookSrc(HTMLScriptElement.prototype);
  hookSrc(HTMLIFrameElement.prototype);
  hookSrc(HTMLImageElement.prototype);
  try {
    var origSetAttr = Element.prototype.setAttribute;
    Element.prototype.setAttribute = function(name, value) {
      try {
        if (name && String(name).toLowerCase() === 'src') {
          var tag = this.tagName ? this.tagName.toUpperCase() : '';
          if ((tag === 'SCRIPT' || tag === 'IFRAME' || tag === 'IMG') && isShieldActive() && isKnownAdUrl(String(value || ''))) {
            notifyBlocked();
            return;
          }
        }
      } catch(e) {}
      return origSetAttr.apply(this, arguments);
    };
  } catch(e) {}
})();
""".trimIndent()

    val FIRST_PARTY_AD_SCRIPTLET_JS: String = """
(function() {
  if (typeof window.__dmNativeAdActive === 'undefined') window.__dmNativeAdActive = true;
  if (window.__dmNativeAdHooked) return;
  window.__dmNativeAdHooked = true;
  var host = (location && location.hostname || '').toLowerCase();
  var isIg = /(^|\.)instagram\.com$/.test(host);
  var isTb = /(^|\.)(terabox\.com|teraboxapp\.com|1024tera\.com|teraboxlink\.com|nephobox\.com|freeterabox\.com|momerybox\.com)$/.test(host);
  if (!isIg && !isTb) return;
  function isAdObject(item) {
    if (!item || typeof item !== 'object') return false;
    if (item.ad_id || item.is_ad === true || item.sponsored_data || item.injected_ad || item.ad_metadata) return true;
    var node = item.media_or_ad || item.node || item;
    if (node && typeof node === 'object') {
      if (node.ad || node.ad_id || node.is_ad === true || node.sponsored_data || node.injected) return true;
    }
    return false;
  }
  function pruneIgJson(obj, depth) {
    if (!obj || typeof obj !== 'object' || depth > 7) return obj;
    if (Array.isArray(obj)) return obj;
    ['items', 'feed_items', 'edges', 'medias'].forEach(function(key) {
      if (Array.isArray(obj[key])) {
        var before = obj[key].length;
        obj[key] = obj[key].filter(function(entry) { return !isAdObject(entry); });
        if (obj[key].length < before && window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
          window.DownloadManBridge.onJsBlocked();
        }
      }
    });
    var keys = Object.keys(obj);
    for (var i = 0; i < Math.min(keys.length, 24); i++) {
      var val = obj[keys[i]];
      if (val && typeof val === 'object') pruneIgJson(val, depth + 1);
    }
    return obj;
  }
  if (isIg) {
    try {
      var origJson = Response.prototype.json;
      Response.prototype.json = function() {
        var resp = this;
        return origJson.apply(this, arguments).then(function(data) {
          try {
            if (window.__dmNativeAdActive && data && typeof data === 'object') {
              pruneIgJson(data, 0);
            }
          } catch(e) {}
          return data;
        });
      };
    } catch(e) {}
  }
  if (isTb) {
    try {
      var tbStyle = document.createElement('style');
      tbStyle.id = 'dm-tb-native-ad-style';
      tbStyle.textContent = '[class*="ad-wrap"],[class*="ad-box"],[class*="ad_box"],[class*="banner-ad"],[class*="float-ad"],[class*="pop-ad"],[id*="google_ads"],[data-ad-slot]{display:none!important;visibility:hidden!important;}';
      (document.head || document.documentElement).appendChild(tbStyle);
    } catch(e) {}
  }
  var adBadgeRe = /^(sponsored|paid partnership|advertisement|promoted)$/i;
  var scanTimer = 0;
  function hideNativeAdCards() {
    if (!window.__dmNativeAdActive) return;
    try {
      var nodes = document.querySelectorAll('span, a, div');
      var limit = Math.min(nodes.length, 900);
      for (var i = 0; i < limit; i++) {
        var el = nodes[i];
        if (el.children && el.children.length > 0) continue;
        var txt = (el.textContent || '').trim();
        if (!txt || txt.length > 20 || !adBadgeRe.test(txt)) continue;
        var card = el.closest ? el.closest('article, [role="presentation"], [class*="reel"], [class*="feed-item"], [class*="ad-card"], [class*="promo"]') : null;
        if (isTb && card && card.querySelector && card.querySelector('video')) continue;
        if (isIg && card) {
          if (card.style.display !== 'none') {
            card.style.setProperty('display', 'none', 'important');
            if (window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
              window.DownloadManBridge.onJsBlocked();
            }
          }
        } else if (card && card !== document.body && card !== document.documentElement) {
          if (card.style.display !== 'none' && !card.querySelector('video')) {
            card.style.setProperty('display', 'none', 'important');
          }
        }
      }
    } catch(e) {}
  }
  function scheduleHide() {
    clearTimeout(scanTimer);
    scanTimer = setTimeout(hideNativeAdCards, 380);
  }
  try {
    if (window.MutationObserver) {
      new MutationObserver(scheduleHide).observe(document.documentElement || document, { childList: true, subtree: true });
    }
  } catch(e) {}
  scheduleHide();
})();
""".trimIndent()

    fun buildFirstPartyAdScript(enable: Boolean): String {
        if (!enable) {
            return "(function(){window.__dmNativeAdActive=false;})();"
        }
        return "(function(){window.__dmNativeAdActive=true;})();\n" + FIRST_PARTY_AD_SCRIPTLET_JS
    }

    fun trimCrossOriginReferer(
        pageUrl: String,
        targetUrl: String,
        strictEnabled: Boolean
    ): String {
        if (!strictEnabled || pageUrl.isBlank() || targetUrl.isBlank()) return pageUrl
        val srcHost = baseDomainHost(extractHost(pageUrl))
        val dstHost = baseDomainHost(extractHost(targetUrl))
        if (srcHost.isEmpty() || dstHost.isEmpty() || srcHost == dstHost) return pageUrl
        return runCatching {
            val u = URI(pageUrl.trim())
            val scheme = u.scheme ?: "https"
            val host = u.host ?: return pageUrl
            if (u.port > 0 && u.port != 80 && u.port != 443) {
                "$scheme://$host:${u.port}/"
            } else {
                "$scheme://$host/"
            }
        }.getOrDefault(pageUrl)
    }

    fun buildStrictRefererScript(enable: Boolean): String {
        if (!enable) {
            return "(function(){window.__dmStrictRefererActive=false;})();"
        }
        return """
(function() {
  window.__dmStrictRefererActive = true;
  try {
    var head = document.head || document.documentElement;
    if (head) {
      var meta = document.querySelector('meta[name="referrer"]');
      if (!meta) {
        meta = document.createElement('meta');
        meta.name = 'referrer';
        head.appendChild(meta);
      }
      meta.content = 'strict-origin-when-cross-origin';
    }
  } catch(e) {}
})();
""".trimIndent()
    }

    fun buildDesktopSpoofScript(enable: Boolean): String {
        if (!enable) {
            return "(function(){window.__dmDesktopSpoofActive=false;})();"
        }
        return """
(function() {
  window.__dmDesktopSpoofActive = true;
  if (window.__dmDesktopSpoofHooked) return;
  window.__dmDesktopSpoofHooked = true;
  try {
    var nav = window.navigator;
    if (!nav) return;
    var origPlatform = nav.platform;
    Object.defineProperty(nav, 'platform', {
      get: function() { return window.__dmDesktopSpoofActive ? 'Linux x86_64' : origPlatform; },
      configurable: true
    });
    var origTouch = nav.maxTouchPoints;
    Object.defineProperty(nav, 'maxTouchPoints', {
      get: function() { return window.__dmDesktopSpoofActive ? 0 : origTouch; },
      configurable: true
    });
    if ('userAgentData' in nav && nav.userAgentData) {
      var origUad = nav.userAgentData;
      try {
        Object.defineProperty(origUad, 'mobile', {
          get: function() { return !window.__dmDesktopSpoofActive; },
          configurable: true
        });
        Object.defineProperty(origUad, 'platform', {
          get: function() { return window.__dmDesktopSpoofActive ? 'Linux' : ''; },
          configurable: true
        });
        var origHighEntropy = origUad.getHighEntropyValues;
        if (origHighEntropy) {
          origUad.getHighEntropyValues = function(hints) {
            return origHighEntropy.call(this, hints).then(function(values) {
              if (window.__dmDesktopSpoofActive && values) {
                values.mobile = false;
                values.platform = 'Linux';
                values.architecture = 'x86';
                values.model = '';
              }
              return values;
            });
          };
        }
      } catch(e) {}
    }
  } catch(e) {}
})();
""".trimIndent()
    }

    const val TIMER_SKIPPER_DOC_START_JS = """
(function() {
  if (window.__dmTimerHooked) return;
  window.__dmTimerHooked = true;
  if (typeof window.__dmTimerSkipActive === 'undefined') {
    // Zero-IPC flag: stays off until injectBatchPageRules enables it for the site.
    window.__dmTimerSkipActive = false;
  }
  var origTimeout = window.setTimeout;
  var origInterval = window.setInterval;
  var skipBlockRe = /abort|timeout|reject|retry|xhr|fetch|network|offline|online|heartbeat|ping|hls|segment|chunk|manifest|buffer|player|video|audio|control|overlay|inactive|idle|hide|hidden|fade|opacity|tooltip|toast|snackbar|menu|dropdown|popover|modal|dialog|drawer|sidebar|hud|toolbar|seek|scrub|caption|subtitle|track|progress|volume|mute|fullscreen|quality|autoplay|hover|blur|focus|resize|scroll|classlist|visibility|transition|animation|requestanimationframe|debounc|throttl|readystate|networkstate|currenttime|buffered|paused|ended|videowidth|canplay|poster|jwplayer|videojs|shaka|plyr|\.src|\.load\(|\.play\(|\.pause\(/i;
  var countdownRe = /count|countdown|timer|remain|wait|sec|second|unlock|continue|proceed|redirect|getlink|safelink|skip|download|ready|verify|disabled|innertext|textcontent|innerhtml|location\.href|--|-=\s*1/i;
  function shouldAccelerateTimer(fn, delay, isInterval) {
    try {
      var s = typeof fn === 'function' ? Function.prototype.toString.call(fn) : String(fn || '');
      if (!s || s.length > 650) return false;
      if (skipBlockRe.test(s)) return false;
      if (isInterval) return countdownRe.test(s);
      return delay >= 1800 || countdownRe.test(s);
    } catch(e) {
      return false;
    }
  }
  window.setTimeout = function(fn, delay) {
    var d = Number(delay) || 0;
    if (window.__dmTimerSkipActive && d >= 1000 && d <= 45000 && shouldAccelerateTimer(fn, d, false)) {
      d = 40;
    }
    var args = Array.prototype.slice.call(arguments, 2);
    return origTimeout.apply(window, [fn, d].concat(args));
  };
  window.setInterval = function(fn, delay) {
    var d = Number(delay) || 0;
    if (window.__dmTimerSkipActive && d >= 800 && d <= 1500 && shouldAccelerateTimer(fn, d, true)) {
      d = 50;
    }
    var args = Array.prototype.slice.call(arguments, 2);
    return origInterval.apply(window, [fn, d].concat(args));
  };
})();
"""

    fun buildTimerSkipperScript(enable: Boolean): String {
        if (!enable) {
            return "(function(){window.__dmTimerSkipActive=false;})();"
        }
        return "(function(){window.__dmTimerSkipActive = true;})();\n" + TIMER_SKIPPER_DOC_START_JS
    }

    fun buildClickHijackScript(enable: Boolean): String {
        if (!enable) {
            return "(function(){window.__dmHijackActive=false;})();"
        }
        return """
(function() {
  window.__dmHijackActive = true;
  if (window.__dmHijackHooked) return;
  window.__dmHijackHooked = true;
  var origOpen = window.open;
  window.open = function(url) {
    if (window.__dmHijackActive) {
      if (window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
        window.DownloadManBridge.onJsBlocked();
      }
      return null;
    }
    return origOpen.apply(window, arguments);
  };
  var origAnchorClick = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function() {
    if (window.__dmHijackActive) {
      var target = (this.getAttribute('target') || '').toLowerCase();
      var href = this.getAttribute('href') || '';
      var isHidden = !this.isConnected || this.offsetWidth === 0 || this.offsetHeight === 0;
      var sameOrigin = false;
      try {
        sameOrigin = new URL(href, location.href).origin === location.origin;
      } catch(e) {}
      if ((target === '_blank' && !sameOrigin) || (isHidden && !sameOrigin)) {
        if (window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
          window.DownloadManBridge.onJsBlocked();
        }
        return;
      }
    }
    return origAnchorClick.apply(this, arguments);
  };
  document.addEventListener('click', function(e) {
    if (!window.__dmHijackActive) return;
    var el = e.target;
    if (!el || el === document.body || el === document.documentElement) return;
    if (el.getAttribute && (el.getAttribute('role') === 'button' || el.getAttribute('aria-label') || el.tabIndex >= 0)) return;
    var p = el.parentElement;
    for (var hop = 0; p && hop < 4 && p !== document.body && p !== document.documentElement; hop++) {
      if (p.querySelector && p.querySelector('video')) return;
      p = p.parentElement;
    }
    var cs = getComputedStyle(el);
    var rect = el.getBoundingClientRect();
    var vw = window.innerWidth || 1;
    var vh = window.innerHeight || 1;
    var bigCover = rect.width >= vw * 0.55 && rect.height >= vh * 0.55;
    var invisible = parseFloat(cs.opacity || '1') < 0.08 || ((el.innerText || '').trim().length === 0 && !el.querySelector('img,video,canvas,input,button'));
    if (bigCover && invisible && (cs.position === 'fixed' || cs.position === 'absolute')) {
      el.style.setProperty('pointer-events', 'none', 'important');
      e.preventDefault();
      e.stopPropagation();
      if (e.stopImmediatePropagation) e.stopImmediatePropagation();
      if (window.DownloadManBridge && window.DownloadManBridge.onJsBlocked) {
        window.DownloadManBridge.onJsBlocked();
      }
    }
  }, true);
})();
""".trimIndent()
    }

    fun buildElementPickerStartJs(highlightColorArgb: Int): String {
        val r = (highlightColorArgb ushr 16) and 0xFF
        val g = (highlightColorArgb ushr 8) and 0xFF
        val b = highlightColorArgb and 0xFF
        return """
(function() {
  window.__dmPickerColor = [$r, $g, $b];
  if (window.__dmPickerUpdateOverlayStyle) window.__dmPickerUpdateOverlayStyle();
  if (window.__dmPickerActive) return;
  window.__dmPickerActive = true;
  var chain = [];
  var currentDepth = 0;
  var baseTarget = null;
  var overlay = document.getElementById('__dmPickerOverlay');
  if (!overlay) {
    overlay = document.createElement('div');
    overlay.id = '__dmPickerOverlay';
    overlay.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483647;border-radius:8px;box-sizing:border-box;display:none;transition:all 100ms ease;';
    (document.body || document.documentElement).appendChild(overlay);
  }
  window.__dmPickerUpdateOverlayStyle = function() {
    if (!overlay) return;
    var c = window.__dmPickerColor || [$r, $g, $b];
    overlay.style.backgroundColor = 'rgba(' + c[0] + ',' + c[1] + ',' + c[2] + ',0.22)';
    overlay.style.border = '2px solid rgb(' + c[0] + ',' + c[1] + ',' + c[2] + ')';
    overlay.style.boxShadow = '0 0 0 2px rgba(' + c[0] + ',' + c[1] + ',' + c[2] + ',0.35), 0 4px 12px rgba(0,0,0,0.28)';
  };
  window.__dmPickerUpdateOverlayStyle();
  function normalizeTarget(raw) {
    var cur = raw;
    while (cur && cur.nodeType === 1) {
      var tag = cur.tagName.toLowerCase();
      if (tag === 'path' || tag === 'circle' || tag === 'rect' || tag === 'line' || tag === 'polygon' || tag === 'polyline' || tag === 'g' || tag === 'use') {
        cur = cur.parentElement;
      } else {
        break;
      }
    }
    return cur || raw;
  }
  function buildChain(el) {
    var list = [];
    var cur = el;
    while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && list.length < 10) {
      list.push(cur);
      cur = cur.parentElement;
    }
    return list;
  }
  function computeSelector(el) {
    if (!el || el === document.body || el === document.documentElement) return '';
    if (el.id && /^[A-Za-z_][A-Za-z0-9_-]*$/.test(el.id)) return '#' + el.id;
    var parts = [];
    var cur = el;
    while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && parts.length < 4) {
      var seg = cur.tagName.toLowerCase();
      if (cur.classList && cur.classList.length > 0) {
        var cls = Array.prototype.slice.call(cur.classList, 0, 2)
          .filter(function(c) { return /^[A-Za-z_][A-Za-z0-9_-]*$/.test(c); });
        if (cls.length > 0) seg += '.' + cls.join('.');
      }
      var parent = cur.parentElement;
      if (parent) {
        var siblings = Array.prototype.filter.call(parent.children, function(s) { return s.tagName === cur.tagName; });
        if (siblings.length > 1) {
          var idx = siblings.indexOf(cur) + 1;
          seg += ':nth-of-type(' + idx + ')';
        }
      }
      parts.unshift(seg);
      cur = parent;
    }
    return parts.join(' > ');
  }
  function computePreview(el) {
    var txt = (el.innerText || el.textContent || el.getAttribute('aria-label') || el.getAttribute('alt') || '').replace(/\s+/g, ' ').trim();
    if (txt.length > 64) txt = txt.slice(0, 64) + '...';
    return '<' + el.tagName.toLowerCase() + '>' + (txt ? ' ' + txt : '');
  }
  function positionOverlay(el) {
    if (!overlay || !el) {
      if (overlay) overlay.style.display = 'none';
      return;
    }
    var r = el.getBoundingClientRect();
    if (r.width <= 0 && r.height <= 0) {
      overlay.style.display = 'none';
      return;
    }
    overlay.style.display = 'block';
    overlay.style.left = Math.max(0, r.left) + 'px';
    overlay.style.top = Math.max(0, r.top) + 'px';
    overlay.style.width = Math.max(4, r.width) + 'px';
    overlay.style.height = Math.max(4, r.height) + 'px';
  }
  function clearSelection() {
    chain = [];
    currentDepth = 0;
    baseTarget = null;
    window.__dmPickerCurrentEl = null;
    positionOverlay(null);
    if (window.DownloadManBridge) {
      window.DownloadManBridge.onElementSelected('', '', 0, 0);
    }
  }
  function applyDepth(d) {
    if (chain.length === 0) return;
    currentDepth = Math.max(0, Math.min(d, chain.length - 1));
    var el = chain[currentDepth];
    window.__dmPickerCurrentEl = el;
    positionOverlay(el);
    var sel = computeSelector(el);
    var preview = computePreview(el);
    if (window.DownloadManBridge) {
      window.DownloadManBridge.onElementSelected(sel, preview, chain.length, currentDepth);
    }
  }
  window.__dmPickerSetDepth = function(depth) {
    applyDepth(depth);
  };
  window.__dmPickerReposition = function() {
    if (window.__dmPickerActive && chain.length > 0) {
      positionOverlay(chain[currentDepth]);
    }
  };
  window.__dmPickerClick = function(e) {
    if (!window.__dmPickerActive) return;
    e.preventDefault();
    e.stopPropagation();
    if (e.stopImmediatePropagation) e.stopImmediatePropagation();
    var target = normalizeTarget(e.target);
    if (!target || target === document.body || target === document.documentElement || target === overlay) return;
    // Clicking the currently selected element or re-tapping the base element cleanly unselects it.
    var activeEl = chain.length > 0 ? chain[currentDepth] : null;
    if (target === activeEl || target === baseTarget) {
      clearSelection();
      return;
    }
    baseTarget = target;
    chain = buildChain(target);
    applyDepth(0);
  };
  document.addEventListener('click', window.__dmPickerClick, true);
  window.addEventListener('scroll', window.__dmPickerReposition, true);
  window.addEventListener('resize', window.__dmPickerReposition, true);
})();
""".trimIndent()
    }

    const val ELEMENT_PICKER_STOP_JS = """
(function() {
  window.__dmPickerActive = false;
  if (window.__dmPickerClick) {
    document.removeEventListener('click', window.__dmPickerClick, true);
    window.__dmPickerClick = null;
  }
  if (window.__dmPickerReposition) {
    window.removeEventListener('scroll', window.__dmPickerReposition, true);
    window.removeEventListener('resize', window.__dmPickerReposition, true);
    window.__dmPickerReposition = null;
  }
  window.__dmPickerSetDepth = null;
  window.__dmPickerCurrentEl = null;
  var overlay = document.getElementById('__dmPickerOverlay');
  if (overlay) overlay.remove();
})();
"""

    const val ELEMENT_PICKER_EXTRACT_VIDEO_JS = """
(function() {
  try {
    var root = window.__dmPickerCurrentEl;
    if (!root) {
      if (window.DownloadManBridge && window.DownloadManBridge.onVideoElementExtracted) {
        window.DownloadManBridge.onVideoElementExtracted(JSON.stringify({media:[],embeds:[],links:[],pageUrl:location.href,title:document.title||''}));
      }
      return;
    }
    var media = [];
    var embeds = [];
    var links = [];
    var seen = {};
    function abs(u) {
      if (!u) return '';
      u = String(u).trim();
      if (!u || u.indexOf('blob:') === 0 || u.indexOf('data:') === 0 || u.indexOf('javascript:') === 0) return '';
      try { return new URL(u, location.href).href; } catch (e) { return ''; }
    }
    function addMedia(u, type, thumb, res, dur) {
      var resolved = abs(u);
      if (!resolved || seen['m:' + resolved]) return;
      seen['m:' + resolved] = 1;
      media.push({
        url: resolved,
        sourceType: type || '',
        title: (root.getAttribute('aria-label') || root.getAttribute('title') || document.title || 'Video').trim().slice(0, 120),
        pageUrl: location.href,
        thumbnailUrl: abs(thumb),
        resolution: res || '',
        durationSec: Math.round(dur || 0)
      });
    }
    function addEmbed(u) {
      var resolved = abs(u);
      if (!resolved || seen['e:' + resolved]) return;
      seen['e:' + resolved] = 1;
      embeds.push(resolved);
    }
    function addLink(u) {
      var resolved = abs(u);
      if (!resolved || seen['l:' + resolved]) return;
      seen['l:' + resolved] = 1;
      links.push(resolved);
    }
    function scanNode(el) {
      if (!el || el.nodeType !== 1) return;
      var nodes = [el];
      try {
        var found = el.querySelectorAll('video,source,iframe,a[href],[data-src],[data-hls],[data-mp4],[data-video-url],[data-stream],[data-file],[data-url]');
        for (var i = 0; i < found.length && i < 80; i++) nodes.push(found[i]);
      } catch (e) {}
      for (var j = 0; j < nodes.length; j++) {
        var n = nodes[j];
        var tag = (n.tagName || '').toLowerCase();
        if (tag === 'video') {
          var res = (n.videoWidth && n.videoHeight) ? (n.videoWidth + 'x' + n.videoHeight) : '';
          var dur = (n.duration && isFinite(n.duration)) ? n.duration : 0;
          addMedia(n.currentSrc || n.src || n.getAttribute('src'), 'Video', n.poster || '', res, dur);
        } else if (tag === 'source') {
          addMedia(n.src || n.getAttribute('src'), '', '', '', 0);
        } else if (tag === 'iframe') {
          addEmbed(n.src || n.getAttribute('src') || n.getAttribute('data-src'));
        } else if (tag === 'a') {
          var href = n.getAttribute('href');
          if (href) {
            if (/\.(mp4|m4v|webm|mov|m3u8|mpd)(\?|#|$)/i.test(href)) addMedia(href, '', '', '', 0);
            else addLink(href);
          }
        }
        var attrs = ['data-src','data-hls','data-mp4','data-video-url','data-stream','data-file','data-url'];
        for (var a = 0; a < attrs.length; a++) {
          var v = n.getAttribute(attrs[a]);
          if (v) {
            if (/\.(mp4|m4v|webm|mov|m3u8|mpd)(\?|#|$)/i.test(v) || /videoplayback|\/streaming|\/dlink/i.test(v)) {
              addMedia(v, '', '', '', 0);
            } else if (/^https?:\/\//i.test(v)) {
              addEmbed(v);
            }
          }
        }
      }
      var html = (el.innerHTML || '').slice(0, 60000);
      var re = /https?:\/\/[^\s"'<>\\`]+(?:\.mp4|\.m3u8|\.mpd|\/videoplayback|\/api\/streaming|\/share\/streaming|\/dlink)[^\s"'<>\\`]*/gi;
      var m;
      var count = 0;
      while ((m = re.exec(html)) !== null && count < 12) {
        addMedia(m[0].replace(/\\u002F/gi, '/').replace(/\\\//g, '/'), '', '', '', 0);
        count++;
      }
    }
    scanNode(root);
    if (media.length === 0 && embeds.length === 0) {
      var up = root.parentElement;
      for (var k = 0; k < 2 && up && up !== document.body; k++) {
        scanNode(up);
        if (media.length > 0 || embeds.length > 0) break;
        up = up.parentElement;
      }
    }
    if (window.DownloadManBridge && window.DownloadManBridge.onVideoElementExtracted) {
      window.DownloadManBridge.onVideoElementExtracted(JSON.stringify({
        media: media.slice(0, 12),
        embeds: embeds.slice(0, 4),
        links: links.slice(0, 3),
        pageUrl: location.href,
        title: (document.title || '').slice(0, 120)
      }));
    }
  } catch (e) {
    if (window.DownloadManBridge && window.DownloadManBridge.onVideoElementExtracted) {
      window.DownloadManBridge.onVideoElementExtracted(JSON.stringify({media:[],embeds:[],links:[],pageUrl:location.href,title:''}));
    }
  }
})();
"""

    fun buildTouchScrollGateJs(xPx: Float, yPx: Float): String {
        return """
(function() {
  try {
    var dpr = window.devicePixelRatio || 1;
    var x = ${xPx} / dpr;
    var y = ${yPx} / dpr;
    var el = document.elementFromPoint(x, y);
    while (el && el !== document.body && el !== document.documentElement) {
      var tag = (el.tagName || '').toLowerCase();
      if (tag === 'video' || tag === 'input' || tag === 'textarea' || tag === 'select' || tag === 'canvas') {
        if (tag !== 'canvas' || el.clientHeight > 120) return 'LOCK';
      }
      var role = (el.getAttribute && el.getAttribute('role') || '').toLowerCase();
      if (role === 'dialog' || role === 'slider') return 'LOCK';
      if (tag.indexOf('playlist') !== -1 || tag.indexOf('engagement-panel') !== -1 || tag.indexOf('bottom-sheet') !== -1) {
        return 'LOCK';
      }
      var st = window.getComputedStyle ? window.getComputedStyle(el) : null;
      if (st) {
        if (st.touchAction === 'none' || st.touchAction === 'pan-x') return 'LOCK';
        if (st.overscrollBehaviorY === 'contain' || st.overscrollBehaviorY === 'none') return 'LOCK';
        var ovY = st.overflowY;
        if ((ovY === 'auto' || ovY === 'scroll' || ovY === 'overlay') && el.scrollHeight > el.clientHeight + 4) {
          return 'LOCK';
        }
        var ovX = st.overflowX;
        if ((ovX === 'auto' || ovX === 'scroll') && el.scrollWidth > el.clientWidth + 4 && el.clientHeight < window.innerHeight * 0.65) {
          return 'LOCK';
        }
        if (st.position === 'fixed' && el.clientHeight > 140 && el.clientHeight < window.innerHeight * 0.92) {
          return 'LOCK';
        }
      }
      el = el.parentElement;
    }
  } catch(e) {}
  return 'OK';
})();
""".trimIndent()
    }

    const val INSTALL_MEDIA_SNIFFER_JS = """
(function() {
  if (!window.DownloadManBridge) return;
  if (window.__dmMediaHooked) return;
  function resolveUrl(raw) {
    if (!raw || typeof raw !== 'string') return '';
    var s = raw.replace(/\\u002F/gi, '/').replace(/\\u0026/gi, '&').replace(/\\\//g, '/').replace(/&amp;/g, '&').trim();
    if (!s || s.indexOf('data:') === 0) return '';
    if (s.indexOf('blob:') === 0 || s.indexOf('http://') === 0 || s.indexOf('https://') === 0) return s;
    try { return new URL(s, document.baseURI || location.href).href; } catch(e) { return ''; }
  }
  function classifyUrl(u) {
    if (!u) return '';
    var l = u.toLowerCase();
    if (l.indexOf('blob:') === 0) return 'Playing Video';
    if (l.indexOf('http') !== 0) return '';
    if (isSegmentLikeUrl(l)) return '';
    if (/\.m3u8(\?|$|#)|format=m3u8/.test(l)) return 'Stream';
    if (/\.mpd(\?|$|#)|format=mpd/.test(l)) return 'Stream';
    if (/\.(mp4|m4v|webm|mov|mkv)(\?|$|#)/.test(l)) return 'Video';
    if (/googlevideo\.com\/videoplayback.*mime(=|%3d)video/i.test(l) && !/adformat=|ctier=l|ump=1|range=0-/i.test(l)) return 'Video';
    if (/\/dlink(\?|$|\/)/i.test(l)) return 'Video';
    if (/\/(api|share)\/streaming/i.test(l)) return 'Stream';
    return '';
  }
  function isSegmentLikeUrl(u) {
    if (/\.(ts|m4s)(\?|$|#)/i.test(u)) return true;
    if (/[?&](bytestart|byteend|range_start|range_end)=/i.test(u)) return true;
    if (/\/(segments?|chunks?|fragments?|parts?)\//i.test(u) || /\/(seg|chunk|part|frag)[-_]?\d+/i.test(u)) return true;
    try {
      var parsed = new URL(u);
      var path = (parsed.pathname || '').toLowerCase();
      var knownEndpoint = /\/api\/streaming|\/share\/streaming|\/dlink/.test(path);
      if (!knownEndpoint) return false;
      var hitCount = 0;
      ['start','end','offset','range','bytestart','byteend','segment','segmentindex','part','partindex','chunk','chunkindex','seq','sequence','index','fragment','fragmentindex']
        .forEach(function(name) { if (parsed.searchParams.has(name)) hitCount++; });
      return hitCount > 0;
    } catch(e) { return false; }
  }
  function pushItem(url, title, type, poster, dur, res) {
    var abs = resolveUrl(url);
    if (!abs || !classifyUrl(abs)) return;
    var payload = [{
      url: abs,
      title: title || document.title || 'Video',
      sourceType: type || classifyUrl(abs),
      pageUrl: location.href,
      thumbnailUrl: poster || '',
      durationSec: dur || 0,
      resolution: res || ''
    }];
    if (window.DownloadManBridge.onExtractedMedia) {
      window.DownloadManBridge.onExtractedMedia(JSON.stringify(payload));
    }
  }
  function emitYouTubePlayerObject(obj) {
    try {
      if (!obj || !obj.streamingData || !window.DownloadManBridge || !window.DownloadManBridge.onYouTubePlayerJson) return;
      window.DownloadManBridge.onYouTubePlayerJson(JSON.stringify({
        videoDetails: obj.videoDetails || {},
        streamingData: obj.streamingData
      }));
    } catch(e) {}
  }
  function inspectTextPayload(text, reqUrl) {
    if (!text || typeof text !== 'string' || text.length < 16) return;
    if (text.indexOf('#EXTM3U') !== -1 && reqUrl) {
      pushItem(reqUrl, document.title || 'HLS Stream', 'Stream', '', 0, '');
      return;
    }
    if (text.indexOf('<MPD') !== -1 && reqUrl) {
      pushItem(reqUrl, document.title || 'DASH Stream', 'Stream', '', 0, '');
      return;
    }
    if (text.indexOf('"streamingData"') !== -1 && window.DownloadManBridge.onYouTubePlayerJson) {
      window.DownloadManBridge.onYouTubePlayerJson(text);
    }
    var unescaped = text.replace(/\\u002F/gi, '/').replace(/\\u0026/gi, '&').replace(/\\\//g, '/').replace(/&amp;/g, '&');
    var re = /https?:\/\/[^\s"'<>\\`]+(?:\.mp4|\.m3u8|\.mpd|\/dlink)[^\s"'<>\\`]*/gi;
    var hits = unescaped.match(re);
    if (hits) {
      for (var i = 0; i < Math.min(hits.length, 10); i++) {
        pushItem(hits[i], document.title || 'Extracted Video', '', '', 0, '');
      }
    }
  }
  try {
    var ytPlayerResponseValue = window.ytInitialPlayerResponse;
    Object.defineProperty(window, 'ytInitialPlayerResponse', {
      configurable: true,
      get: function() { return ytPlayerResponseValue; },
      set: function(value) {
        ytPlayerResponseValue = value;
        emitYouTubePlayerObject(value);
      }
    });
    emitYouTubePlayerObject(ytPlayerResponseValue);
  } catch(e) {}
  window.__dmScanVideos = function() {
    if (window.__dmScanRunning) return;
    window.__dmScanRunning = true;
    try {
      if (window !== window.top && !document.querySelector('video, source')) return;
      var list = [];
      var embeds = [];
      var ogPoster = '';
      var metas = document.querySelectorAll('meta[property="og:image"], meta[name="twitter:image"]');
      if (metas.length > 0) ogPoster = resolveUrl(metas[0].getAttribute('content') || '');
      function scanRoot(root, baseHref) {
        if (!root || !root.querySelectorAll) return;
        var videos = root.querySelectorAll('video');
        for (var i = 0; i < videos.length; i++) {
          var v = videos[i];
          var src = resolveUrl(v.currentSrc || v.getAttribute('src') || v.getAttribute('data-src') || v.getAttribute('data-hls') || v.getAttribute('data-mp4'));
          if (!src) {
            var s = v.querySelector('source[src], source[data-src]');
            if (s) src = resolveUrl(s.getAttribute('src') || s.getAttribute('data-src'));
          }
          if (src) {
            var isBlob = src.indexOf('blob:') === 0;
            var idleBlob = isBlob && v.paused && (!v.currentTime || v.currentTime === 0) && (v.readyState || 0) < 2;
            var rect = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
            var tinyHidden = isBlob && rect && rect.width > 0 && rect.height > 0 && (rect.width < 40 || rect.height < 40);
            if (!idleBlob && !tinyHidden) {
              var res = (v.videoWidth > 0 && v.videoHeight > 0) ? (v.videoWidth + 'x' + v.videoHeight) : '';
              list.push({
                url: src,
                title: v.getAttribute('title') || document.title || 'Page Video',
                domIndex: i,
                isPaused: !!v.paused,
                resolution: res,
                durationSec: isFinite(v.duration) ? Math.floor(v.duration) : 0,
                thumbnailUrl: resolveUrl(v.getAttribute('poster') || '') || ogPoster,
                pageUrl: location.href
              });
            }
          }
          var setupRaw = v.getAttribute('data-setup');
          if (setupRaw) inspectTextPayload(setupRaw, '');
        }
        var frames = root.querySelectorAll('iframe[src]');
        for (var f = 0; f < frames.length; f++) {
          var fs = resolveUrl(frames[f].getAttribute('src'));
          if (fs && fs.indexOf('http') === 0) embeds.push(fs);
          try { if (frames[f].contentDocument) scanRoot(frames[f].contentDocument, fs); } catch(e) {}
        }
        var allEls = root.querySelectorAll('*');
        for (var k = 0; k < Math.min(allEls.length, 400); k++) {
          if (allEls[k].shadowRoot) scanRoot(allEls[k].shadowRoot, baseHref);
        }
      }
      scanRoot(document, location.href);
      var vidMetas = document.querySelectorAll('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"], meta[name="twitter:player:stream"]');
      for (var m = 0; m < vidMetas.length; m++) {
        pushItem(vidMetas[m].getAttribute('content'), document.title, 'Video', ogPoster, 0, '');
      }
      var lds = document.querySelectorAll('script[type="application/ld+json"]');
      for (var j = 0; j < lds.length; j++) inspectTextPayload(lds[j].textContent || '', '');
      try {
        if (typeof jwplayer === 'function') {
          var pl = jwplayer().getPlaylist && jwplayer().getPlaylist();
          if (pl) inspectTextPayload(JSON.stringify(pl), '');
        }
      } catch(e) {}
      if (window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.streamingData && window.DownloadManBridge.onYouTubePlayerJson) {
        window.DownloadManBridge.onYouTubePlayerJson(JSON.stringify({
          videoDetails: window.ytInitialPlayerResponse.videoDetails || {},
          streamingData: window.ytInitialPlayerResponse.streamingData
        }));
      }
      if (window.DownloadManBridge.onVideosScanned) {
        window.DownloadManBridge.onVideosScanned(JSON.stringify(list));
      }
      if (embeds.length > 0 && window.DownloadManBridge.onEmbedUrls) {
        window.DownloadManBridge.onEmbedUrls(JSON.stringify(embeds));
      }
      if (window.performance && performance.getEntriesByType) {
        var seenPerf = window.__dmPerfSeen || (window.__dmPerfSeen = Object.create(null));
        var entries = performance.getEntriesByType('resource');
        for (var r = 0; r < entries.length; r++) {
          var nm = entries[r].name || '';
          if (!nm || seenPerf[nm]) continue;
          var cls = classifyUrl(nm);
          if (cls) {
            seenPerf[nm] = 1;
            pushItem(nm, document.title, cls, ogPoster, 0, '');
          }
        }
      }
    } catch(e) {} finally {
      window.__dmScanRunning = false;
    }
  };
  var __dmQueueTimer = 0;
  function requestQueuedScan(delayMs) {
    clearTimeout(__dmQueueTimer);
    __dmQueueTimer = setTimeout(function() {
      if (window.__dmScanVideos) window.__dmScanVideos();
    }, delayMs || 450);
  }
  if (window.__dmMediaHooked) return;
  window.__dmMediaHooked = true;
  try {
    var origFetch = window.fetch;
    if (origFetch) {
      window.fetch = function(input, init) {
        var reqUrl = typeof input === 'string' ? input : (input && input.url) || '';
        return origFetch.apply(this, arguments).then(function(resp) {
          try {
            if (!resp || resp.type === 'opaque') return resp;
            var finalU = resp.url || reqUrl;
            var ct = (resp.headers && resp.headers.get && resp.headers.get('content-type') || '').toLowerCase();
            var cl = Number((resp.headers && resp.headers.get && resp.headers.get('content-length')) || 0);
            if (ct.indexOf('video/') === 0 || ct.indexOf('mpegurl') !== -1 || ct.indexOf('dash+xml') !== -1) {
              pushItem(finalU, document.title, ct.indexOf('mpegurl') !== -1 ? 'Stream' : 'Video', '', 0, '');
            } else if (resp.ok && resp.body && cl > 0 && cl <= 512000 && ct.indexOf('application/json') !== -1) {
              if (/graphql|clips|feed|reels|media|api\/v1|streaming|player|playlist|video|dlink/i.test(finalU)) {
                resp.clone().text().then(function(t) { inspectTextPayload(t, finalU); }).catch(function(){});
              }
            }
          } catch(e) {}
          return resp;
        });
      };
    }
  } catch(e) {}
  try {
    var origOpen = XMLHttpRequest.prototype.open;
    var origSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function(m, url) {
      this.__dmUrl = url;
      return origOpen.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function() {
      var xhr = this;
      xhr.addEventListener('load', function() {
        try {
          var u = xhr.responseURL || xhr.__dmUrl || '';
          var ct = (xhr.getResponseHeader && xhr.getResponseHeader('content-type') || '').toLowerCase();
          if (ct.indexOf('video/') === 0 || ct.indexOf('mpegurl') !== -1 || ct.indexOf('dash+xml') !== -1) {
            pushItem(u, document.title, ct.indexOf('mpegurl') !== -1 ? 'Stream' : 'Video', '', 0, '');
          }
          if ((xhr.responseType === '' || xhr.responseType === 'text') &&
              (ct.indexOf('json') !== -1 || ct.indexOf('mpegurl') !== -1) &&
              typeof xhr.responseText === 'string' && xhr.responseText.length <= 512000) {
            if (/graphql|clips|feed|reels|media|api\/v1|streaming|player|playlist|video|dlink|\.m3u8|\.mpd/i.test(u) ||
                xhr.responseText.indexOf('#EXTM3U') !== -1 ||
                xhr.responseText.indexOf('video_versions') !== -1 ||
                xhr.responseText.indexOf('video_url') !== -1) {
              inspectTextPayload(xhr.responseText, u);
            }
          }
        } catch(e) {}
      });
      return origSend.apply(this, arguments);
    };
  } catch(e) {}
  try {
    var desc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'src');
    if (desc && desc.set) {
      var origSet = desc.set;
      Object.defineProperty(HTMLMediaElement.prototype, 'src', {
        get: desc.get,
        set: function(val) {
          try { if (val) pushItem(String(val), document.title, '', '', 0, ''); } catch(e) {}
          return origSet.call(this, val);
        },
        configurable: true
      });
    }
  } catch(e) {}
  try {
    if (window.PerformanceObserver) {
      new PerformanceObserver(function(list) {
        var entries = list.getEntries();
        for (var i = 0; i < entries.length; i++) {
          var u = entries[i].name || '';
          if (classifyUrl(u)) pushItem(u, document.title, classifyUrl(u), '', 0, '');
        }
      }).observe({ entryTypes: ['resource'] });
    }
  } catch(e) {}
  try {
    if (navigator.requestMediaKeySystemAccess) {
      var origEme = navigator.requestMediaKeySystemAccess.bind(navigator);
      navigator.requestMediaKeySystemAccess = function(keySystem, configs) {
        try {
          if (keySystem && keySystem.indexOf('widevine') !== -1 && window.DownloadManBridge && window.DownloadManBridge.onDrmDetected) {
            window.DownloadManBridge.onDrmDetected(location.href);
          }
        } catch(e) {}
        return origEme(keySystem, configs);
      };
    }
  } catch(e) {}
  try {
    if (HTMLMediaElement.prototype.play) {
      var origMediaPlay = HTMLMediaElement.prototype.play;
      HTMLMediaElement.prototype.play = function() {
        requestQueuedScan(450);
        return origMediaPlay.apply(this, arguments);
      };
    }
  } catch(e) {}
  try {
    function scheduleTapRescans() {
      if (window !== window.top && !document.querySelector('video')) return;
      requestQueuedScan(480);
    }
    ['play', 'playing', 'loadedmetadata', 'canplay'].forEach(function(ev) {
      document.addEventListener(ev, function() {
        requestQueuedScan(480);
      }, true);
    });
    document.addEventListener('click', scheduleTapRescans, true);
    document.addEventListener('touchend', scheduleTapRescans, true);
    if (window.MutationObserver) {
      new MutationObserver(function(muts) {
        var relevant = false;
        for (var m = 0; m < muts.length && !relevant; m++) {
          var mt = muts[m];
          if (mt.type === 'attributes' && mt.target && (mt.target.tagName === 'VIDEO' || mt.target.tagName === 'SOURCE' || mt.target.tagName === 'IFRAME')) {
            relevant = true;
          } else if (mt.addedNodes && mt.addedNodes.length > 0) {
            for (var n = 0; n < mt.addedNodes.length; n++) {
              var nd = mt.addedNodes[n];
              if (nd && nd.nodeType === 1 && (nd.tagName === 'VIDEO' || nd.tagName === 'IFRAME' || (nd.querySelector && nd.querySelector('video,iframe')))) {
                relevant = true;
                break;
              }
            }
          }
        }
        if (relevant) {
          requestQueuedScan(500);
        }
      }).observe(document.documentElement || document, { childList: true, subtree: true, attributeFilter: ['src'] });
    }
  } catch(e) {}
  window.__dmScanVideos();
})();
"""

    const val SCAN_DOM_VIDEOS_JS = "(function(){if(window.__dmScanVideos)window.__dmScanVideos();})();"

    fun buildStopVideoJs(domIndex: Int, url: String): String {
        val escaped = url
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
        return """
(function() {
  var list = document.querySelectorAll('video');
  for (var i = 0; i < list.length; i++) {
    var v = list[i];
    var src = v.currentSrc || v.src || '';
    if (i === $domIndex || (src && src === '$escaped') || src.indexOf('blob:') === 0) {
      try {
        v.pause();
        v.removeAttribute('src');
        var sources = v.querySelectorAll('source');
        for (var s = 0; s < sources.length; s++) sources[s].removeAttribute('src');
        v.load();
      } catch(e) {}
    }
  }
  if (window.__dmScanVideos) window.__dmScanVideos();
})();
""".trimIndent()
    }
}
