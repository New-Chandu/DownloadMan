package com.chandyou.downloadman.core.utils

import com.chandyou.downloadman.core.system.LocalFileStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class DownloadUtilsTest {

    private val storage = LocalFileStorage()

    @Test
    fun normalizeUrl_matchesAllCases() {
        val cases = listOf(
            Triple("example.org", "http://example.org", NormalizeUrlOptions()),
            Triple("example.org ", "http://example.org", NormalizeUrlOptions()),
            Triple("example.org.", "http://example.org", NormalizeUrlOptions()),
            Triple("example.org", "https://example.org", NormalizeUrlOptions(defaultProtocol = "https")),
            Triple("HTTP://example.org", "http://example.org", NormalizeUrlOptions()),
            Triple("//example.org", "http://example.org", NormalizeUrlOptions()),
            Triple("//example.org", "//example.org", NormalizeUrlOptions(normalizeProtocol = false)),
            Triple("//example.org:80", "//example.org", NormalizeUrlOptions(normalizeProtocol = false)),
            Triple("http://example.org:80", "http://example.org", NormalizeUrlOptions()),
            Triple("https://example.org:443", "https://example.org", NormalizeUrlOptions()),
            Triple("ftp://example.org:21", "ftp://example.org", NormalizeUrlOptions()),
            Triple("http://example.org:5000", "http://example.org:5000", NormalizeUrlOptions()),
            Triple("http://www.example.org", "http://www.example.org", NormalizeUrlOptions()),
            Triple("www.com", "http://www.com", NormalizeUrlOptions()),
            Triple("www.example.org", "http://www.example.org", NormalizeUrlOptions()),
            Triple("example.org/?foo=bar baz", "http://example.org/?foo=bar baz", NormalizeUrlOptions()),
            Triple("https://foo.com/https://bar.com", "https://foo.com/https:/bar.com", NormalizeUrlOptions()),
            Triple("http://example.org/?foo=bar*|<>:\"", "http://example.org/?foo=bar*|<>:\"", NormalizeUrlOptions()),
            Triple("http://example.org/?foo=bar*%7C%3C%3E%3A%22", "http://example.org/?foo=bar*%7C%3C%3E%3A%22", NormalizeUrlOptions()),
            Triple("xn--xample-hva.com", "http://êxample.com", NormalizeUrlOptions()),
            Triple("http://example.org/foo#bar", "http://example.org/foo#bar", NormalizeUrlOptions()),
            Triple("http://example.org/#/", "http://example.org/#/", NormalizeUrlOptions()),
            Triple("http://example.org/foo/bar/../baz", "http://example.org/foo/baz", NormalizeUrlOptions()),
            Triple("http://example.org/foo/bar/./baz", "http://example.org/foo/bar/baz", NormalizeUrlOptions()),
            Triple("test://example.org", "test://example.org", NormalizeUrlOptions()),
            Triple("http://example.org?foo1=http://example.org?foo2=bar2", "http://example.org/?foo1=http://example.org?foo2=bar2", NormalizeUrlOptions()),
            Triple("http://example.org////foo////bar", "http://example.org/foo/bar", NormalizeUrlOptions()),
            Triple("//example.org//foo", "//example.org/foo", NormalizeUrlOptions(normalizeProtocol = false)),
            Triple("http://example.org:8080///foo", "http://example.org:8080/foo", NormalizeUrlOptions())
        )
        cases.forEach { (input, expected, options) ->
            assertEquals("Failed for $input", expected, DownloadUtils.normalizeUrl(input, options))
        }
    }

    @Test
    fun parseContentRangeFullSize_handlesStandardAndInvalidValues() {
        assertEquals(100L, DownloadUtils.parseContentRangeFullSize("bytes 0-99/100"))
        assertEquals(100L, DownloadUtils.parseContentRangeFullSize("bytes 0-99/*"))
        assertEquals(100L, DownloadUtils.parseContentRangeFullSize("bytes */100"))
        assertEquals(-1L, DownloadUtils.parseContentRangeFullSize("bytes */*"))
        assertEquals(-1L, DownloadUtils.parseContentRangeFullSize(""))
        assertEquals(-1L, DownloadUtils.parseContentRangeFullSize("invalid"))
    }

    @Test
    fun getHttpFileName_parsesContentDispositionAndUrls() {
        assertEquals("downloadfile.bin", DownloadUtils.getHttpFileName(storage, "", "", null, null))

        for (cdType in DownloadUtils.CONTENT_DISPOSITION_TYPES) {
            assertEquals("filename.jpg", DownloadUtils.getHttpFileName(storage, "", "$cdType; filename=\"filename.jpg\"", null, null))
            assertEquals("file_name.jpg", DownloadUtils.getHttpFileName(storage, "", "$cdType; filename=\"file\\\"name.jpg\"", null, null))
            assertEquals("filename.jpg", DownloadUtils.getHttpFileName(storage, "", "$cdType; filename=filename.jpg; foo", null, null))
            assertEquals(
                "\uD83E\uDD8A + x.jpg",
                DownloadUtils.getHttpFileName(storage, "", "$cdType; filename=\"_.jpg\"; filename*=utf-8'en'%F0%9F%A6%8A%20+%20x.jpg", null, null)
            )
            assertEquals(
                "filename 的副本.jpg",
                DownloadUtils.getHttpFileName(storage, "", "$cdType;filename=\"_.jpg\";filename*=UTF-8''filename%20%E7%9A%84%E5%89%AF%E6%9C%AC.jpg", null, null)
            )
            assertEquals(
                "file' 'name.jpg",
                DownloadUtils.getHttpFileName(storage, "", "$cdType; filename=\"_.jpg\"; filename*=iso-8859-1'en'file%27%20%27name.jpg", null, null)
            )
            assertEquals("şıö.txt", DownloadUtils.getHttpFileName(storage, "", "$cdType; filename=\"%C5%9F%C4%B1%C3%B6.txt\"", null, null))
        }

        assertEquals("file.tar.gz", DownloadUtils.getHttpFileName(storage, "http://example.org/file.tar.gz", null, null, null))
        assertEquals("şıö.txt", DownloadUtils.getHttpFileName(storage, "http://example.org/%C5%9F%C4%B1%C3%B6.txt", null, null, null))
        assertEquals(
            "app-release.apk",
            DownloadUtils.getHttpFileName(
                storage,
                "https://objects.githubusercontent.com/github-production-release-asset/123",
                "attachment; size=6099827; filename=\"app-release.apk\"",
                null,
                "application/octet-stream"
            )
        )
        assertEquals(
            "DownloadMan.apk",
            DownloadUtils.getHttpFileName(
                storage,
                "https://github.com/org/repo/releases/download/v1/DownloadMan.apk",
                null,
                null,
                "application/octet-stream"
            )
        )
    }

    @Test
    fun digestUtils_computesAndValidatesHashes() {
        val unicodeStr = "ABCDEFGHIJKLMNOPQRSTUVWXYZ /0123456789\n" +
            "abcdefghijklmnopqrstuvwxyz £©µÀÆÖÞßéöÿ\n" +
            "–—‘“”„†•…‰™œŠŸž€ ΑΒΓΔΩαβγδω АБВГДабвгд\n" +
            "∀∂∈ℝ∧∪≡∞ ↑↗↨↻⇣ ┐┼╔╘░►☺♀ ﬁ\uFFFD⑀₂ἠḂӥẄɐː⍎אԱა"
        val md5Unicode = "cb1cdc92d0167e208f37b5f23516856c"
        val sha256Unicode = "ca8beee2cdc37fbca40d2f35864a60b36612dadb7a436f0518b44b9ec9e121b0"

        val binary = byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte())
        val md5Binary = "d1531b1622de54fe3a0187c3344600e9"
        val sha256Binary = "3bdbb4fe8397cd2b842430b39ccff01a8663c751945ef5e9a09e267fb8b1d359"

        assertEquals(sha256Unicode, DownloadUtils.makeSha256Hash(unicodeStr.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(sha256Binary, DownloadUtils.makeSha256Hash(binary))
        assertEquals(md5Unicode, DownloadUtils.makeMd5Hash(unicodeStr.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(md5Binary, DownloadUtils.makeMd5Hash(binary))

        assertTrue(DownloadUtils.isMd5Hash(md5Binary))
        assertFalse(DownloadUtils.isMd5Hash(sha256Binary))
        assertTrue(DownloadUtils.isSha256Hash(sha256Binary))
        assertFalse(DownloadUtils.isSha256Hash(md5Binary))
    }

    @Test
    fun isApkFile_detectsByMimeAndExtension() {
        assertTrue(DownloadUtils.isApkFile("app.apk", "application/octet-stream"))
        assertTrue(DownloadUtils.isApkFile("app.APK ", null))
        assertTrue(DownloadUtils.isApkFile("installer.bin", "application/vnd.android.package-archive"))
        assertFalse(DownloadUtils.isApkFile("archive.zip", "application/zip"))
        assertFalse(DownloadUtils.isApkFile("movie.mp4", "video/mp4"))
        assertFalse(DownloadUtils.isApkFile("notes.txt", "text/plain"))
    }
}
