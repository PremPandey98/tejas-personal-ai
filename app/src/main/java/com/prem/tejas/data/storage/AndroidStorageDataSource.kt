package com.prem.tejas.data.storage

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.prem.tejas.domain.model.AppStorageInfo
import com.prem.tejas.domain.model.InternalStorageInfo
import com.prem.tejas.domain.model.StorageCategoryInfo
import com.prem.tejas.domain.model.StorageMeasurementType
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.StorageVolumeInfo
import com.prem.tejas.domain.model.StorageVolumeState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidStorageDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    fun readSnapshot(): StorageSnapshot {
        val internal = readInternalStorage()
        val volumes = readStorageVolumes()
        val categories = readStorageCategories()
        val appStorage = readAppStorage()
        val recommendations = StorageMapper.buildRecommendations(internal.healthStatus)

        return StorageSnapshot(
            internal = internal,
            volumes = volumes,
            categories = categories,
            appStorage = appStorage,
            recommendations = recommendations,
            refreshedAtMillis = System.currentTimeMillis()
        )
    }

    private fun readInternalStorage(): InternalStorageInfo {
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val total = StorageMapper.sanitizeTotalBytes(stat?.totalBytes)
        val available = StorageMapper.sanitizeNonNegativeBytes(stat?.availableBytes)
        val free = StorageMapper.sanitizeNonNegativeBytes(stat?.freeBytes)
        val used = StorageMapper.calculateUsedBytes(total, available)
        val usagePercent = StorageMapper.calculateUsagePercent(total, used)
        val health = StorageMapper.classifyHealth(total, available)

        return InternalStorageInfo(
            totalBytes = total,
            availableBytes = available,
            freeBytes = free,
            usedBytes = used,
            usagePercent = usagePercent,
            blockSizeBytes = StorageMapper.sanitizeTotalBytes(stat?.blockSizeLong),
            totalBlocks = StorageMapper.sanitizeTotalBytes(stat?.blockCountLong),
            availableBlocks = StorageMapper.sanitizeNonNegativeBytes(stat?.availableBlocksLong),
            healthStatus = health
        )
    }

    private fun readStorageVolumes(): List<StorageVolumeInfo> {
        val storageManager = context.getSystemService(StorageManager::class.java) ?: return emptyList()
        return runCatching {
            storageManager.storageVolumes.mapIndexed { index, volume ->
                val state = StorageMapper.mapVolumeState(volume.state)
                val isReadable = state == StorageVolumeState.MOUNTED ||
                    state == StorageVolumeState.MOUNTED_READ_ONLY
                val isWritable = state == StorageVolumeState.MOUNTED

                val volumeStat = if (isReadable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    volume.directory?.let { dir ->
                        runCatching { StatFs(dir.path) }.getOrNull()
                    }
                } else {
                    null
                }

                StorageVolumeInfo(
                    id = volume.uuid ?: "volume_$index",
                    description = volume.getDescription(context).orEmpty().ifBlank {
                        if (volume.isPrimary) "Internal Shared Storage" else "External Volume"
                    },
                    isPrimary = volume.isPrimary,
                    isRemovable = volume.isRemovable,
                    isEmulated = volume.isEmulated,
                    state = state,
                    isReadable = isReadable,
                    isWritable = isWritable,
                    totalBytes = StorageMapper.sanitizeTotalBytes(volumeStat?.totalBytes),
                    availableBytes = StorageMapper.sanitizeNonNegativeBytes(volumeStat?.availableBytes)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun readStorageCategories(): List<StorageCategoryInfo> {
        val hasAllFiles = hasAllFilesAccess()
        val hasImagesAccess = hasAllFiles || hasMediaPermission(
            api33Permission = Manifest.permission.READ_MEDIA_IMAGES
        )
        val hasVideoAccess = hasAllFiles || hasMediaPermission(
            api33Permission = Manifest.permission.READ_MEDIA_VIDEO
        )
        val hasAudioAccess = hasAllFiles || hasMediaPermission(
            api33Permission = Manifest.permission.READ_MEDIA_AUDIO
        )

        val apps = queryApplicationsCategory()
        val images = queryMediaCategory(
            id = "images",
            label = "Images",
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            hasFullMediaAccess = hasImagesAccess
        )
        val videos = queryMediaCategory(
            id = "videos",
            label = "Videos",
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            hasFullMediaAccess = hasVideoAccess
        )
        val audio = queryMediaCategory(
            id = "audio",
            label = "Audio",
            uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            hasFullMediaAccess = hasAudioAccess
        )
        val downloads = queryDownloadsCategory(hasAllFiles)
        val (documents, other) = queryDocumentsAndOtherCategories(hasAllFiles)

        return listOf(apps, images, videos, audio, downloads, documents, other)
    }

    private fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    private fun hasMediaPermission(api33Permission: String): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            api33Permission
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun queryApplicationsCategory(): StorageCategoryInfo {
        if (!hasUsageAccess()) {
            return StorageCategoryInfo(
                id = "apps",
                label = "Applications",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "System-wide app sizes require Usage Access permission"
            )
        }
        return runCatching {
            val statsManager = context.getSystemService(StorageStatsManager::class.java)
                ?: return@runCatching StorageCategoryInfo(
                    id = "apps",
                    label = "Applications",
                    sizeBytes = null,
                    itemCount = null,
                    measurementType = StorageMeasurementType.NOT_AVAILABLE,
                    note = "StorageStatsManager unavailable"
                )
            val pm = context.packageManager
            val installedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
            val userHandle = Process.myUserHandle()
            val seenUids = HashSet<Int>()
            var totalBytes = 0L
            for (app in installedApps) {
                if (seenUids.add(app.uid)) {
                    runCatching {
                        val stats = statsManager.queryStatsForUid(StorageManager.UUID_DEFAULT, app.uid)
                        totalBytes += stats.appBytes + stats.dataBytes + stats.cacheBytes
                    }
                }
            }
            StorageCategoryInfo(
                id = "apps",
                label = "Applications",
                sizeBytes = totalBytes,
                itemCount = installedApps.size,
                measurementType = StorageMeasurementType.MEASURED,
                note = "Installed apps, data & cache (via Usage Access)"
            )
        }.getOrElse {
            StorageCategoryInfo(
                id = "apps",
                label = "Applications",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Unable to query app storage stats"
            )
        }
    }

    private fun queryDownloadsCategory(hasAllFiles: Boolean): StorageCategoryInfo {
        if (hasAllFiles) {
            return runCatching {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                )
                val (size, count) = measureDirectoryFiles(downloadsDir)
                StorageCategoryInfo(
                    id = "downloads",
                    label = "Downloads",
                    sizeBytes = size,
                    itemCount = count,
                    measurementType = StorageMeasurementType.MEASURED,
                    note = "All files in Downloads folder"
                )
            }.getOrElse {
                StorageCategoryInfo(
                    id = "downloads",
                    label = "Downloads",
                    sizeBytes = null,
                    itemCount = null,
                    measurementType = StorageMeasurementType.NOT_AVAILABLE,
                    note = "Unable to read Downloads folder"
                )
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaCategory(
                id = "downloads",
                label = "Downloads",
                uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                hasFullMediaAccess = false
            )
        } else {
            StorageCategoryInfo(
                id = "downloads",
                label = "Downloads",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Requires All files access"
            )
        }
    }

    private fun queryDocumentsAndOtherCategories(
        hasAllFiles: Boolean
    ): Pair<StorageCategoryInfo, StorageCategoryInfo> {
        if (!hasAllFiles) {
            val docs = StorageCategoryInfo(
                id = "documents",
                label = "Documents",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Requires All files access to index documents"
            )
            val other = StorageCategoryInfo(
                id = "other",
                label = "Other files",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Requires All files access (system files excluded)"
            )
            return docs to other
        }

        return runCatching {
            @Suppress("DEPRECATION")
            val root = Environment.getExternalStorageDirectory()
            @Suppress("DEPRECATION")
            val downloadsPath = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
            ).absolutePath
            val androidProtectedPrefix = File(root, "Android").absolutePath

            var docBytes = 0L
            var docCount = 0
            var otherBytes = 0L
            var otherCount = 0

            val stack = ArrayDeque<File>()
            if (root.exists() && root.isDirectory) {
                stack.add(root)
            }
            while (stack.isNotEmpty()) {
                val dir = stack.removeLast()
                val path = dir.absolutePath
                if (path == downloadsPath ||
                    path == "$androidProtectedPrefix/data" ||
                    path == "$androidProtectedPrefix/obb"
                ) {
                    continue
                }
                val children = dir.listFiles() ?: continue
                for (child in children) {
                    if (Files.isSymbolicLink(child.toPath())) continue
                    if (child.isDirectory) {
                        stack.add(child)
                    } else if (child.isFile) {
                        val ext = child.extension.lowercase()
                        val len = child.length().coerceAtLeast(0L)
                        when {
                            ext in DOCUMENT_EXTENSIONS -> {
                                docBytes += len
                                docCount++
                            }
                            ext in MEDIA_EXTENSIONS -> {
                                // Already counted in Images / Videos / Audio
                            }
                            else -> {
                                otherBytes += len
                                otherCount++
                            }
                        }
                    }
                }
            }

            val docs = StorageCategoryInfo(
                id = "documents",
                label = "Documents",
                sizeBytes = docBytes,
                itemCount = docCount,
                measurementType = StorageMeasurementType.MEASURED,
                note = "Documents across shared storage"
            )
            val other = StorageCategoryInfo(
                id = "other",
                label = "Other files",
                sizeBytes = otherBytes,
                itemCount = otherCount,
                measurementType = StorageMeasurementType.PARTIAL_OR_ESTIMATED,
                note = "Shared storage files (system/private app data excluded)"
            )
            docs to other
        }.getOrElse {
            val docs = StorageCategoryInfo(
                id = "documents",
                label = "Documents",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Unable to scan documents"
            )
            val other = StorageCategoryInfo(
                id = "other",
                label = "Other files",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Unable to scan shared storage"
            )
            docs to other
        }
    }

    private fun measureDirectoryFiles(root: File?): Pair<Long, Int> {
        if (root == null || !root.exists()) return 0L to 0
        var totalSize = 0L
        var count = 0
        val stack = ArrayDeque<File>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (Files.isSymbolicLink(child.toPath())) continue
                if (child.isDirectory) {
                    stack.add(child)
                } else if (child.isFile) {
                    totalSize += child.length().coerceAtLeast(0L)
                    count++
                }
            }
        }
        return totalSize to count
    }

    private fun queryMediaCategory(
        id: String,
        label: String,
        uri: Uri,
        hasFullMediaAccess: Boolean
    ): StorageCategoryInfo {
        return runCatching {
            val projection = arrayOf(MediaStore.MediaColumns.SIZE)
            var totalSize = 0L
            var count = 0
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    count++
                    if (sizeCol >= 0) {
                        val size = cursor.getLong(sizeCol)
                        if (size > 0L) totalSize += size
                    }
                }
            }
            if (count == 0 && !hasFullMediaAccess) {
                StorageCategoryInfo(
                    id = id,
                    label = label,
                    sizeBytes = null,
                    itemCount = null,
                    measurementType = StorageMeasurementType.NOT_AVAILABLE,
                    note = "Not available without media read access"
                )
            } else {
                StorageCategoryInfo(
                    id = id,
                    label = label,
                    sizeBytes = totalSize,
                    itemCount = count,
                    measurementType = if (hasFullMediaAccess) {
                        StorageMeasurementType.MEASURED
                    } else {
                        StorageMeasurementType.PARTIAL_OR_ESTIMATED
                    },
                    note = if (hasFullMediaAccess) {
                        "Measured via MediaStore"
                    } else {
                        "Partial (scoped-storage accessible items only)"
                    }
                )
            }
        }.getOrElse {
            StorageCategoryInfo(
                id = id,
                label = label,
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Not available"
            )
        }
    }

    private companion object {
        val DOCUMENT_EXTENSIONS = setOf(
            "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
            "csv", "odt", "ods", "odp", "rtf", "epub", "md"
        )
        val MEDIA_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg",
            "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v",
            "mp3", "wav", "aac", "flac", "ogg", "m4a", "opus"
        )
    }

    private fun readAppStorage(): AppStorageInfo {
        val internalFiles = calculateDirectorySize(context.filesDir)
        val cache = calculateDirectorySize(context.cacheDir)
        val codeCache = calculateDirectorySize(context.codeCacheDir)
        val externalFiles = context.getExternalFilesDirs(null)
            .filterNotNull()
            .sumOf { calculateDirectorySize(it) }
        val dbDir = context.getDatabasePath("tejas_database.db").parentFile
        val databaseBytes = dbDir?.let { calculateDirectorySize(it) } ?: 0L

        val total = internalFiles + cache + codeCache + externalFiles + databaseBytes

        return AppStorageInfo(
            internalFilesBytes = internalFiles,
            cacheBytes = cache,
            codeCacheBytes = codeCache,
            externalFilesBytes = externalFiles,
            databaseBytes = databaseBytes,
            totalMeasurableBytes = total
        )
    }

    private fun calculateDirectorySize(root: File?): Long {
        if (root == null || !root.exists()) return 0L
        if (Files.isSymbolicLink(root.toPath())) return 0L
        if (root.isFile) return root.length().coerceAtLeast(0L)

        var total = 0L
        val children = root.listFiles() ?: return 0L
        for (child in children) {
            total += calculateDirectorySize(child)
        }
        return total
    }
}

