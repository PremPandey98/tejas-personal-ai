package com.prem.tejas.ai.modelmanager.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DecimalByteFormatterTest {

    @Test
    fun `formats zero and sub-kilobyte values`() {
        assertEquals("0 B", DecimalByteFormatter.formatBytes(0L))
        assertEquals("1 B", DecimalByteFormatter.formatBytes(1L))
        assertEquals("512 B", DecimalByteFormatter.formatBytes(512L))
        assertEquals("999 B", DecimalByteFormatter.formatBytes(999L))
    }

    @Test
    fun `formats required decimal KB MB and GB examples accurately`() {
        assertEquals("1 KB", DecimalByteFormatter.formatBytes(1_000L))
        assertEquals("1 MB", DecimalByteFormatter.formatBytes(1_000_000L))
        assertEquals("807.69 MB", DecimalByteFormatter.formatBytes(807_694_464L))
        assertEquals("1 GB", DecimalByteFormatter.formatBytes(1_000_000_000L))
        assertEquals("1.12 GB", DecimalByteFormatter.formatBytes(1_117_320_736L))
        assertEquals("1.93 GB", DecimalByteFormatter.formatBytes(1_925_015_200L))
    }

    @Test
    fun `handles MB and GB rounding boundaries cleanly`() {
        assertEquals("999.99 KB", DecimalByteFormatter.formatBytes(999_994L))
        assertEquals("1 MB", DecimalByteFormatter.formatBytes(999_995L))
        assertEquals("999.99 MB", DecimalByteFormatter.formatBytes(999_994_999L))
        assertEquals("1 GB", DecimalByteFormatter.formatBytes(999_995_000L))
        assertEquals("1.50 GB", DecimalByteFormatter.formatBytes(1_500_000_000L))
    }

    @Test
    fun `handles very large byte counts without overflow`() {
        assertEquals("500000 GB", DecimalByteFormatter.formatBytes(500_000_000_000_000L))
        assertEquals("9223372036.85 GB", DecimalByteFormatter.formatBytes(Long.MAX_VALUE))
    }

    @Test
    fun `handles negative and null inputs safely`() {
        assertEquals("Unknown", DecimalByteFormatter.formatBytes(null))
        assertEquals("Unknown", DecimalByteFormatter.formatBytes(-1L))
        assertEquals("Unknown", DecimalByteFormatter.formatBytes(Long.MIN_VALUE))
        assertEquals("Not available", DecimalByteFormatter.formatBytes(-5L, invalidText = "Not available"))
        assertEquals("Not available", DecimalByteFormatter.formatAsMb(null, invalidText = "Not available"))
    }

    @Test
    fun `formats MB-only helper and transfer speeds using decimal units`() {
        assertEquals("256 MB", DecimalByteFormatter.formatAsMb(256_000_000L))
        assertNull(DecimalByteFormatter.formatSpeed(null))
        assertNull(DecimalByteFormatter.formatSpeed(0L))
        assertNull(DecimalByteFormatter.formatSpeed(-100L))
        assertEquals("500 KB/s", DecimalByteFormatter.formatSpeed(500_000L))
        assertEquals("12.50 MB/s", DecimalByteFormatter.formatSpeed(12_500_000L))
    }
}

