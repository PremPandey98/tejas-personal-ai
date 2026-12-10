package com.prem.tejas.data.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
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
        val apps = StorageCategoryInfo(
            id = "apps",
            label = "Applications",
            sizeBytes = null,
            itemCount = null,
            measurementType = StorageMeasurementType.NOT_AVAILABLE,
            note = "System-wide app sizes require Usage Access permission"
        )
        val images = queryMediaCategory(
            id = "images",
            label = "Images",
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        )
        val videos = queryMediaCategory(
            id = "videos",
            label = "Videos",
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
        val audio = queryMediaCategory(
            id = "audio",
            label = "Audio",
            uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        )
        val downloads = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaCategory(
                id = "downloads",
                label = "Downloads",
                uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            )
        } else {
            StorageCategoryInfo(
                id = "downloads",
                label = "Downloads",
                sizeBytes = null,
                itemCount = null,
                measurementType = StorageMeasurementType.NOT_AVAILABLE,
                note = "Requires Android 10+ MediaStore Downloads"
            )
        }
        val documents = StorageCategoryInfo(
            id = "documents",
            label = "Documents",
            sizeBytes = null,
            itemCount = null,
            measurementType = StorageMeasurementType.NOT_AVAILABLE,
            note = "Scoped storage restricts cross-app document indexing"
        )
        val other = StorageCategoryInfo(
            id = "other",
            label = "Other files",
            sizeBytes = null,
            itemCount = null,
            measurementType = StorageMeasurementType.NOT_AVAILABLE,
            note = "System and private app files are not accessible"
        )

        return listOf(apps, images, videos, audio, downloads, documents, other)
    }

    private fun queryMediaCategory(
        id: String,
        label: String,
        uri: Uri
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
            if (count == 0) {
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
                    measurementType = StorageMeasurementType.PARTIAL_OR_ESTIMATED,
                    note = "Partial (scoped-storage accessible items only)"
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

