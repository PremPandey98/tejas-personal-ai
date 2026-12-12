package com.prem.tejas.data.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfPageMathTest {

    @Test
    fun `calculateBitmapSize preserves aspect ratio and clamps oversized pages`() {
        val portrait = PdfPageMath.calculateBitmapSize(
            pageWidthPts = 612,
            pageHeightPts = 792,
            targetWidthPx = 1080
        )
        assertEquals(1080, portrait.widthPx)
        assertEquals(1398, portrait.heightPx)

        val tall = PdfPageMath.calculateBitmapSize(
            pageWidthPts = 100,
            pageHeightPts = 1000,
            targetWidthPx = 1080,
            maxSidePx = 2048
        )
        assertEquals(2048, tall.heightPx)
        assertEquals(205, tall.widthPx)
    }

    @Test
    fun `clampPageIndex enforces valid page boundaries`() {
        assertEquals(0, PdfPageMath.clampPageIndex(-5, 10))
        assertEquals(9, PdfPageMath.clampPageIndex(99, 10))
        assertEquals(4, PdfPageMath.clampPageIndex(4, 10))
        assertEquals(0, PdfPageMath.clampPageIndex(3, 0))
    }

    @Test
    fun `parseOneBasedPageInput validates bounds and invalid strings`() {
        assertEquals(0, PdfPageMath.parseOneBasedPageInput("1", 5))
        assertEquals(4, PdfPageMath.parseOneBasedPageInput(" 5 ", 5))
        assertNull(PdfPageMath.parseOneBasedPageInput("0", 5))
        assertNull(PdfPageMath.parseOneBasedPageInput("6", 5))
        assertNull(PdfPageMath.parseOneBasedPageInput("abc", 5))
        assertNull(PdfPageMath.parseOneBasedPageInput("1", 0))
    }

    @Test
    fun `clampZoom enforces min and max zoom`() {
        assertEquals(1.0f, PdfPageMath.clampZoom(0.2f), 0.001f)
        assertEquals(4.0f, PdfPageMath.clampZoom(10.0f), 0.001f)
        assertEquals(2.5f, PdfPageMath.clampZoom(2.5f), 0.001f)
    }
}

