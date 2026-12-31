package com.chandyou.downloadman.ui.main

import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.StatusCode
import com.chandyou.downloadman.core.utils.DownloadUtils
import com.chandyou.downloadman.core.utils.MimeCategory
import java.util.Calendar

enum class DownloadTab { QUEUED, FINISHED }

enum class CategoryFilter(val mimeCategory: MimeCategory?) {
    ALL(null),
    OTHER(MimeCategory.OTHER),
    DOCUMENT(MimeCategory.DOCUMENT),
    IMAGE(MimeCategory.IMAGE),
    VIDEO(MimeCategory.VIDEO),
    APK(MimeCategory.APK),
    AUDIO(MimeCategory.AUDIO),
    ARCHIVE(MimeCategory.ARCHIVE)
}

enum class StatusFilter { ALL, RUNNING, STOPPED }

enum class DateFilter { ALL, TODAY, YESTERDAY, WEEK, MONTH, YEAR }

enum class SortColumn { NONE, NAME, SIZE, DATE_ADDED, CATEGORY }

enum class SortDirection { ASC, DESC }

data class DownloadSort(
    val column: SortColumn = SortColumn.DATE_ADDED,
    val direction: SortDirection = SortDirection.DESC
)

data class DownloadFilterState(
    val query: String = "",
    val category: CategoryFilter = CategoryFilter.ALL,
    val status: StatusFilter = StatusFilter.ALL,
    val date: DateFilter = DateFilter.ALL,
    val sort: DownloadSort = DownloadSort()
) {
    val hasActiveFilters: Boolean
        get() = category != CategoryFilter.ALL || status != StatusFilter.ALL || date != DateFilter.ALL
}

fun filterAndSortDownloads(
    items: List<InfoAndPieces>,
    tab: DownloadTab,
    filter: DownloadFilterState,
    nowMillis: Long = System.currentTimeMillis()
): List<InfoAndPieces> {
    val query = filter.query.trim()
    val dateRange = if (filter.date == DateFilter.ALL) null else dateBounds(filter.date, nowMillis)
    val filtered = items.filter { item ->
        val info = item.info
        val matchesTab = when (tab) {
            DownloadTab.QUEUED -> !StatusCode.isStatusSuccess(info.statusCode)
            DownloadTab.FINISHED -> StatusCode.isStatusSuccess(info.statusCode)
        }
        val matchesCategory = filter.category.mimeCategory == null ||
            DownloadUtils.getMimeCategory(info.mimeType) == filter.category.mimeCategory
        val matchesStatus = when (filter.status) {
            StatusFilter.ALL -> true
            StatusFilter.RUNNING -> info.statusCode == StatusCode.STATUS_RUNNING ||
                info.statusCode == StatusCode.STATUS_FETCH_METADATA
            StatusFilter.STOPPED -> StatusCode.isStatusStoppedOrPaused(info.statusCode)
        }
        val matchesDate = dateRange == null || info.dateAdded in dateRange
        val matchesQuery = query.isEmpty() ||
            info.fileName.contains(query, ignoreCase = true) ||
            (info.description?.contains(query, ignoreCase = true) == true)

        matchesTab && matchesCategory && matchesStatus && matchesDate && matchesQuery
    }

    if (filter.sort.column == SortColumn.NONE) return filtered

    val baseComparator = Comparator<InfoAndPieces> { a, b ->
        when (filter.sort.column) {
            SortColumn.NONE -> 0
            SortColumn.NAME -> a.info.fileName.compareTo(b.info.fileName, ignoreCase = true)
            SortColumn.SIZE -> a.info.totalBytes.compareTo(b.info.totalBytes)
            SortColumn.DATE_ADDED -> a.info.dateAdded.compareTo(b.info.dateAdded)
            SortColumn.CATEGORY -> a.info.mimeType.compareTo(b.info.mimeType, ignoreCase = true)
        }
    }
    return filtered.sortedWith(
        if (filter.sort.direction == SortDirection.ASC) baseComparator else baseComparator.reversed()
    )
}

private fun dateBounds(filter: DateFilter, nowMillis: Long): LongRange {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return when (filter) {
        DateFilter.ALL -> Long.MIN_VALUE..Long.MAX_VALUE
        DateFilter.TODAY -> {
            val start = startOfDay(cal)
            start..(start + DAY_MS - 1L)
        }
        DateFilter.YESTERDAY -> {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val start = startOfDay(cal)
            start..(start + DAY_MS - 1L)
        }
        DateFilter.WEEK -> {
            cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
            val start = startOfDay(cal)
            cal.add(Calendar.DAY_OF_YEAR, 7)
            start..(cal.timeInMillis - 1L)
        }
        DateFilter.MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            val start = startOfDay(cal)
            cal.add(Calendar.MONTH, 1)
            start..(cal.timeInMillis - 1L)
        }
        DateFilter.YEAR -> {
            cal.set(Calendar.DAY_OF_YEAR, 1)
            val start = startOfDay(cal)
            cal.add(Calendar.YEAR, 1)
            start..(cal.timeInMillis - 1L)
        }
    }
}

private fun startOfDay(cal: Calendar): Long {
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private const val DAY_MS = 24L * 60L * 60L * 1000L
