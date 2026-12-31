package com.chandyou.downloadman.core.archive

import com.chandyou.downloadman.core.system.LocalFileStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveExtractorTest {
    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun sanitizeZipEntryPath_rejectsTraversalAndAllowsValidPaths() {
        assertNull(ArchiveExtractor.sanitizeZipEntryPath("../evil.txt"))
        assertNull(ArchiveExtractor.sanitizeZipEntryPath("a/../../evil.txt"))
        assertNull(ArchiveExtractor.sanitizeZipEntryPath("C:\\bad\\file.txt"))
        assertNull(ArchiveExtractor.sanitizeZipEntryPath(""))
        assertEquals(listOf("docs", "readme.txt"), ArchiveExtractor.sanitizeZipEntryPath("docs/readme.txt"))
        assertEquals(listOf("docs", "nested.txt"), ArchiveExtractor.sanitizeZipEntryPath("\\docs\\nested.txt"))
    }

    @Test
    fun extractZip_writesSafeEntriesAndSkipsTraversal() {
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("hello.txt"))
                zos.write("world".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("sub/inner.txt"))
                zos.write("nested".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("../escape.txt"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val zipFile = File(tempDir.root, "bundle.zip")
        zipFile.writeBytes(zipBytes)
        val storage = LocalFileStorage()

        val extractDirUri = ArchiveExtractor.extractZip(
            storage = storage,
            zipFilePath = zipFile.toURI().toString(),
            archiveFileName = "bundle.zip",
            destDirPath = tempDir.root.toURI().toString()
        )
        val outDir = File(java.net.URI(extractDirUri))
        assertTrue(File(outDir, "hello.txt").exists())
        assertEquals("world", File(outDir, "hello.txt").readText())
        assertEquals("nested", File(outDir, "sub/inner.txt").readText())
        assertFalse(File(tempDir.root, "escape.txt").exists())
        assertFalse(File(outDir, "escape.txt").exists())
    }

    @Test(expected = IllegalStateException::class)
    fun extractZip_rejectsEntryCountExceedingLimit() {
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                for (i in 1..4) {
                    zos.putNextEntry(ZipEntry("f$i.txt"))
                    zos.write("x".toByteArray())
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }
        val zipFile = File(tempDir.root, "many.zip").apply { writeBytes(zipBytes) }
        ArchiveExtractor.extractZip(
            storage = LocalFileStorage(),
            zipFilePath = zipFile.toURI().toString(),
            archiveFileName = "many.zip",
            destDirPath = tempDir.root.toURI().toString(),
            maxEntries = 3
        )
    }

    @Test(expected = IllegalStateException::class)
    fun extractZip_rejectsTotalBytesExceedingLimit() {
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("big.bin"))
                zos.write(ByteArray(2048))
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val zipFile = File(tempDir.root, "big.zip").apply { writeBytes(zipBytes) }
        ArchiveExtractor.extractZip(
            storage = LocalFileStorage(),
            zipFilePath = zipFile.toURI().toString(),
            archiveFileName = "big.zip",
            destDirPath = tempDir.root.toURI().toString(),
            maxTotalBytes = 1024L
        )
    }
}
