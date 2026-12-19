package com.prem.tejas.data.storage

import android.os.Environment
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageVolumeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorageMapperTest {

    @Test
    fun calculateUsedAndUsagePercent_computesAccurately() {
        val total = 200L * 1024 * 1024 * 1024
        val avail = 50L * 1024 * 1024 * 1024
        val used = StorageMapper.calculateUsedBytes(total, avail)
        assertEquals(150L * 1024 * 1024 * 1024, used)
        assertEquals(75, StorageMapper.calculateUsagePercent(total, used))
    }

    @Test
    fun invalidOrZeroValues_returnNull() {
        assertNull(StorageMapper.sanitizeTotalBytes(0L))
        assertNull(StorageMapper.sanitizeTotalBytes(-100L))
        assertNull(StorageMapper.sanitizeNonNegativeBytes(-1L))
        assertNull(StorageMapper.calculateUsedBytes(0L, 100L))
        assertNull(StorageMapper.calculateUsedBytes(1000L, -5L))
        assertNull(StorageMapper.calculateUsagePercent(0L, 50L))
    }

    @Test
    fun formatBytesReadable_handlesUnitsAndNull() {
        assertEquals("Not available", StorageMapper.formatBytesReadable(null))
        assertEquals("Not available", StorageMapper.formatBytesReadable(-10L))
        assertEquals("512 B", StorageMapper.formatBytesReadable(512L))
        assertEquals("500 KB", StorageMapper.formatBytesReadable(500_000L))
        assertEquals("256 MB", StorageMapper.formatBytesReadable(256_000_000L))
        assertEquals("807.69 MB", StorageMapper.formatBytesReadable(807_694_464L))
        assertEquals("1.12 GB", StorageMapper.formatBytesReadable(1_117_320_736L))
        assertEquals("128 GB", StorageMapper.formatBytesReadable(128_000_000_000L))
    }

    @Test
    fun mapVolumeState_mapsMountedReadOnlyUnmountedUnavailableAndUnknown() {
        assertEquals(StorageVolumeState.MOUNTED, StorageMapper.mapVolumeState(Environment.MEDIA_MOUNTED))
        assertEquals(StorageVolumeState.MOUNTED_READ_ONLY, StorageMapper.mapVolumeState(Environment.MEDIA_MOUNTED_READ_ONLY))
        assertEquals(StorageVolumeState.UNMOUNTED, StorageMapper.mapVolumeState(Environment.MEDIA_UNMOUNTED))
        assertEquals(StorageVolumeState.UNAVAILABLE, StorageMapper.mapVolumeState(Environment.MEDIA_REMOVED))
        assertEquals(StorageVolumeState.UNKNOWN, StorageMapper.mapVolumeState(null))
    }

    @Test
    fun classifyHealth_handlesAllThresholds() {
        val total = 100L * 1024 * 1024 * 1024 // 100 GiB
        assertEquals(
            StorageHealthStatus.HEALTHY,
            StorageMapper.classifyHealth(total, 50L * 1024 * 1024 * 1024)
        )
        assertEquals(
            StorageHealthStatus.MODERATE,
            StorageMapper.classifyHealth(total, 25L * 1024 * 1024 * 1024)
        )
        assertEquals(
            StorageHealthStatus.LOW,
            StorageMapper.classifyHealth(total, 10L * 1024 * 1024 * 1024)
        )
        assertEquals(
            StorageHealthStatus.CRITICAL,
            StorageMapper.classifyHealth(total, 5L * 1024 * 1024 * 1024)
        )
        assertEquals(
            StorageHealthStatus.CRITICAL,
            StorageMapper.classifyHealth(10L * 1024 * 1024 * 1024, 512L * 1024 * 1024)
        )
        assertEquals(
            StorageHealthStatus.UNKNOWN,
            StorageMapper.classifyHealth(0L, null)
        )
    }
}

