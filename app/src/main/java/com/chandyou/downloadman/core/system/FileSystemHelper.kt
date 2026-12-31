package com.chandyou.downloadman.core.system

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.DocumentsContract
import android.system.Os
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.chandyou.downloadman.core.utils.DownloadUtils
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.URI
import java.nio.charset.StandardCharsets

interface RandomAccessOutput : Closeable {
    fun write(buffer: ByteArray, offset: Int, length: Int)
    fun sync()
}

/** Platform storage boundary separating pure-JVM file:// operations from Android SAF content:// URIs. */
interface DownloadFileStorage {
    fun getFileUri(dirPath: String, fileName: String): String?
    fun createFile(dirPath: String, fileName: String, replace: Boolean = false): String
    fun getFileSize(filePath: String): Long
    fun getDirAvailableBytes(dirPath: String): Long
    fun getDirTotalBytes(dirPath: String): Long = -1L
    fun deleteFile(filePath: String): Boolean
    fun openRandomAccessWrite(filePath: String, offset: Long): RandomAccessOutput
    fun openInputStream(filePath: String): InputStream
    fun getExtension(fileName: String): String
    fun appendExtension(fileName: String, mimeType: String): String
    fun buildValidFatFilename(name: String): String
    fun makeUniqueFilename(dirPath: String, desiredName: String): String
    fun truncateFile(filePath: String, newSize: Long)
    fun getDirDisplayName(dirPath: String): String
    fun moveFile(
        srcDir: String,
        srcFileName: String,
        destDir: String,
        destFileName: String,
        replace: Boolean
    )
    fun preallocateFile(filePath: String, sizeBytes: Long)
    fun makeUniqueSubDir(parentDir: String, desiredName: String): String
    fun writeExtractedEntry(destBaseDir: String, relativeSegments: List<String>, input: InputStream)
}

class FileAlreadyExistsException(message: String) : IOException(message)

class LocalFileStorage : DownloadFileStorage {
    override fun getFileUri(dirPath: String, fileName: String): String? {
        val file = File(toLocalFile(dirPath), fileName)
        return if (file.exists()) file.toURI().toString() else null
    }

    override fun createFile(dirPath: String, fileName: String, replace: Boolean): String {
        val dir = toLocalFile(dirPath)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val file = File(dir, fileName)
        if (file.exists() && replace && !file.delete()) {
            throw IOException("Failed to replace existing file: ${file.absolutePath}")
        }
        if (!file.exists() && !file.createNewFile()) {
            throw IOException("Failed to create file: ${file.absolutePath}")
        }
        return file.toURI().toString()
    }

    override fun getFileSize(filePath: String): Long = toLocalFile(filePath).length()

    override fun getDirAvailableBytes(dirPath: String): Long {
        val dir = toLocalFile(dirPath)
        val usable = runCatching { dir.usableSpace }.getOrDefault(-1L)
        if (usable > 0L) return usable
        return runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(-1L)
    }

    override fun getDirTotalBytes(dirPath: String): Long {
        val dir = toLocalFile(dirPath)
        val total = runCatching { dir.totalSpace }.getOrDefault(-1L)
        if (total > 0L) return total
        return runCatching { StatFs(dir.absolutePath).totalBytes }.getOrDefault(-1L)
    }

    override fun deleteFile(filePath: String): Boolean = toLocalFile(filePath).delete()

    override fun openRandomAccessWrite(filePath: String, offset: Long): RandomAccessOutput {
        val raf = RandomAccessFile(toLocalFile(filePath), "rw")
        raf.seek(offset)
        return object : RandomAccessOutput {
            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                raf.write(buffer, offset, length)
            }

            override fun sync() {
                raf.fd.sync()
            }

            override fun close() {
                raf.close()
            }
        }
    }

    override fun openInputStream(filePath: String): InputStream =
        FileInputStream(toLocalFile(filePath))

    override fun getExtension(fileName: String): String {
        val extensionPos = fileName.lastIndexOf('.')
        val lastSeparator = fileName.lastIndexOf(File.separatorChar)
        val index = if (lastSeparator > extensionPos) -1 else extensionPos
        return if (index == -1) "" else fileName.substring(index + 1)
    }

    override fun appendExtension(fileName: String, mimeType: String): String {
        val currentExt = getExtension(fileName)
        val resolvedExt = if (currentExt.isEmpty()) {
            DownloadUtils.extensionFromMime(mimeType)
        } else {
            val mappedMime = DownloadUtils.mimeFromExtension(currentExt)
            if (mappedMime == null || !mappedMime.equals(mimeType, ignoreCase = true)) {
                DownloadUtils.extensionFromMime(mimeType)
            } else {
                currentExt
            }
        }
        return if (!resolvedExt.isNullOrEmpty() && !fileName.endsWith(".$resolvedExt", ignoreCase = true)) {
            "$fileName.$resolvedExt"
        } else {
            fileName
        }
    }

    override fun buildValidFatFilename(name: String): String {
        if (name.isEmpty() || name == "." || name == "..") return "(invalid)"
        val res = StringBuilder(name.length)
        for (c in name) {
            res.append(if (isValidFatFilenameChar(c)) c else '_')
        }
        trimFilename(res, 255)
        return res.toString()
    }

    override fun makeUniqueFilename(dirPath: String, desiredName: String): String {
        var candidate = buildValidFatFilename(desiredName)
        var counter = 1
        while (getFileUri(dirPath, candidate) != null) {
            val dotIdx = desiredName.lastIndexOf('.')
            val numbered = if (dotIdx > 0) {
                "${desiredName.substring(0, dotIdx)} ($counter)${desiredName.substring(dotIdx)}"
            } else {
                "$desiredName ($counter)"
            }
            candidate = buildValidFatFilename(numbered)
            counter++
        }
        return candidate
    }

    override fun truncateFile(filePath: String, newSize: Long) {
        RandomAccessFile(toLocalFile(filePath), "rw").use { raf ->
            raf.setLength(newSize.coerceAtLeast(0L))
        }
    }

    override fun getDirDisplayName(dirPath: String): String = toLocalFile(dirPath).absolutePath

    override fun moveFile(
        srcDir: String,
        srcFileName: String,
        destDir: String,
        destFileName: String,
        replace: Boolean
    ) {
        val srcFile = File(toLocalFile(srcDir), srcFileName)
        if (!srcFile.exists()) {
            throw FileNotFoundException("Source file not found: ${srcFile.absolutePath}")
        }
        val destFolder = toLocalFile(destDir)
        if (!destFolder.exists()) destFolder.mkdirs()
        val destFile = File(destFolder, destFileName)
        if (srcFile.canonicalPath == destFile.canonicalPath) return
        if (destFile.exists()) {
            if (!replace) throw FileAlreadyExistsException("Destination already exists: ${destFile.name}")
            if (!destFile.delete()) throw IOException("Failed to overwrite: ${destFile.name}")
        }
        if (srcFile.renameTo(destFile)) return

        srcFile.inputStream().use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (!srcFile.delete()) {
            throw IOException("Failed to delete source after copy: ${srcFile.absolutePath}")
        }
    }

    override fun preallocateFile(filePath: String, sizeBytes: Long) {
        if (sizeBytes <= 0L) return
        RandomAccessFile(toLocalFile(filePath), "rw").use { raf ->
            raf.setLength(sizeBytes)
        }
    }

    override fun makeUniqueSubDir(parentDir: String, desiredName: String): String {
        val parent = toLocalFile(parentDir)
        if (!parent.exists()) parent.mkdirs()
        val safeBase = buildValidFatFilename(desiredName).ifBlank { "extracted" }
        var candidate = File(parent, safeBase)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, buildValidFatFilename("$safeBase ($counter)"))
            counter++
        }
        if (!candidate.mkdirs()) {
            throw IOException("Failed to create extract directory: ${candidate.absolutePath}")
        }
        return candidate.toURI().toString()
    }

    override fun writeExtractedEntry(destBaseDir: String, relativeSegments: List<String>, input: InputStream) {
        if (relativeSegments.isEmpty()) return
        val base = toLocalFile(destBaseDir)
        val baseCanonical = base.canonicalPath
        var current = base
        for (i in 0 until relativeSegments.lastIndex) {
            current = File(current, buildValidFatFilename(relativeSegments[i]))
        }
        if (!current.exists() && !current.mkdirs()) {
            throw IOException("Failed to create directory: ${current.absolutePath}")
        }
        val outFile = File(current, buildValidFatFilename(relativeSegments.last()))
        if (!outFile.canonicalPath.startsWith(baseCanonical + File.separator)) {
            throw SecurityException("Zip path escapes destination: ${outFile.path}")
        }
        outFile.outputStream().use { out -> input.copyTo(out) }
    }

    private fun isValidFatFilenameChar(c: Char): Boolean {
        if (c.code in 0x00..0x1f || c.code == 0x7f) return false
        return c !in INVALID_FAT_CHARS
    }

    private fun trimFilename(res: StringBuilder, maxBytes: Int) {
        var raw = res.toString().toByteArray(StandardCharsets.UTF_8)
        if (raw.size <= maxBytes) return
        val target = maxBytes - 3
        while (raw.size > target && res.isNotEmpty()) {
            res.deleteCharAt(res.length / 2)
            raw = res.toString().toByteArray(StandardCharsets.UTF_8)
        }
        res.insert(res.length / 2, "...")
    }

    private fun toLocalFile(pathOrUri: String): File =
        if (pathOrUri.startsWith("file:")) File(URI(pathOrUri)) else File(pathOrUri)

    companion object {
        private val INVALID_FAT_CHARS = setOf('"', '*', '/', ':', '<', '>', '?', '\\', '|')
    }
}

class AndroidFileStorage(
    private val appContext: Context,
    private val localStorage: LocalFileStorage = LocalFileStorage()
) : DownloadFileStorage {

    override fun getFileUri(dirPath: String, fileName: String): String? {
        if (!isSafUri(dirPath)) return localStorage.getFileUri(dirPath, fileName)
        val tree = DocumentFile.fromTreeUri(appContext, dirPath.toUri()) ?: return null
        val file = tree.findFile(fileName)?.takeIf { it.isFile } ?: return null
        return file.uri.toString()
    }

    override fun createFile(dirPath: String, fileName: String, replace: Boolean): String {
        if (!isSafUri(dirPath)) return localStorage.createFile(dirPath, fileName, replace)
        val tree = DocumentFile.fromTreeUri(appContext, dirPath.toUri())
            ?: throw IOException("Cannot open SAF directory: $dirPath")
        val existing = tree.findFile(fileName)
        if (existing != null) {
            if (!replace) return existing.uri.toString()
            if (!existing.delete()) throw IOException("Failed to delete existing SAF file: $fileName")
        }
        val created = tree.createFile("application/octet-stream", fileName)
            ?: throw IOException("Failed to create SAF file: $fileName")
        return created.uri.toString()
    }

    override fun getFileSize(filePath: String): Long {
        if (!isSafUri(filePath)) return localStorage.getFileSize(filePath)
        return DocumentFile.fromSingleUri(appContext, filePath.toUri())?.length() ?: -1L
    }

    override fun getDirAvailableBytes(dirPath: String): Long {
        if (!isSafUri(dirPath)) return localStorage.getDirAvailableBytes(dirPath)
        val treeUri = dirPath.toUri()
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        return runCatching {
            appContext.contentResolver.openFileDescriptor(rootDocUri, "r")?.use { pfd ->
                val stat = Os.fstatvfs(pfd.fileDescriptor)
                stat.f_bavail * stat.f_bsize
            } ?: -1L
        }.getOrDefault(-1L)
    }

    override fun getDirTotalBytes(dirPath: String): Long {
        if (!isSafUri(dirPath)) return localStorage.getDirTotalBytes(dirPath)
        val treeUri = dirPath.toUri()
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        return runCatching {
            appContext.contentResolver.openFileDescriptor(rootDocUri, "r")?.use { pfd ->
                val stat = Os.fstatvfs(pfd.fileDescriptor)
                stat.f_blocks * stat.f_frsize
            } ?: -1L
        }.getOrDefault(-1L)
    }

    override fun deleteFile(filePath: String): Boolean {
        if (!isSafUri(filePath)) return localStorage.deleteFile(filePath)
        return try {
            DocumentsContract.deleteDocument(appContext.contentResolver, filePath.toUri())
        } catch (_: FileNotFoundException) {
            false
        }
    }

    override fun openRandomAccessWrite(filePath: String, offset: Long): RandomAccessOutput {
        if (!isSafUri(filePath)) return localStorage.openRandomAccessWrite(filePath, offset)
        val pfd: ParcelFileDescriptor = appContext.contentResolver.openFileDescriptor(filePath.toUri(), "rw")
            ?: throw IOException("Unable to open SAF descriptor: $filePath")
        val fout = FileOutputStream(pfd.fileDescriptor)
        try {
            fout.channel.position(offset)
        } catch (e: IOException) {
            fout.close()
            pfd.close()
            throw e
        }
        return object : RandomAccessOutput {
            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                fout.write(buffer, offset, length)
            }

            override fun sync() {
                fout.flush()
                pfd.fileDescriptor.sync()
            }

            override fun close() {
                try {
                    fout.close()
                } finally {
                    pfd.close()
                }
            }
        }
    }

    override fun openInputStream(filePath: String): InputStream {
        if (!isSafUri(filePath)) return localStorage.openInputStream(filePath)
        return appContext.contentResolver.openInputStream(filePath.toUri())
            ?: throw FileNotFoundException("Unable to open SAF input stream: $filePath")
    }

    override fun getExtension(fileName: String): String = localStorage.getExtension(fileName)

    override fun appendExtension(fileName: String, mimeType: String): String =
        localStorage.appendExtension(fileName, mimeType)

    override fun buildValidFatFilename(name: String): String =
        localStorage.buildValidFatFilename(name)

    override fun makeUniqueFilename(dirPath: String, desiredName: String): String {
        if (!isSafUri(dirPath)) return localStorage.makeUniqueFilename(dirPath, desiredName)
        var candidate = buildValidFatFilename(desiredName)
        var counter = 1
        while (getFileUri(dirPath, candidate) != null) {
            val dotIdx = desiredName.lastIndexOf('.')
            val numbered = if (dotIdx > 0) {
                "${desiredName.substring(0, dotIdx)} ($counter)${desiredName.substring(dotIdx)}"
            } else {
                "$desiredName ($counter)"
            }
            candidate = buildValidFatFilename(numbered)
            counter++
        }
        return candidate
    }

    override fun truncateFile(filePath: String, newSize: Long) {
        if (!isSafUri(filePath)) {
            localStorage.truncateFile(filePath, newSize)
            return
        }
        appContext.contentResolver.openFileDescriptor(filePath.toUri(), "rw")?.use { pfd ->
            FileOutputStream(pfd.fileDescriptor).channel.use { chan ->
                chan.truncate(newSize.coerceAtLeast(0L))
            }
        }
    }

    override fun getDirDisplayName(dirPath: String): String {
        if (!isSafUri(dirPath)) return localStorage.getDirDisplayName(dirPath)
        return DocumentFile.fromTreeUri(appContext, dirPath.toUri())?.name ?: dirPath
    }

    fun takePersistableTreePermission(dirUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { appContext.contentResolver.takePersistableUriPermission(dirUri, flags) }
    }

    override fun moveFile(
        srcDir: String,
        srcFileName: String,
        destDir: String,
        destFileName: String,
        replace: Boolean
    ) {
        if (!isSafUri(srcDir) && !isSafUri(destDir)) {
            localStorage.moveFile(srcDir, srcFileName, destDir, destFileName, replace)
            return
        }
        val srcUri = getFileUri(srcDir, srcFileName)
            ?: throw FileNotFoundException("Source file not found: $srcFileName")
        val existingDest = getFileUri(destDir, destFileName)
        if (existingDest != null && !replace) {
            throw FileAlreadyExistsException("Destination already exists: $destFileName")
        }
        if (existingDest == srcUri) return

        val destUri = createFile(destDir, destFileName, replace = replace)
        openInputStream(srcUri).use { input ->
            appContext.contentResolver.openOutputStream(destUri.toUri(), "wt")?.use { out ->
                input.copyTo(out)
            } ?: openRandomAccessWrite(destUri, 0L).use { raf ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    raf.write(buf, 0, read)
                }
                raf.sync()
            }
        }
        deleteFile(srcUri)
    }

    override fun preallocateFile(filePath: String, sizeBytes: Long) {
        if (sizeBytes <= 0L) return
        if (!isSafUri(filePath)) {
            localStorage.preallocateFile(filePath, sizeBytes)
            return
        }
        appContext.contentResolver.openFileDescriptor(filePath.toUri(), "rw")?.use { pfd ->
            runCatching { Os.posix_fallocate(pfd.fileDescriptor, 0L, sizeBytes) }
        }
    }

    override fun makeUniqueSubDir(parentDir: String, desiredName: String): String {
        if (!isSafUri(parentDir)) return localStorage.makeUniqueSubDir(parentDir, desiredName)
        val tree = DocumentFile.fromTreeUri(appContext, parentDir.toUri())
            ?: throw IOException("Cannot open SAF directory: $parentDir")
        val safeBase = buildValidFatFilename(desiredName).ifBlank { "extracted" }
        var candidateName = safeBase
        var counter = 1
        while (tree.findFile(candidateName) != null) {
            candidateName = buildValidFatFilename("$safeBase ($counter)")
            counter++
        }
        val created = tree.createDirectory(candidateName)
            ?: throw IOException("Failed to create SAF directory: $candidateName")
        return created.uri.toString()
    }

    override fun writeExtractedEntry(destBaseDir: String, relativeSegments: List<String>, input: InputStream) {
        if (relativeSegments.isEmpty()) return
        if (!isSafUri(destBaseDir)) {
            localStorage.writeExtractedEntry(destBaseDir, relativeSegments, input)
            return
        }
        var current = DocumentFile.fromTreeUri(appContext, destBaseDir.toUri())
            ?: throw IOException("Cannot open SAF extract directory: $destBaseDir")
        for (i in 0 until relativeSegments.lastIndex) {
            val dirName = buildValidFatFilename(relativeSegments[i])
            current = current.findFile(dirName)?.takeIf { it.isDirectory }
                ?: current.createDirectory(dirName)
                ?: throw IOException("Failed to create SAF subdirectory: $dirName")
        }
        val targetName = buildValidFatFilename(relativeSegments.last())
        current.findFile(targetName)?.delete()
        val created = current.createFile("application/octet-stream", targetName)
            ?: throw IOException("Failed to create SAF extracted file: $targetName")
        appContext.contentResolver.openOutputStream(created.uri, "wt")?.use { out ->
            input.copyTo(out)
        } ?: throw IOException("Unable to open SAF output stream: ${created.uri}")
    }

    fun getDefaultDownloadDirUri(): String {
        val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if ((publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite()) {
            return publicDir.toURI().toString()
        }
        val appDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        if (!appDir.exists()) appDir.mkdirs()
        return appDir.toURI().toString()
    }

    private fun isSafUri(path: String): Boolean =
        Uri.parse(path).scheme == ContentResolver.SCHEME_CONTENT
}
