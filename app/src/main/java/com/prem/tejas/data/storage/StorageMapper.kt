package com.prem.tejas.data.storage

import android.os.Environment
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageVolumeState
import java.util.Locale

object StorageMapper {

    private const val BYTES_PER_KB = 1024.0
    private const val BYTES_PER_MB = 1024.0 * 1024.0
    private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0
    private const val ONE_GIB = 1024L * 1024L * 1024L
    private const val THREE_GIB = 3L * ONE_GIB

    fun sanitizeTotalBytes(raw: Long?): Long? =
        raw?.takeIf { it > 0L }

    fun sanitizeNonNegativeBytes(raw: Long?): Long? =
        raw?.takeIf { it >= 0L }

    fun calculateUsedBytes(totalBytes: Long?, availableBytes: Long?): Long? {
        if (totalBytes == null || availableBytes == null || totalBytes <= 0L || availableBytes < 0L) {
            return null
        }
        return (totalBytes - availableBytes).coerceIn(0L, totalBytes)
    }

    fun calculateUsagePercent(totalBytes: Long?, usedBytes: Long?): Int? {
        if (totalBytes == null || usedBytes == null || totalBytes <= 0L || usedBytes < 0L) {
            return null
        }
        return ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }

    /**
     * App-defined storage health classification (not an official Android classification):
     * - CRITICAL: usage >= 92% or available < 1 GiB.
     * - LOW: usage >= 85% or available < 3 GiB.
     * - MODERATE: usage >= 70%.
     * - HEALTHY: usage < 70%.
     * - UNKNOWN: total or available bytes unavailable/invalid.
     */
    fun classifyHealth(totalBytes: Long?, availableBytes: Long?): StorageHealthStatus {
        if (totalBytes == null || totalBytes <= 0L || availableBytes == null || availableBytes < 0L) {
            return StorageHealthStatus.UNKNOWN
        }
        val used = calculateUsedBytes(totalBytes, availableBytes) ?: return StorageHealthStatus.UNKNOWN
        val usagePercent = calculateUsagePercent(totalBytes, used) ?: return StorageHealthStatus.UNKNOWN

        return when {
            usagePercent >= 92 || availableBytes < ONE_GIB -> StorageHealthStatus.CRITICAL
            usagePercent >= 85 || availableBytes < THREE_GIB -> StorageHealthStatus.LOW
            usagePercent >= 70 -> StorageHealthStatus.MODERATE
            else -> StorageHealthStatus.HEALTHY
        }
    }

    fun mapVolumeState(rawState: String?): StorageVolumeState = when (rawState) {
        Environment.MEDIA_MOUNTED -> StorageVolumeState.MOUNTED
        Environment.MEDIA_MOUNTED_READ_ONLY -> StorageVolumeState.MOUNTED_READ_ONLY
        Environment.MEDIA_UNMOUNTED,
        Environment.MEDIA_CHECKING,
        Environment.MEDIA_EJECTING -> StorageVolumeState.UNMOUNTED
        Environment.MEDIA_REMOVED,
        Environment.MEDIA_BAD_REMOVAL,
        Environment.MEDIA_NOFS,
        Environment.MEDIA_SHARED,
        Environment.MEDIA_UNMOUNTABLE -> StorageVolumeState.UNAVAILABLE
        else -> StorageVolumeState.UNKNOWN
    }

    fun buildRecommendations(health: StorageHealthStatus): List<String> = when (health) {
        StorageHealthStatus.CRITICAL,
        StorageHealthStatus.LOW -> listOf(
            "Review large media files in your gallery or file manager",
            "Review Downloads for old installers or archives",
            "Check application storage usage in Android Settings",
            "Review app cache through Android app settings"
        )
        StorageHealthStatus.MODERATE -> listOf(
            "Periodically review large videos and downloads",
            "Check unused apps or cached media in Android Settings"
        )
        StorageHealthStatus.HEALTHY -> listOf(
            "Storage headroom is healthy — no immediate action needed"
        )
        StorageHealthStatus.UNKNOWN -> listOf(
            "Refresh or check Android storage settings for full breakdown"
        )
    }

    fun formatBytesReadable(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Not available"
        return when {
            bytes >= BYTES_PER_GB -> String.format(Locale.US, "%.2f GB", bytes / BYTES_PER_GB)
            bytes >= BYTES_PER_MB -> String.format(Locale.US, "%.1f MB", bytes / BYTES_PER_MB)
            bytes >= BYTES_PER_KB -> String.format(Locale.US, "%.0f KB", bytes / BYTES_PER_KB)
            else -> "$bytes B"
        }
    }

    fun formatBytesAsMb(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Not available"
        return String.format(Locale.US, "%.0f MB", bytes / BYTES_PER_MB)
    }
}

