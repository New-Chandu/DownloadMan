package com.chandyou.downloadman.ui.details

import com.chandyou.downloadman.core.utils.DownloadUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadDetailsTest {

    @Test
    fun computeStorageBreakdown_returnsExactFractionsAndClampsBounds() {
        assertNull(computeStorageBreakdown(-1L, 100L, 10L))
        assertNull(computeStorageBreakdown(1000L, -1L, 10L))

        val breakdown = computeStorageBreakdown(
            totalStorageBytes = 100_000L,
            freeStorageBytes = 40_000L,
            downloadBytes = 5_000L
        )
        assertNotNull(breakdown)
        assertEquals(55_000L, breakdown!!.occupiedBytes)
        assertEquals(5_000L, breakdown.downloadBytes)
        assertEquals(40_000L, breakdown.freeBytes)
        assertEquals(0.55f, breakdown.occupiedFraction, 0.001f)
        assertEquals(0.05f, breakdown.downloadFraction, 0.001f)
    }

    @Test
    fun detailsUiState_defaultsSpeedAndComputesEta() {
        val state = DownloadDetailsUiState(
            downloadedBytes = 250_000L,
            speedBytesPerSec = 50_000L
        )
        assertEquals(50_000L, state.speedBytesPerSec)
        assertEquals(15L, DownloadUtils.calcEtaSeconds(1_000_000L, state.downloadedBytes, state.speedBytesPerSec))
        assertEquals(-1L, DownloadUtils.calcEtaSeconds(-1L, state.downloadedBytes, state.speedBytesPerSec))
        assertEquals(-1L, DownloadUtils.calcEtaSeconds(1_000_000L, state.downloadedBytes, 0L))
    }
}
