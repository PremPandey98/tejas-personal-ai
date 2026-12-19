package com.prem.tejas.ai.runtime.memory

import android.app.ActivityManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/** Process and system RAM snapshot in bytes. Unavailable values are `null`. */
data class ProcessMemorySnapshot(
    val availableSystemMemoryBytes: Long?,
    val peakRssBytes: Long?,
    val currentRssBytes: Long?
)

/** Abstraction for reading available system RAM and current process RSS cleanly in tests and on device. */
interface MemoryAvailabilityProvider {
    fun getAvailableSystemMemoryBytes(): Long?
    fun getProcessMemorySnapshot(): ProcessMemorySnapshot
}

/**
 * Android implementation querying [ActivityManager.MemoryInfo] and Linux `/proc/self/status` (`VmHWM`/`VmRSS`).
 */
class AndroidMemoryAvailabilityProvider @Inject constructor(
    @param:ApplicationContext private val context: Context
) : MemoryAvailabilityProvider {

    override fun getAvailableSystemMemoryBytes(): Long? {
        val am = runCatching {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }.getOrNull() ?: return null
        val memInfo = ActivityManager.MemoryInfo()
        return runCatching {
            am.getMemoryInfo(memInfo)
            if (memInfo.availMem > 0L) memInfo.availMem else null
        }.getOrNull()
    }

    override fun getProcessMemorySnapshot(): ProcessMemorySnapshot {
        val avail = getAvailableSystemMemoryBytes()
        val statusFile = File("/proc/self/status")
        if (!statusFile.exists() || !statusFile.canRead()) {
            return ProcessMemorySnapshot(avail, null, null)
        }
        var vmHwmBytes: Long? = null
        var vmRssBytes: Long? = null
        runCatching {
            statusFile.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    when {
                        line.startsWith("VmHWM:") -> vmHwmBytes = parseStatusKbToBytes(line)
                        line.startsWith("VmRSS:") -> vmRssBytes = parseStatusKbToBytes(line)
                    }
                }
            }
        }
        return ProcessMemorySnapshot(
            availableSystemMemoryBytes = avail,
            peakRssBytes = vmHwmBytes,
            currentRssBytes = vmRssBytes
        )
    }

    private fun parseStatusKbToBytes(line: String): Long? {
        val kb = line.substringAfter(':').trim().substringBefore(' ').toLongOrNull() ?: return null
        return if (kb >= 0L) kb * 1024L else null
    }
}

