package com.prem.tejas.ai.modelmanager.data.storage

import android.content.Context
import android.os.StatFs
import com.prem.tejas.ai.modelmanager.domain.model.PartialDownloadInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages TEJAS app-private model storage (`filesDir/ai_models/`) and temporary staging (`filesDir/ai_models_tmp/`).
 * Enforces canonical path containment and keeps incomplete downloads strictly isolated from installed models.
 */
@Singleton
class ModelStorageDataSource internal constructor(
    private val managedModelsDir: File,
    private val tempStagingDir: File,
    private val availableBytesProvider: () -> Long?
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        managedModelsDir = File(context.filesDir, "ai_models"),
        tempStagingDir = File(context.filesDir, "ai_models_tmp"),
        availableBytesProvider = buildDefaultAvailableBytesProvider(File(context.filesDir, "ai_models"))
    )

    fun getManagedDirectory(): File {
        if (!managedModelsDir.exists() && !managedModelsDir.mkdirs()) {
            throw IOException("Unable to create managed AI models directory")
        }
        return managedModelsDir
    }

    fun getTempDirectory(): File {
        if (!tempStagingDir.exists() && !tempStagingDir.mkdirs()) {
            throw IOException("Unable to create temporary AI model staging directory")
        }
        return tempStagingDir
    }

    fun getAvailableStorageBytes(): Long? = availableBytesProvider()

    fun getPartialFileForModel(modelId: String): File {
        val safeId = sanitizeFileComponent(modelId)
        return resolveSafeChild("${safeId}.gguf.part", getTempDirectory())
    }

    fun createTempImportFile(fileNameHint: String): File {
        val safeHint = sanitizeFileComponent(fileNameHint).ifBlank { "import" }
        return resolveSafeChild("import_${safeHint}_${System.nanoTime()}.part", getTempDirectory())
    }

    fun resolveManagedFile(relativePath: String): File {
        require(!relativePath.isBlank()) { "Managed relative path cannot be blank" }
        require(!relativePath.contains("..") && !relativePath.contains("/") && !relativePath.contains("\\")) {
            "Unsafe managed relative path: $relativePath"
        }
        return resolveSafeChild(relativePath, getManagedDirectory())
    }

    fun buildManagedRelativePath(modelId: String, sha256Hash: String): String {
        val safeId = sanitizeFileComponent(modelId).take(40).ifBlank { "model" }
        val shortHash = sha256Hash.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }.take(12)
        return "${safeId}_${shortHash}.gguf"
    }

    fun promoteTempToManaged(tempFile: File, targetRelativePath: String): File {
        val target = resolveManagedFile(targetRelativePath)
        try {
            Files.move(
                tempFile.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                tempFile.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
        return target
    }

    fun deleteManagedFile(relativePath: String): Boolean {
        val target = runCatching { resolveManagedFile(relativePath) }.getOrNull() ?: return false
        return if (target.exists()) target.delete() else true
    }

    fun discardTempFile(file: File?) {
        if (file == null) return
        val tempCanonical = getTempDirectory().canonicalPath
        if (file.canonicalPath.startsWith("$tempCanonical${File.separator}")) {
            file.delete()
        }
    }

    fun listPartialDownloads(): List<PartialDownloadInfo> {
        val dir = getTempDirectory()
        val files = dir.listFiles() ?: return emptyList()
        return files.filter { it.isFile && it.name.endsWith(".part") }
            .map { file ->
                val hint = if (file.name.endsWith(".gguf.part")) {
                    file.name.removeSuffix(".gguf.part")
                } else null
                PartialDownloadInfo(
                    fileName = file.name,
                    modelIdHint = hint,
                    bytesOnDisk = file.length(),
                    lastModifiedMillis = file.lastModified()
                )
            }
            .sortedByDescending { it.lastModifiedMillis }
    }

    fun cleanupAllTempFiles(): Int {
        val dir = getTempDirectory()
        val files = dir.listFiles() ?: return 0
        var removed = 0
        files.filter { it.isFile && it.name.endsWith(".part") }.forEach { file ->
            if (file.delete()) removed++
        }
        return removed
    }

    fun calculateSha256(file: File, onBytesHashed: (Long) -> Unit = {}): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(HASH_BUFFER_BYTES)
        var total = 0L
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                total += read
                onBytesHashed(total)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun resolveSafeChild(childName: String, parentDir: File): File {
        val canonicalParent = parentDir.canonicalFile
        val child = File(canonicalParent, childName).canonicalFile
        require(child.parentFile == canonicalParent) {
            "Resolved path escapes managed directory: ${child.absolutePath}"
        }
        return child
    }

    private fun sanitizeFileComponent(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9._-]"), "_")

    companion object {
        const val MANAGED_MODELS_DIR = "ai_models"
        const val TEMP_STAGING_DIR = "ai_models_tmp"
        const val REQUIRED_FREE_STORAGE_BUFFER_BYTES = 512L * 1024L * 1024L // 512 MiB reserve
        private const val HASH_BUFFER_BYTES = 256 * 1024
    }
}

private fun buildDefaultAvailableBytesProvider(baseDir: File): () -> Long? = {
    try {
        baseDir.mkdirs()
        StatFs(baseDir.absolutePath).availableBytes
    } catch (_: Throwable) {
        null
    }
}

