package com.prem.tejas.data.profile

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

interface ProfilePhotoStorage {
    fun importFromUri(sourceUriString: String): String
    fun photoExists(photoPath: String?): Boolean
    fun deletePhoto(photoPath: String?)
}

/**
 * Manages TEJAS private profile photo storage under `filesDir/profile/`.
 * Copies SAF-selected images into app-private storage, verifies image decodability,
 * enforces a safe size ceiling, and guards deletions with canonical-path checks.
 */
@Singleton
class PrivateProfilePhotoStorageManager internal constructor(
    private val profileDir: File,
    private val openStream: (String) -> InputStream?,
    private val imageValidator: (File) -> Boolean
) : ProfilePhotoStorage {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        profileDir = File(context.filesDir, PROFILE_DIR_NAME),
        openStream = { uriString ->
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)
        },
        imageValidator = { file ->
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            options.outWidth > 0 && options.outHeight > 0
        }
    )

    override fun importFromUri(sourceUriString: String): String {
        val dir = ensureProfileDirectory()
        val tempFile = resolveSafeChild("tmp_${UUID.randomUUID()}.part", dir)
        val input = openStream(sourceUriString)
            ?: throw IOException("Unable to open selected image.")

        try {
            input.use { stream ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    var totalBytes = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        if (totalBytes > MAX_PHOTO_BYTES) {
                            throw IOException("Selected image exceeds the 15 MB size limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                    if (totalBytes == 0L) {
                        throw IOException("Selected image is empty.")
                    }
                    output.fd.sync()
                }
            }

            if (!imageValidator(tempFile)) {
                throw IOException("Selected file is not a valid readable image.")
            }

            val targetFile = resolveSafeChild("profile_${UUID.randomUUID()}.img", dir)
            moveTempFile(tempFile, targetFile)
            return targetFile.canonicalPath
        } catch (t: Throwable) {
            discardFile(tempFile)
            throw t
        }
    }

    override fun photoExists(photoPath: String?): Boolean {
        if (photoPath.isNullOrBlank()) return false
        val file = File(photoPath)
        return isInsideProfileDir(file) && file.exists() && file.isFile
    }

    override fun deletePhoto(photoPath: String?) {
        if (photoPath.isNullOrBlank()) return
        runCatching {
            val file = File(photoPath)
            if (isInsideProfileDir(file) && file.exists() && file.isFile) {
                file.delete()
            }
        }
    }

    private fun ensureProfileDirectory(): File {
        if (!profileDir.exists() && !profileDir.mkdirs()) {
            throw IOException("Unable to create private profile directory.")
        }
        return profileDir
    }

    private fun resolveSafeChild(name: String, dir: File): File {
        val candidate = File(dir, name).canonicalFile
        val root = dir.canonicalFile
        require(candidate.parentFile == root) { "Invalid private profile file path." }
        return candidate
    }

    private fun isInsideProfileDir(file: File): Boolean = runCatching {
        val root = profileDir.canonicalPath
        val target = file.canonicalPath
        target == root || target.startsWith(root + File.separator)
    }.getOrDefault(false)

    private fun moveTempFile(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    private fun discardFile(file: File) {
        runCatching {
            if (isInsideProfileDir(file) && file.exists()) {
                file.delete()
            }
        }
    }

    companion object {
        private const val PROFILE_DIR_NAME = "profile"
        private const val STREAM_BUFFER_SIZE = 8192
        private const val MAX_PHOTO_BYTES = 15L * 1024L * 1024L
    }
}

