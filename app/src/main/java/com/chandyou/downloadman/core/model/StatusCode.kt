package com.chandyou.downloadman.core.model

object StatusCode {
    const val STATUS_PENDING = 190
    const val STATUS_RUNNING = 192
    const val STATUS_FETCH_METADATA = 193
    const val STATUS_WAITING_TO_RETRY = 194
    const val STATUS_WAITING_FOR_NETWORK = 195
    const val STATUS_PAUSED = 197
    const val STATUS_STOPPED = 198
    const val STATUS_SUCCESS = 200
    const val STATUS_BAD_REQUEST = 400
    const val STATUS_CANNOT_RESUME = 489
    const val STATUS_CHECKSUM_ERROR = 490
    const val STATUS_UNKNOWN_ERROR = 491
    const val STATUS_FILE_ERROR = 492
    const val STATUS_UNHANDLED_REDIRECT = 493
    const val STATUS_UNHANDLED_HTTP_CODE = 494
    const val STATUS_HTTP_DATA_ERROR = 495
    const val STATUS_TOO_MANY_REDIRECTS = 497
    const val STATUS_INSUFFICIENT_SPACE_ERROR = 498

    const val HTTP_INTERNAL_ERROR = 500
    const val HTTP_UNAVAILABLE = 503

    fun isStatusSuccess(statusCode: Int): Boolean = statusCode in 200..299

    fun isStatusError(statusCode: Int): Boolean = statusCode in 400..599

    fun isStatusCompleted(statusCode: Int): Boolean =
        statusCode in 200..299 || statusCode in 400..599

    fun isStatusStoppedOrPaused(statusCode: Int): Boolean =
        statusCode == STATUS_PAUSED || statusCode == STATUS_STOPPED

    fun isStatusRetryable(statusCode: Int): Boolean = when (statusCode) {
        STATUS_HTTP_DATA_ERROR,
        HTTP_UNAVAILABLE,
        HTTP_INTERNAL_ERROR,
        STATUS_FILE_ERROR -> true
        else -> false
    }
}
