package com.prem.tejas.data.memory

import com.prem.tejas.domain.model.MemoryPressureLevel
import java.util.Locale

object MemoryMapper {

    private const val BYTES_PER_KB = 1024.0
    private const val BYTES_PER_MB = 1024.0 * 1024.0
    private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0

    fun sanitizeTotalBytes(raw: Long?): Long? =
        raw?.takeIf { it > 0L }

    fun sanitizeNonNegativeBytes(raw: Long?): Long? =
        raw?.takeIf { it >= 0L }

    fun sanitizeKb(raw: Int?): Int? =
        raw?.takeIf { it >= 0 }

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
     * App-defined memory pressure classification (not an official Android kernel pressure level):
     * - CRITICAL: Android lowMemory == true, availableBytes <= thresholdBytes (when threshold > 0), or usage >= 90%.
     * - HIGH: usage >= 80%, or availableBytes <= 2 * thresholdBytes (when threshold > 0).
     * - MODERATE: usage >= 65%.
     * - NORMAL: usage < 65%.
     * - UNKNOWN: total or available memory is unavailable/invalid.
     */
    fun classifyPressure(
        totalBytes: Long?,
        availableBytes: Long?,
        thresholdBytes: Long?,
        isLowMemory: Boolean?
    ): MemoryPressureLevel {
        if (totalBytes == null || totalBytes <= 0L || availableBytes == null || availableBytes < 0L) {
            return if (isLowMemory == true) MemoryPressureLevel.CRITICAL else MemoryPressureLevel.UNKNOWN
        }
        val used = calculateUsedBytes(totalBytes, availableBytes) ?: return MemoryPressureLevel.UNKNOWN
        val usagePercent = calculateUsagePercent(totalBytes, used) ?: return MemoryPressureLevel.UNKNOWN
        val validThreshold = thresholdBytes?.takeIf { it > 0L }

        return when {
            isLowMemory == true -> MemoryPressureLevel.CRITICAL
            validThreshold != null && availableBytes <= validThreshold -> MemoryPressureLevel.CRITICAL
            usagePercent >= 90 -> MemoryPressureLevel.CRITICAL
            usagePercent >= 80 -> MemoryPressureLevel.HIGH
            validThreshold != null && availableBytes <= validThreshold * 2L -> MemoryPressureLevel.HIGH
            usagePercent >= 65 -> MemoryPressureLevel.MODERATE
            else -> MemoryPressureLevel.NORMAL
        }
    }

    fun formatBytesReadable(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Not available"
        return when {
            bytes >= BYTES_PER_GB -> String.format(Locale.US, "%.2f GB", bytes / BYTES_PER_GB)
            bytes >= BYTES_PER_MB -> String.format(Locale.US, "%.0f MB", bytes / BYTES_PER_MB)
            else -> String.format(Locale.US, "%.0f KB", bytes / BYTES_PER_KB)
        }
    }

    fun formatBytesAsMb(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Not available"
        return String.format(Locale.US, "%.0f MB", bytes / BYTES_PER_MB)
    }

    fun formatKbReadable(kb: Int?): String {
        if (kb == null || kb < 0) return "Not available"
        return if (kb >= 1024) {
            String.format(Locale.US, "%.1f MB", kb / 1024.0)
        } else {
            "$kb KB"
        }
    }
}

