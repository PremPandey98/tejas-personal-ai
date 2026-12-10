package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

enum class MemoryPressureLevel {
    NORMAL,
    MODERATE,
    HIGH,
    CRITICAL,
    UNKNOWN
}

@Immutable
data class SystemMemoryInfo(
    val totalBytes: Long?,
    /**
     * Reported by Android ActivityManager.MemoryInfo.availMem.
     * Includes reclaimable page cache and background app memory, not only completely unused RAM.
     */
    val availableBytes: Long?,
    val usedBytes: Long?,
    val usagePercent: Int?,
    val thresholdBytes: Long?,
    val isLowMemory: Boolean?,
    val pressureLevel: MemoryPressureLevel
)

@Immutable
data class AppMemoryInfo(
    val totalPssKb: Int?,
    val totalPrivateDirtyKb: Int?,
    val totalPrivateCleanKb: Int?,
    val dalvikPssKb: Int?,
    val nativePssKb: Int?,
    val otherPssKb: Int?,
    val runtimeUsedBytes: Long?,
    val runtimeMaxBytes: Long?,
    val nativeHeapAllocatedBytes: Long?,
    val nativeHeapSizeBytes: Long?
)

@Immutable
data class MemorySnapshot(
    val system: SystemMemoryInfo,
    val app: AppMemoryInfo,
    val refreshedAtMillis: Long
)

