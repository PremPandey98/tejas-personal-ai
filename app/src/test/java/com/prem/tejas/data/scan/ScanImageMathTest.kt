package com.prem.tejas.data.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanImageMathTest {

    @Test
    fun `calculateScaledDimensions preserves aspect ratio and respects max side`() {
        val dims = ScanImageMath.calculateScaledDimensions(4000, 3000, maxSidePx = 2000)
        assertEquals(2000, dims.width)
        assertEquals(1500, dims.height)

        val small = ScanImageMath.calculateScaledDimensions(800, 600, maxSidePx = 2000)
        assertEquals(800, small.width)
        assertEquals(600, small.height)
    }

    @Test
    fun `calculateInSampleSize subsamples huge camera resolutions`() {
        assertEquals(1, ScanImageMath.calculateInSampleSize(1920, 1080, maxSidePx = 2048))
        assertTrue(ScanImageMath.calculateInSampleSize(8000, 6000, maxSidePx = 2048) >= 2)
    }

    @Test
    fun `normalizeRotationDegrees wraps negative and over-360 angles`() {
        assertEquals(0, ScanImageMath.normalizeRotationDegrees(360))
        assertEquals(90, ScanImageMath.normalizeRotationDegrees(450))
        assertEquals(270, ScanImageMath.normalizeRotationDegrees(-90))
    }
}

