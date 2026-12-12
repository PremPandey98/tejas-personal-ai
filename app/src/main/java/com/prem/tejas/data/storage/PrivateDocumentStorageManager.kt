package com.prem.tejas.data.storage

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages TEJAS app-private document storage under `filesDir/documents/`.
 * Uses streaming copy, SHA-256 content hashing, temporary staging files, atomic promotion,
 * and canonical-path checks to prevent path traversal or accidental deletion outside `documents/`.
 */
@Singleton
class PrivateDocumentStorageManager internal constructor(
    private val documentsDir: File
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        File(context.filesDir, DOCUMENTS_DIR_NAME)
    )

    data class StagedImport(
        val tempFile: File,
        val sha256Hash: String,
        val bytesCopied: Long
    )

    fun ensureDocumentsDirectory(): File {
        if (!documentsDir.exists() && !documentsDir.mkdirs()) {
            throw IOException("Unable to create private documents directory")
        }
        return documentsDir
    }

    fun stageImport(
        inputStream: InputStream,
        onBytesCopied: (Long) -> Unit = {}
    ): StagedImport {
        val dir = ensureDocumentsDirectory()
        val tempFile = resolveSafeChild("tmp_${UUID.randomUUID()}.part", dir)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var totalBytes = 0L

        try {
            FileOutputStream(tempFile).use { output ->
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                    totalBytes += read
                    onBytesCopied(totalBytes)
                }
                output.fd.sync()
            }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            return StagedImport(
                tempFile = tempFile,
                sha256Hash = sha256,
                bytesCopied = totalBytes
            )
        } catch (t: Throwable) {
            discardTempFile(tempFile)
            throw t
        }
    }

    fun promoteTempFile(
        tempFile: File,
        sha256Hash: String,
        fileExtension: String
    ): File {
        val dir = ensureDocumentsDirectory()
        val cleanExt = fileExtension.lowercase().filter { it.isLetterOrDigit() }
        val safeHash = sha256Hash.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }
        require(safeHash.length == 64) { "Invalid SHA-256 hash" }
        val targetName = if (cleanExt.isNotEmpty()) "$safeHash.$cleanExt" else safeHash
        val targetFile = resolveSafeChild(targetName, dir)

        try {
            Files.move(
                tempFile.toPath(),
                targetFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                tempFile.toPath(),
                targetFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
        return targetFile
    }

    fun discardTempFile(tempFile: File?) {
        if (tempFile == null) return
        runCatching {
            if (isInsideDocumentsDir(tempFile) && tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    fun fileExists(localFilePath: String): Boolean {
        if (localFilePath.isBlank()) return false
        val file = File(localFilePath)
        return isInsideDocumentsDir(file) && file.exists() && file.isFile
    }

    fun deleteFile(localFilePath: String): Boolean {
        if (localFilePath.isBlank()) return false
        val file = File(localFilePath)
        if (!isInsideDocumentsDir(file)) return false
        return !file.exists() || file.delete()
    }

    private fun resolveSafeChild(fileName: String, dir: File): File {
        val sanitized = fileName.replace('\\', '/').substringAfterLast('/')
        val candidate = File(dir, sanitized)
        if (!isInsideDocumentsDir(candidate, dir)) {
            throw SecurityException("Unsafe document path rejected")
        }
        return candidate
    }

    private fun isInsideDocumentsDir(candidate: File, dir: File = documentsDir): Boolean {
        return runCatching {
            val dirPath = dir.canonicalPath + File.separator
            candidate.canonicalPath.startsWith(dirPath)
        }.getOrDefault(false)
    }

    companion object {
        const val DOCUMENTS_DIR_NAME = "documents"
        private const val STREAM_BUFFER_SIZE = 64 * 1024
    }
}

