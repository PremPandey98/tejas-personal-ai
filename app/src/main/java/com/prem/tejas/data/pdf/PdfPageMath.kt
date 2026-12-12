package com.prem.tejas.data.pdf

import kotlin.math.roundToInt

/**
 * Pure Kotlin helpers for PDF page bounds, scaled bitmap sizing, and zoom clamping.
 */
object PdfPageMath {

    const val MIN_ZOOM = 1.0f
    const val MAX_ZOOM = 4.0f
    const val MAX_BITMAP_SIDE_PX = 2048

    data class BitmapDimensions(
        val widthPx: Int,
        val heightPx: Int
    )

    fun calculateBitmapSize(
        pageWidthPts: Int,
        pageHeightPts: Int,
        targetWidthPx: Int,
        maxSidePx: Int = MAX_BITMAP_SIDE_PX
    ): BitmapDimensions {
        val safePageW = pageWidthPts.coerceAtLeast(1)
        val safePageH = pageHeightPts.coerceAtLeast(1)
        val safeTargetW = targetWidthPx.coerceIn(256, maxSidePx)

        val aspect = safePageH.toDouble() / safePageW.toDouble()
        var width = safeTargetW
        var height = (width * aspect).roundToInt().coerceAtLeast(1)

        if (height > maxSidePx) {
            height = maxSidePx
            width = (height / aspect).roundToInt().coerceAtLeast(1)
        }
        return BitmapDimensions(widthPx = width, heightPx = height)
    }

    fun clampPageIndex(index: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        return index.coerceIn(0, pageCount - 1)
    }

    fun parseOneBasedPageInput(rawInput: String, pageCount: Int): Int? {
        if (pageCount <= 0) return null
        val parsed = rawInput.trim().toIntOrNull() ?: return null
        if (parsed !in 1..pageCount) return null
        return parsed - 1
    }

    fun clampZoom(scale: Float): Float = scale.coerceIn(MIN_ZOOM, MAX_ZOOM)
}

