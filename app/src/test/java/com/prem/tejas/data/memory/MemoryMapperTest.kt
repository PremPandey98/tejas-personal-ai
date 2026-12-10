package com.prem.tejas.data.memory

import com.prem.tejas.domain.model.MemoryPressureLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemoryMapperTest {

    @Test
    fun calculateUsedAndPercentage_computesCorrectly() {
        val total = 12L * 1024 * 1024 * 1024 // 12 GB
        val avail = 3L * 1024 * 1024 * 1024  // 3 GB
        val used = MemoryMapper.calculateUsedBytes(total, avail)
        assertEquals(9L * 1024 * 1024 * 1024, used)
        assertEquals(75, MemoryMapper.calculateUsagePercent(total, used))
    }

    @Test
    fun invalidOrZeroTotalAndNegativeReadings_returnNull() {
        assertNull(MemoryMapper.sanitizeTotalBytes(0L))
        assertNull(MemoryMapper.sanitizeTotalBytes(-1024L))
        assertNull(MemoryMapper.sanitizeNonNegativeBytes(-1L))
        assertNull(MemoryMapper.sanitizeKb(-5))
        assertNull(MemoryMapper.calculateUsedBytes(0L, 100L))
        assertNull(MemoryMapper.calculateUsedBytes(1000L, -10L))
        assertNull(MemoryMapper.calculateUsagePercent(0L, 100L))
    }

    @Test
    fun formatBytesAndKb_producesReadableStrings() {
        assertEquals("Not available", MemoryMapper.formatBytesReadable(null))
        assertEquals("Not available", MemoryMapper.formatBytesReadable(-1L))
        assertEquals("512 MB", MemoryMapper.formatBytesReadable(512L * 1024 * 1024))
        assertEquals("12.00 GB", MemoryMapper.formatBytesReadable(12L * 1024 * 1024 * 1024))
        assertEquals("512 KB", MemoryMapper.formatKbReadable(512))
        assertEquals("2.0 MB", MemoryMapper.formatKbReadable(2048))
        assertEquals("Not available", MemoryMapper.formatKbReadable(null))
    }

    @Test
    fun classifyPressure_handlesAllLevelsAndLowMemoryFlag() {
        val total = 10_000L
        val threshold = 1_000L

        assertEquals(
            MemoryPressureLevel.NORMAL,
            MemoryMapper.classifyPressure(total, 5_000L, threshold, false)
        )
        assertEquals(
            MemoryPressureLevel.MODERATE,
            MemoryMapper.classifyPressure(total, 3_000L, threshold, false)
        )
        assertEquals(
            MemoryPressureLevel.HIGH,
            MemoryMapper.classifyPressure(total, 1_500L, threshold, false)
        )
        assertEquals(
            MemoryPressureLevel.CRITICAL,
            MemoryMapper.classifyPressure(total, 900L, threshold, false)
        )
        assertEquals(
            MemoryPressureLevel.CRITICAL,
            MemoryMapper.classifyPressure(total, 5_000L, threshold, true)
        )
        assertEquals(
            MemoryPressureLevel.UNKNOWN,
            MemoryMapper.classifyPressure(0L, null, null, false)
        )
    }
}

