package com.chandyou.downloadman.core.utils

import com.chandyou.downloadman.core.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserUrlResolveTest {

    @Test
    fun resolveBrowserInput_distinguishesUrlsDomainsAndSearchQueries() {
        assertEquals(
            "https://example.org/path",
            DownloadUtils.resolveBrowserInput("https://example.org/path", AppSettings.SEARCH_TEMPLATE)
        )
        assertEquals(
            "https://example.org",
            DownloadUtils.resolveBrowserInput("example.org", AppSettings.SEARCH_TEMPLATE)
        )
        assertEquals(
            "",
            DownloadUtils.resolveBrowserInput("file:///data/data/com.chandyou.downloadman/files/secret.html", AppSettings.SEARCH_TEMPLATE)
        )
        assertEquals(
            "",
            DownloadUtils.resolveBrowserInput("content://com.android.providers.media/item/1", AppSettings.SEARCH_TEMPLATE)
        )
        assertEquals(
            "",
            DownloadUtils.resolveBrowserInput("javascript://%0aalert(1)", AppSettings.SEARCH_TEMPLATE)
        )
        assertEquals(
            "https://search.brave.com/search?q=kotlin+coroutines+flow",
            DownloadUtils.resolveBrowserInput("kotlin coroutines flow", AppSettings.SEARCH_TEMPLATE)
        )
    }

    @Test
    fun allSearchEnginePresets_formatSearchQueriesCleanly() {
        assertEquals(7, AppSettings.SEARCH_ENGINES.size)
        val names = AppSettings.SEARCH_ENGINES.map { it.name }
        assertTrue(names.contains("Brave Search"))
        assertFalse(names.contains("Baidu"))
        assertFalse(names.contains("MetaGer"))
        assertFalse(names.contains("Oscobo"))
        assertFalse(names.contains("Startpage"))
        assertFalse(names.contains("Perplexity"))
        assertFalse(names.contains("Qwant"))
        assertFalse(names.contains("Yahoo"))
        AppSettings.SEARCH_ENGINES.forEach { preset ->
            val url = DownloadUtils.resolveBrowserInput("android compose", preset.urlTemplate)
            assertTrue("${preset.name} URL malformed: $url", url.startsWith("https://"))
            assertFalse("${preset.name} unreplaced placeholder: $url", url.contains("{searchTerms}"))
            assertTrue("${preset.name} missing encoded query: $url", url.contains("android+compose"))
        }
    }

    @Test
    fun resolveBrowserInput_extractsUrlFromDirtyClipboardShareText() {
        val googleTemplate = AppSettings.SEARCH_ENGINES.first { it.name == "Google" }.urlTemplate
        assertEquals(
            "https://example.com/watch?v=123",
            DownloadUtils.resolveBrowserInput(
                "Watch this video\n\u200B https://example.com/watch?v=123 \uFEFF\n",
                googleTemplate
            )
        )
        assertEquals(
            "https://1024terabox.com/s/1abcXYZ",
            DownloadUtils.resolveBrowserInput(
                "Check out this file: https://1024terabox.com/s/1abcXYZ",
                googleTemplate
            )
        )
        assertEquals(
            "https://1024terabox.com/s/1abcXYZ",
            DownloadUtils.resolveBrowserInput(
                "TeraBox\nLink: https://1024terabox.com/s/1abcXYZ (shared).",
                googleTemplate
            )
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
            DownloadUtils.resolveBrowserInput(
                "\"https://en.wikipedia.org/wiki/Kotlin_(programming_language)\"",
                googleTemplate
            )
        )
        assertEquals(
            "https://example.org",
            DownloadUtils.resolveBrowserInput(
                "<https://example.org>",
                googleTemplate
            )
        )
        assertEquals(
            "https://google.com/search?ie=UTF-8&source=android-browser&q=check+this+out",
            DownloadUtils.resolveBrowserInput(
                "  check this out  ",
                googleTemplate
            )
        )
    }

    @Test
    fun resolveBrowserInput_handlesUnicodeSpacesAndLocalHosts() {
        val googleTemplate = AppSettings.SEARCH_ENGINES.first { it.name == "Google" }.urlTemplate
        assertEquals(
            "https://example.com/video?id=9",
            DownloadUtils.resolveBrowserInput(
                "\u00A0https://example.com/video?id=9\u2060",
                googleTemplate
            )
        )
        assertEquals(
            "http://localhost:8080/app",
            DownloadUtils.resolveBrowserInput(
                "localhost:8080/app",
                googleTemplate
            )
        )
        assertEquals(
            "http://127.0.0.1:3000",
            DownloadUtils.resolveBrowserInput(
                "127.0.0.1:3000",
                googleTemplate
            )
        )
        assertEquals(
            "",
            DownloadUtils.resolveBrowserInput(
                "ftp://example.com/file.zip",
                googleTemplate
            )
        )
    }

    @Test
    fun isStartOrSearchPage_distinguishesHomepageSearchAndRealSites() {
        val start = "https://duckduckgo.com"
        val tpl = "https://duckduckgo.com/?q={searchTerms}"
        assertTrue(DownloadUtils.isStartOrSearchPage("", start, tpl))
        assertTrue(DownloadUtils.isStartOrSearchPage("about:blank", start, tpl))
        assertTrue(DownloadUtils.isStartOrSearchPage("https://duckduckgo.com/", start, tpl))
        assertTrue(DownloadUtils.isStartOrSearchPage("https://duckduckgo.com/?q=kotlin", start, tpl))
        assertFalse(DownloadUtils.isStartOrSearchPage("https://example.org/watch?v=1", start, tpl))
        assertFalse(DownloadUtils.isStartOrSearchPage("https://www.youtube.com/watch?v=abc", start, tpl))
    }
}
