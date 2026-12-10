package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

enum class StorageHealthStatus {
    HEALTHY,
    MODERATE,
    LOW,
    CRITICAL,
    UNKNOWN
}

enum class StorageVolumeState {
    MOUNTED,
    MOUNTED_READ_ONLY,
    UNMOUNTED,
    UNAVAILABLE,
    UNKNOWN
}

enum class StorageMeasurementType {
    MEASURED,
    PARTIAL_OR_ESTIMATED,
    NOT_AVAILABLE
}

@Immutable
data class InternalStorageInfo(
    val totalBytes: Long?,
    val availableBytes: Long?,
    val freeBytes: Long?,
    val usedBytes: Long?,
    val usagePercent: Int?,
    val blockSizeBytes: Long?,
    val totalBlocks: Long?,
    val availableBlocks: Long?,
    val healthStatus: StorageHealthStatus
)

@Immutable
data class StorageVolumeInfo(
    val id: String,
    val description: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val isEmulated: Boolean,
    val state: StorageVolumeState,
    val isReadable: Boolean,
    val isWritable: Boolean,
    val totalBytes: Long?,
    val availableBytes: Long?
)

@Immutable
data class StorageCategoryInfo(
    val id: String,
    val label: String,
    val sizeBytes: Long?,
    val itemCount: Int?,
    val measurementType: StorageMeasurementType,
    val note: String
)

@Immutable
data class AppStorageInfo(
    val internalFilesBytes: Long?,
    val cacheBytes: Long?,
    val codeCacheBytes: Long?,
    val externalFilesBytes: Long?,
    val databaseBytes: Long?,
    val totalMeasurableBytes: Long?
)

@Immutable
data class StorageSnapshot(
    val internal: InternalStorageInfo,
    val volumes: List<StorageVolumeInfo>,
    val categories: List<StorageCategoryInfo>,
    val appStorage: AppStorageInfo,
    val recommendations: List<String>,
    val refreshedAtMillis: Long
)

