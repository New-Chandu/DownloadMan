package com.chandyou.downloadman.core.archive

import com.chandyou.downloadman.core.system.DownloadFileStorage
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object ArchiveExtractor {
    const val MAX_ENTRIES = 10_000
    const val MAX_ENTRY_BYTES = 512L * 1024L * 1024L
    const val MAX_TOTAL_BYTES = 2L * 1024L * 1024L * 1024L
    const val MAX_COMPRESSION_RATIO = 100L

    fun sanitizeZipEntryPath(entryName: String): List<String>? {
        val normalized = entryName.replace('\\', '/').trim('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty()) return null
        if (segments.any { it == ".." || it.contains(':') }) return null
        return segments
    }

    fun extractZip(
        storage: DownloadFileStorage,
        zipFilePath: String,
        archiveFileName: String,
        destDirPath: String,
        maxEntries: Int = MAX_ENTRIES,
        maxEntryBytes: Long = MAX_ENTRY_BYTES,
        maxTotalBytes: Long = MAX_TOTAL_BYTES
    ): String {
        val stem = archiveFileName.substringBeforeLast('.').ifBlank { "archive" }
        val extractDir = storage.makeUniqueSubDir(destDirPath, stem)
        var entryCount = 0
        var totalBytes = 0L
        ZipInputStream(BufferedInputStream(storage.openInputStream(zipFilePath))).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                try {
                    entryCount++
                    if (entryCount > maxEntries) {
                        throw IllegalStateException("Archive exceeds maximum entry limit ($maxEntries)")
                    }
                    if (!entry.isDirectory) {
                        val segments = sanitizeZipEntryPath(entry.name) ?: continue
                        val compressedSize = entry.compressedSize
                        val bounded = BoundedZipEntryInputStream(
                            delegate = zis,
                            maxEntryBytes = maxEntryBytes,
                            remainingTotalBytes = (maxTotalBytes - totalBytes).coerceAtLeast(0L),
                            compressedSizeHint = compressedSize
                        )
                        storage.writeExtractedEntry(extractDir, segments, bounded)
                        totalBytes += bounded.bytesRead
                    }
                } finally {
                    zis.closeEntry()
                }
            }
        }
        return extractDir
    }

    private class BoundedZipEntryInputStream(
        delegate: InputStream,
        private val maxEntryBytes: Long,
        private val remainingTotalBytes: Long,
        private val compressedSizeHint: Long
    ) : FilterInputStream(delegate) {
        var bytesRead: Long = 0L
            private set

        private fun checkLimits(delta: Int) {
            if (delta <= 0) return
            bytesRead += delta
            if (bytesRead > maxEntryBytes) {
                throw IllegalStateException("Archive entry exceeds size limit")
            }
            if (bytesRead > remainingTotalBytes) {
                throw IllegalStateException("Archive exceeds total extracted size limit")
            }
            if (compressedSizeHint > 0L && bytesRead > compressedSizeHint * MAX_COMPRESSION_RATIO && bytesRead > 1024L * 1024L) {
                throw IllegalStateException("Archive compression ratio exceeds safety limit")
            }
        }

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) checkLimits(1)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) checkLimits(n)
            return n
        }
    }
}
