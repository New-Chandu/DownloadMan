package com.chandyou.downloadman.core.crash

import com.chandyou.downloadman.core.browser.DetectedMediaItem
import com.chandyou.downloadman.service.VideoPlaybackUiState
import com.chandyou.downloadman.ui.browser.VideoPipController
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLoggerTest {
    @Test
    fun formatCrashReport_includesMetadataAndStackTrace() {
        val report = CrashLogger.formatCrashReport(
            appVersion = "1.0",
            androidRelease = "13",
            sdkInt = 33,
            deviceModel = "Google Pixel",
            threadName = "main",
            timestampMs = 1_700_000_000_000L,
            stackTrace = "java.lang.IllegalStateException: boom\n\tat com.example.App.run(App.kt:10)"
        )

        assertTrue(report.contains("App version: 1.0"))
        assertTrue(report.contains("Android: 13 (API 33)"))
        assertTrue(report.contains("Device: Google Pixel"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("java.lang.IllegalStateException: boom"))
    }

    @Test
    fun redactSensitive_scrubsQueryTokensAndBearerHeaders() {
        val raw = "Failed https://example.com/file?token=secret123&api_key=abc999 Bearer eyJhbGciOiJIUzI1NiJ9.xyz"
        val clean = CrashLogger.redactSensitive(raw)
        assertTrue(clean.contains("token=[REDACTED]"))
        assertTrue(clean.contains("api_key=[REDACTED]"))
        assertTrue(clean.contains("Bearer [REDACTED]"))
        org.junit.Assert.assertFalse(clean.contains("secret123"))
        org.junit.Assert.assertFalse(clean.contains("abc999"))
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
    }

    @Test
    fun videoPipController_onlyEntersWhenPlayingAndVisible_andStopsWhenClosed() {
        val dummy = DetectedMediaItem(
            url = "https://example.com/v.mp4",
            title = "Clip",
            sourceType = "Video",
            pageUrl = "https://example.com"
        )
        assertFalse(VideoPipController.shouldEnterOnUserLeave(VideoPlaybackUiState()))
        assertFalse(VideoPipController.shouldEnterOnUserLeave(VideoPlaybackUiState(item = dummy, isUiVisible = false, isPlaying = true)))
        assertFalse(VideoPipController.shouldEnterOnUserLeave(VideoPlaybackUiState(item = dummy, isUiVisible = true, isPlaying = false)))
        assertTrue(VideoPipController.shouldEnterOnUserLeave(VideoPlaybackUiState(item = dummy, isUiVisible = true, isPlaying = true)))

        assertTrue(VideoPipController.shouldStopOnPipExit(isActivityStarted = false, isFinishing = false))
        assertTrue(VideoPipController.shouldStopOnPipExit(isActivityStarted = true, isFinishing = true))
        assertFalse(VideoPipController.shouldStopOnPipExit(isActivityStarted = true, isFinishing = false))
    }
}
