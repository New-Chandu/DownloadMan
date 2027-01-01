package com.chandyou.downloadman.core.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.util.UUID

@Entity
data class DownloadInfo(
    @PrimaryKey
    val id: UUID = UUID.randomUUID(),
    val dirPath: String,
    val url: String,
    val fileName: String,
    val description: String? = null,
    val mimeType: String = "application/octet-stream",
    val totalBytes: Long = -1L,
    val numPieces: Int = MIN_PIECES,
    val statusCode: Int = StatusCode.STATUS_PENDING,
    val unmeteredConnectionsOnly: Boolean = false,
    val retry: Boolean = true,
    val partialSupport: Boolean = true,
    val statusMsg: String? = null,
    val dateAdded: Long = System.currentTimeMillis(),
    val hasMetadata: Boolean = false,
    val userAgent: String? = null,
    val numFailed: Int = 0,
    val retryAfter: Int = 0,
    val lastModify: Long = System.currentTimeMillis(),
    val checksum: String? = null,
    val uncompressArchive: Boolean = false
) {
    fun withValidatedNumPieces(piecesCount: Int): DownloadInfo {
        require(piecesCount > 0) { "Piece number can't be less or equal zero" }
        check(partialSupport || piecesCount == 1) { "The download doesn't support partial download" }
        check((totalBytes > 0 && totalBytes >= piecesCount) || (totalBytes <= 0 && piecesCount == 1)) {
            "The number of pieces can't be more than the number of total bytes"
        }
        return copy(numPieces = piecesCount)
    }

    fun makePieces(): List<DownloadPiece> {
        var pieceSize = -1L
        var lastPieceSize = -1L
        if (totalBytes != -1L) {
            pieceSize = totalBytes / numPieces
            lastPieceSize = pieceSize + totalBytes % numPieces
        }

        var curBytes = 0L
        return List(numPieces) { i ->
            val currentSize = if (i == numPieces - 1) lastPieceSize else pieceSize
            DownloadPiece(
                infoId = id,
                index = i,
                size = currentSize,
                curBytes = curBytes
            ).also {
                curBytes += currentSize
            }
        }
    }

    fun pieceStartPos(piece: DownloadPiece): Long {
        if (totalBytes <= 0) return 0L
        val pieceSize = totalBytes / numPieces
        return piece.index * pieceSize
    }

    fun pieceEndPos(piece: DownloadPiece): Long {
        if (piece.size <= 0) return -1L
        return pieceStartPos(piece) + piece.size - 1L
    }

    fun getDownloadedBytes(piece: DownloadPiece): Long = piece.curBytes - pieceStartPos(piece)

    companion object {
        const val MIN_PIECES = 1
        const val MAX_PIECES = 128
        const val MIN_RETRY_AFTER_SEC = 30L
        const val MAX_RETRY_AFTER_SEC = 24L * 60L * 60L
        const val HEADER_AUDIO_URL = "__DM_AUDIO_URL__"
    }
}

@Entity(
    primaryKeys = ["pieceIndex", "infoId"],
    indices = [Index(value = ["infoId"])],
    foreignKeys = [
        ForeignKey(
            entity = DownloadInfo::class,
            parentColumns = ["id"],
            childColumns = ["infoId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class DownloadPiece(
    val infoId: UUID,
    @ColumnInfo(name = "pieceIndex")
    val index: Int,
    val size: Long,
    val curBytes: Long,
    val statusCode: Int = StatusCode.STATUS_PENDING,
    val statusMsg: String? = null,
    val speed: Long = 0L
)

@Entity(
    tableName = "download_info_headers",
    indices = [Index(value = ["infoId"])],
    foreignKeys = [
        ForeignKey(
            entity = DownloadInfo::class,
            parentColumns = ["id"],
            childColumns = ["infoId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Header(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val infoId: UUID,
    val name: String,
    val value: String?
)

data class InfoAndPieces(
    @Embedded
    val info: DownloadInfo,
    @Relation(parentColumn = "id", entityColumn = "infoId")
    val pieces: List<DownloadPiece>
) {
    val downloadedBytes: Long
        get() = pieces.sumOf { info.getDownloadedBytes(it).coerceAtLeast(0L) }

    val totalSpeedBytesPerSec: Long
        get() = pieces.sumOf { it.speed.coerceAtLeast(0L) }

    val progressFraction: Float?
        get() = if (info.totalBytes > 0L) {
            (downloadedBytes.toFloat() / info.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

@Entity
data class UserAgent(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val userAgent: String,
    val readOnly: Boolean = false
)

@Entity
data class BrowserBookmark(
    @PrimaryKey
    val url: String,
    val name: String,
    val dateAdded: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "adblock_rules",
    indices = [Index(value = ["host", "ruleType", "pattern", "sourceId"], unique = true)]
)
data class AdblockRule(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val host: String,
    val ruleType: String,
    val pattern: String,
    val enabled: Boolean = true,
    val dateAdded: Long = System.currentTimeMillis(),
    val sourceId: Long = 0L
) {
    companion object {
        const val TYPE_DOMAIN = "DOMAIN"
        const val TYPE_URL = "URL"
        const val TYPE_ALLOW = "ALLOW"
        const val TYPE_CSS = "CSS"
        const val HOST_ALL = "*"
    }
}

@Entity(
    tableName = "adblock_sources",
    indices = [Index(value = ["url"], unique = true)]
)
data class AdblockSource(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    val ruleCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

@Entity(tableName = "browser_scripts")
data class BrowserScript(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val hostPattern: String = AdblockRule.HOST_ALL,
    val code: String,
    val enabled: Boolean = true
)

object DefaultUserAgents {
    val list: List<UserAgent> = listOf(
        UserAgent(userAgent = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36", readOnly = true),
        UserAgent(userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"),
        UserAgent(userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:121.0) Gecko/20100101 Firefox/121.0"),
        UserAgent(userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15")
    )
}
