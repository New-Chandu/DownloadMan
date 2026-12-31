package com.chandyou.downloadman.ui.main

import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class DownloadFilterSortTest {

    private fun makeItem(
        name: String,
        mime: String = "application/octet-stream",
        size: Long = 100L,
        status: Int = StatusCode.STATUS_PENDING,
        dateAdded: Long = 1_700_000_000_000L,
        description: String? = null
    ): InfoAndPieces {
        val info = DownloadInfo(
            dirPath = "file:///tmp",
            url = "https://example.com/$name",
            fileName = name,
            mimeType = mime,
            totalBytes = size,
            statusCode = status,
            dateAdded = dateAdded,
            description = description
        )
        return InfoAndPieces(info, info.makePieces())
    }

    @Test
    fun tabs_separateQueuedAndCompletedDownloads() {
        val items = listOf(
            makeItem("running.zip", status = StatusCode.STATUS_RUNNING),
            makeItem("paused.zip", status = StatusCode.STATUS_PAUSED),
            makeItem("done.zip", status = StatusCode.STATUS_SUCCESS),
            makeItem("failed.zip", status = StatusCode.STATUS_HTTP_DATA_ERROR)
        )

        val queued = filterAndSortDownloads(items, DownloadTab.QUEUED, DownloadFilterState())
        val finished = filterAndSortDownloads(items, DownloadTab.FINISHED, DownloadFilterState())

        assertEquals(listOf("failed.zip", "paused.zip", "running.zip"), queued.map { it.info.fileName }.sorted())
        assertEquals(listOf("done.zip"), finished.map { it.info.fileName }.sorted())
    }

    @Test
    fun filters_applyCategoryStatusDateAndSearchQuery() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayMs = nowCal.timeInMillis
        val twoDaysAgoMs = todayMs - 2L * 24L * 60L * 60L * 1000L

        val items = listOf(
            makeItem("movie.mp4", mime = "video/mp4", status = StatusCode.STATUS_RUNNING, dateAdded = todayMs),
            makeItem("clip.mp4", mime = "video/mp4", status = StatusCode.STATUS_PAUSED, dateAdded = todayMs),
            makeItem("old.mp4", mime = "video/mp4", status = StatusCode.STATUS_RUNNING, dateAdded = twoDaysAgoMs),
            makeItem("pic.png", mime = "image/png", status = StatusCode.STATUS_RUNNING, dateAdded = todayMs)
        )

        val result = filterAndSortDownloads(
            items = items,
            tab = DownloadTab.QUEUED,
            filter = DownloadFilterState(
                query = "mov",
                category = CategoryFilter.VIDEO,
                status = StatusFilter.RUNNING,
                date = DateFilter.TODAY
            ),
            nowMillis = todayMs
        )
        assertEquals(listOf("movie.mp4"), result.map { it.info.fileName })
    }

    @Test
    fun sorting_sortsByNameAndSize() {
        val items = listOf(
            makeItem("b.bin", size = 300L, status = StatusCode.STATUS_SUCCESS),
            makeItem("a.bin", size = 100L, status = StatusCode.STATUS_SUCCESS),
            makeItem("c.bin", size = 200L, status = StatusCode.STATUS_SUCCESS)
        )

        val byNameAsc = filterAndSortDownloads(
            items,
            DownloadTab.FINISHED,
            DownloadFilterState(sort = DownloadSort(SortColumn.NAME, SortDirection.ASC))
        )
        assertEquals(listOf("a.bin", "b.bin", "c.bin"), byNameAsc.map { it.info.fileName })

        val bySizeDesc = filterAndSortDownloads(
            items,
            DownloadTab.FINISHED,
            DownloadFilterState(sort = DownloadSort(SortColumn.SIZE, SortDirection.DESC))
        )
        assertEquals(listOf("b.bin", "c.bin", "a.bin"), bySizeDesc.map { it.info.fileName })
    }
}
