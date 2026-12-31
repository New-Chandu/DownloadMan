package com.chandyou.downloadman.ui.browser

import com.chandyou.downloadman.core.browser.DetectedMediaItem
import com.chandyou.downloadman.core.browser.MediaVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTabsTest {

    @Test
    fun tabsLifecycle_createSwitchAndCloseMaintainsNonEmptyActiveTab() {
        var state = BrowserTabReducer.initial("https://duckduckgo.com")
        val firstId = state.activeTabId
        assertEquals(1, state.tabs.size)

        state = BrowserTabReducer.newTab(state, "https://duckduckgo.com", targetUrl = "https://example.org", select = true)
        val secondId = state.activeTabId
        assertEquals(2, state.tabs.size)
        assertEquals("https://example.org", state.activeTab?.url)

        state = BrowserTabReducer.selectTab(state, firstId)
        assertEquals(firstId, state.activeTabId)

        // Closing the active tab moves selection to neighbor.
        state = BrowserTabReducer.closeTab(state, firstId, "https://duckduckgo.com")
        assertEquals(1, state.tabs.size)
        assertEquals(secondId, state.activeTabId)

        // Closing the last tab creates a clean replacement start-page tab.
        state = BrowserTabReducer.closeTab(state, secondId, "https://duckduckgo.com")
        assertEquals(1, state.tabs.size)
        assertEquals("https://duckduckgo.com", state.activeTab?.url)
    }

    @Test
    fun tabGroups_createAssignRenameCollapseAndDelete() {
        var state = BrowserTabReducer.initial("https://duckduckgo.com")
        val firstId = state.activeTabId

        val (withGroup, groupId) = BrowserTabReducer.createGroup(state, "Research", initialTabId = firstId)
        assertNotNull(groupId)
        state = withGroup
        assertEquals(groupId, state.tabs.first().groupId)

        state = BrowserTabReducer.newTab(state, "https://duckduckgo.com", targetUrl = "https://kotlinlang.org", groupId = groupId)
        assertEquals(2, state.tabs.count { it.groupId == groupId })

        state = BrowserTabReducer.renameGroup(state, groupId!!, "Docs")
        assertEquals("Docs", state.groups.first().name)

        state = BrowserTabReducer.toggleGroupCollapsed(state, groupId)
        assertTrue(state.groups.first().collapsed)

        // Delete group keeping tabs ungroups them.
        state = BrowserTabReducer.deleteGroup(state, groupId, closeTabs = false, startPageUrl = "https://duckduckgo.com")
        assertTrue(state.groups.isEmpty())
        assertEquals(2, state.tabs.size)
        assertNull(state.tabs[0].groupId)
        assertNull(state.tabs[1].groupId)

        // Delete group with closeTabs = true removes only that group's tabs.
        val (withGroup2, group2Id) = BrowserTabReducer.createGroup(state, "Temp", initialTabId = state.tabs[1].id)
        state = BrowserTabReducer.deleteGroup(withGroup2, group2Id!!, closeTabs = true, startPageUrl = "https://duckduckgo.com")
        assertEquals(1, state.tabs.size)
        assertEquals(firstId, state.tabs.first().id)
    }

    @Test
    fun openChildTabFrom_autoGroupsUngroupedSourceAndReusesExistingGroup() {
        var state = BrowserTabReducer.initial("https://duckduckgo.com")
        val rootId = state.activeTabId
        assertNull(state.activeTab?.groupId)

        // Opening a child from an ungrouped tab auto-creates a group containing both tabs.
        state = BrowserTabReducer.openChildTabFrom(state, rootId, "https://duckduckgo.com", targetUrl = "https://example.org")
        assertEquals(1, state.groups.size)
        val groupId = state.groups.first().id
        assertEquals(2, state.tabs.size)
        assertEquals(groupId, state.tabs[0].groupId)
        assertEquals(groupId, state.tabs[1].groupId)
        assertEquals(state.tabs[1].id, state.activeTabId)

        // Opening another child from the grouped tab joins the exact same group.
        state = BrowserTabReducer.openChildTabFrom(state, state.activeTabId, "https://duckduckgo.com", targetUrl = "https://kotlinlang.org")
        assertEquals(1, state.groups.size)
        assertEquals(3, state.tabs.count { it.groupId == groupId })
    }

    @Test
    fun groupTabsTogether_createsGroupAndJoinsExistingGroup() {
        var state = BrowserTabReducer.initial("about:blank")
        state = BrowserTabReducer.newTab(state, "about:blank", targetUrl = "https://a.example", select = false)
        state = BrowserTabReducer.newTab(state, "about:blank", targetUrl = "https://b.example", select = false)
        val tab0 = state.tabs[0].id
        val tab1 = state.tabs[1].id
        val tab2 = state.tabs[2].id

        val (grouped, groupId) = BrowserTabReducer.groupTabsTogether(state, tab0, tab1)
        assertEquals(1, grouped.groups.size)
        assertEquals(groupId, grouped.tabs[0].groupId)
        assertEquals(groupId, grouped.tabs[1].groupId)

        val (joined, joinedId) = BrowserTabReducer.groupTabsTogether(grouped, tab2, tab0)
        assertEquals(groupId, joinedId)
        assertEquals(1, joined.groups.size)
        assertEquals(3, joined.tabs.count { it.groupId == groupId })
    }

    @Test
    fun detectedMedia_mergesDualTrackVariantsHeadersAndResetsOnNavigation() {
        var list = BrowserTabReducer.mergeDetectedMedia(
            emptyList(),
            DetectedMediaItem("https://cdn.example.com/seg01.ts?rn=1", "seg01.ts", "Segment")
        )
        assertEquals(1, list.size)

        list = BrowserTabReducer.mergeDetectedMedia(
            list,
            DetectedMediaItem("https://cdn.example.com/seg02.ts?rn=2", "seg02.ts", "Segment")
        )
        assertEquals(1, list.size)

        var terabox = BrowserTabReducer.mergeDetectedMedia(
            emptyList(),
            DetectedMediaItem(
                "https://www.terabox.com/api/streaming?uk=7&start=0&end=30",
                "Movie",
                "Segment"
            )
        )
        assertEquals(1, terabox.size)
        assertEquals("Stream", terabox.first().sourceType)
        assertEquals("https://www.terabox.com/api/streaming?uk=7", terabox.first().url)
        terabox = BrowserTabReducer.mergeDetectedMedia(
            terabox,
            DetectedMediaItem(
                "https://www.terabox.com/api/streaming?uk=7&start=30&end=60",
                "Movie",
                "Segment"
            )
        )
        assertEquals(1, terabox.size)

        list = BrowserTabReducer.mergeDetectedMedia(
            list,
            DetectedMediaItem(
                url = "https://cdn.example.com/master.m3u8?rn=2",
                title = "Movie",
                sourceType = "Stream",
                capturedHeaders = mapOf("Referer" to "https://site.example/")
            )
        )
        assertEquals(1, list.size)
        assertEquals("Stream", list.first().sourceType)
        assertEquals("https://site.example/", list.first().capturedHeaders["Referer"])

        list = BrowserTabReducer.mergeDetectedMedia(
            list,
            DetectedMediaItem("https://cdn.example.com/seg03.ts?rn=3", "seg03.ts", "Segment")
        )
        assertEquals(1, list.size)

        list = BrowserTabReducer.mergeDetectedMedia(
            list,
            DetectedMediaItem(
                url = "https://cdn.example.com/master.m3u8?rn=9",
                title = "Movie HD",
                sourceType = "Stream",
                variants = listOf(MediaVariant("1080p", "https://cdn.example.com/1080.m3u8", 3_000_000L)),
                capturedHeaders = mapOf("Origin" to "https://site.example")
            )
        )
        assertEquals(1, list.size)
        assertEquals(1, list.first().variants.size)
        assertTrue(list.first().capturedHeaders.containsKey("Referer"))
        assertTrue(list.first().capturedHeaders.containsKey("Origin"))

        var state = BrowserTabReducer.initial("https://m.youtube.com/watch?v=first")
        val tabId = state.activeTabId
        state = BrowserTabReducer.updateTab(state, tabId) { it.copy(detectedMedia = list) }
        state = BrowserTabReducer.resetMediaForNavigation(state, tabId, "https://m.youtube.com/watch?v=second")
        assertTrue(state.activeTab!!.detectedMedia.isEmpty())
    }

    @Test
    fun detectedMedia_collapsesMultipleFeedBlobsIntoSingleActiveSlot() {
        var feed = BrowserTabReducer.mergeDetectedMedia(
            emptyList(),
            DetectedMediaItem("blob:https://www.instagram.com/reel-1", "Reel 1", "Playing Video", isPaused = true)
        )
        feed = BrowserTabReducer.mergeDetectedMedia(
            feed,
            DetectedMediaItem("blob:https://www.instagram.com/reel-2", "Reel 2", "Playing Video", isPaused = false)
        )
        assertEquals(1, feed.size)
        assertEquals("blob:https://www.instagram.com/reel-2", feed.first().url)

        // Ignored paused blob does not overwrite an actively playing blob slot.
        feed = BrowserTabReducer.mergeDetectedMedia(
            feed,
            DetectedMediaItem("blob:https://www.instagram.com/reel-3", "Reel 3", "Playing Video", isPaused = true)
        )
        assertEquals(1, feed.size)
        assertEquals("blob:https://www.instagram.com/reel-2", feed.first().url)
    }

    @Test
    fun detectedMedia_collapsesTeraBoxMultiQualityStreamsIntoSingleItemWithVariants() {
        var list = BrowserTabReducer.mergeDetectedMedia(
            emptyList(),
            DetectedMediaItem("https://www.terabox.com/api/streaming?uk=7&fid=999&type=M3U8_AUTO_480", "Clip", "Stream")
        )
        list = BrowserTabReducer.mergeDetectedMedia(
            list,
            DetectedMediaItem("https://www.terabox.com/api/streaming?uk=7&fid=999&type=M3U8_AUTO_720", "Clip", "Stream")
        )
        assertEquals(1, list.size)
        assertEquals(2, list.first().variants.size)
        assertEquals("720p", list.first().qualityLabel)
        assertEquals("720p", list.first().variants.first().label)
    }

    @Test
    fun groupColorsReopenAndHttpsUpgrade_workCleanly() {
        var state = BrowserTabReducer.initial("https://example.com")
        val normalId = state.activeTabId

        // Create and close a regular tab -> recorded & reopenable
        state = BrowserTabReducer.newTab(state, "https://example.com", "https://kotlinlang.org")
        val kotlinId = state.activeTabId
        state = BrowserTabReducer.closeTab(state, kotlinId, "https://example.com")
        assertEquals(1, state.recentlyClosedTabs.size)
        val (reopenedState, reopenedId) = BrowserTabReducer.reopenLastClosedTab(state)
        state = reopenedState
        assertTrue(reopenedId != null)
        assertEquals("https://kotlinlang.org", state.activeTab!!.url)
        assertTrue(state.recentlyClosedTabs.isEmpty())

        // Tab group color & multi-assign
        val (withGroup, gid) = BrowserTabReducer.createGroup(state, "Research", normalId)
        assertTrue(gid != null)
        var grouped = BrowserTabReducer.setGroupColor(withGroup, gid!!, 0xFF10B981L)
        assertEquals(0xFF10B981L, grouped.groups.first { it.id == gid }.colorArgb)
        grouped = BrowserTabReducer.assignTabsToGroup(grouped, setOf(normalId, reopenedId!!), gid)
        assertEquals(2, grouped.tabs.count { it.groupId == gid })

        // HTTPS upgrade target helper
        assertEquals(
            "https://news.example.com/item?id=1",
            resolveHttpsUpgradeTarget("http://news.example.com/item?id=1", httpsOnly = true, exceptionsHosts = emptySet(), alreadyAttemptedForUrl = false)
        )
        assertEquals(
            null,
            resolveHttpsUpgradeTarget("http://news.example.com/item?id=1", httpsOnly = true, exceptionsHosts = setOf("news.example.com"), alreadyAttemptedForUrl = false)
        )
        assertEquals(
            null,
            resolveHttpsUpgradeTarget("http://192.168.1.5:8080/", httpsOnly = true, exceptionsHosts = emptySet(), alreadyAttemptedForUrl = false)
        )
    }

    @Test
    fun withoutHostOverrides_clearsOnlyTargetHostAndPreservesOtherSites() {
        val initial = com.chandyou.downloadman.core.settings.AppSettings(
            sitePermissions = mapOf(
                com.chandyou.downloadman.core.settings.AppSettings.permissionKey("example.com", com.chandyou.downloadman.core.settings.SitePermissionType.CAMERA) to com.chandyou.downloadman.core.settings.SitePermissionDecision.ALLOW,
                com.chandyou.downloadman.core.settings.AppSettings.permissionKey("other.com", com.chandyou.downloadman.core.settings.SitePermissionType.CAMERA) to com.chandyou.downloadman.core.settings.SitePermissionDecision.BLOCK
            ),
            siteTextZoomByHost = mapOf("example.com" to 125, "other.com" to 110),
            adblockPausedHosts = setOf("example.com", "other.com"),
            sitePopupBlockedHosts = setOf("example.com"),
            siteDarkModeEnabledHosts = setOf("example.com", "other.com"),
            spoofDesktopHosts = setOf("example.com"),
            timerSkipperHosts = setOf("example.com"),
            httpsExceptionsHosts = setOf("example.com", "other.com")
        )
        val cleared = initial.withoutHostOverrides("www.Example.com")
        assertEquals(
            com.chandyou.downloadman.core.settings.SitePermissionDecision.ASK,
            cleared.permissionForHost("example.com", com.chandyou.downloadman.core.settings.SitePermissionType.CAMERA)
        )
        assertEquals(
            com.chandyou.downloadman.core.settings.SitePermissionDecision.BLOCK,
            cleared.permissionForHost("other.com", com.chandyou.downloadman.core.settings.SitePermissionType.CAMERA)
        )
        assertNull(cleared.siteTextZoomByHost["example.com"])
        assertEquals(110, cleared.siteTextZoomByHost["other.com"])
        assertEquals(setOf("other.com"), cleared.adblockPausedHosts)
        assertTrue(cleared.sitePopupBlockedHosts.isEmpty())
        assertEquals(setOf("other.com"), cleared.siteDarkModeEnabledHosts)
        assertTrue(cleared.spoofDesktopHosts.isEmpty())
        assertTrue(cleared.timerSkipperHosts.isEmpty())
        assertEquals(setOf("other.com"), cleared.httpsExceptionsHosts)
    }
}
