package com.prem.tejas.data.memory

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Process
import com.prem.tejas.domain.model.AppMemoryInfo
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidMemoryDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    private val activityManager: ActivityManager?
        get() = context.getSystemService(ActivityManager::class.java)

    fun readSnapshot(): MemorySnapshot {
        val am = activityManager
        val systemInfo = readSystemMemory(am)
        val appInfo = readAppMemory(am)
        return MemorySnapshot(
            system = systemInfo,
            app = appInfo,
            refreshedAtMillis = System.currentTimeMillis()
        )
    }

    private fun readSystemMemory(am: ActivityManager?): SystemMemoryInfo {
        if (am == null) {
            return SystemMemoryInfo(
                totalBytes = null,
                availableBytes = null,
                usedBytes = null,
                usagePercent = null,
                thresholdBytes = null,
                isLowMemory = null,
                pressureLevel = MemoryMapper.classifyPressure(null, null, null, null)
            )
        }

        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val total = MemoryMapper.sanitizeTotalBytes(memInfo.totalMem)
        val available = MemoryMapper.sanitizeNonNegativeBytes(memInfo.availMem)
        val used = MemoryMapper.calculateUsedBytes(total, available)
        val usagePercent = MemoryMapper.calculateUsagePercent(total, used)
        val threshold = MemoryMapper.sanitizeNonNegativeBytes(memInfo.threshold)
        val isLowMemory = memInfo.lowMemory
        val pressure = MemoryMapper.classifyPressure(total, available, threshold, isLowMemory)

        return SystemMemoryInfo(
            totalBytes = total,
            availableBytes = available,
            usedBytes = used,
            usagePercent = usagePercent,
            thresholdBytes = threshold,
            isLowMemory = isLowMemory,
            pressureLevel = pressure
        )
    }

    private fun readAppMemory(am: ActivityManager?): AppMemoryInfo {
        val processInfo = runCatching {
            am?.getProcessMemoryInfo(intArrayOf(Process.myPid()))?.firstOrNull()
        }.getOrNull() ?: Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }

        val runtime = Runtime.getRuntime()
        val runtimeUsed = MemoryMapper.sanitizeNonNegativeBytes(
            runtime.totalMemory() - runtime.freeMemory()
        )
        val runtimeMax = MemoryMapper.sanitizeTotalBytes(runtime.maxMemory())
        val nativeAllocated = MemoryMapper.sanitizeNonNegativeBytes(Debug.getNativeHeapAllocatedSize())
        val nativeSize = MemoryMapper.sanitizeNonNegativeBytes(Debug.getNativeHeapSize())

        return AppMemoryInfo(
            totalPssKb = MemoryMapper.sanitizeKb(processInfo.totalPss),
            totalPrivateDirtyKb = MemoryMapper.sanitizeKb(processInfo.totalPrivateDirty),
            totalPrivateCleanKb = MemoryMapper.sanitizeKb(processInfo.totalPrivateClean),
            dalvikPssKb = MemoryMapper.sanitizeKb(processInfo.dalvikPss),
            nativePssKb = MemoryMapper.sanitizeKb(processInfo.nativePss),
            otherPssKb = MemoryMapper.sanitizeKb(processInfo.otherPss),
            runtimeUsedBytes = runtimeUsed,
            runtimeMaxBytes = runtimeMax,
            nativeHeapAllocatedBytes = nativeAllocated,
            nativeHeapSizeBytes = nativeSize
        )
    }
}

