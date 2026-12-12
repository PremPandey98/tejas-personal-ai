package com.prem.tejas.data.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class ScaledDimensions(
    val width: Int,
    val height: Int
)

object ScanImageMath {

    const val MAX_SCAN_SIDE_PX = 2048

    fun calculateScaledDimensions(
        width: Int,
        height: Int,
        maxSidePx: Int = MAX_SCAN_SIDE_PX
    ): ScaledDimensions {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val longest = max(safeW, safeH)
        if (longest <= maxSidePx) {
            return ScaledDimensions(safeW, safeH)
        }
        val ratio = maxSidePx.toFloat() / longest.toFloat()
        return ScaledDimensions(
            width = (safeW * ratio).roundToInt().coerceAtLeast(1),
            height = (safeH * ratio).roundToInt().coerceAtLeast(1)
        )
    }

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        maxSidePx: Int = MAX_SCAN_SIDE_PX
    ): Int {
        var inSampleSize = 1
        while ((rawWidth / inSampleSize) > maxSidePx * 2 ||
            (rawHeight / inSampleSize) > maxSidePx * 2
        ) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun normalizeRotationDegrees(degrees: Int): Int {
        val mod = degrees % 360
        return if (mod < 0) mod + 360 else mod
    }
}

object ScanImageProcessor {

    /**
     * Reads EXIF orientation, scales down to a memory-safe dimension, writes a normalized
     * JPEG file, and recycles all intermediate bitmaps.
     */
    fun normalizeCapturedFile(
        sourceFile: File,
        outputFile: File,
        enhanceContrast: Boolean = false
    ) {
        val exifDegrees = runCatching {
            when (ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)

        processImageFile(
            sourceFile = sourceFile,
            outputFile = outputFile,
            rotationDegrees = exifDegrees,
            enhanceContrast = enhanceContrast
        )
    }

    fun processImageFile(
        sourceFile: File,
        outputFile: File,
        rotationDegrees: Int = 0,
        enhanceContrast: Boolean = false
    ) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        val rawW = bounds.outWidth.coerceAtLeast(1)
        val rawH = bounds.outHeight.coerceAtLeast(1)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = ScanImageMath.calculateInSampleSize(rawW, rawH)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Unable to decode captured image.")

        var rotated: Bitmap? = null
        var scaled: Bitmap? = null
        var enhanced: Bitmap? = null
        try {
            val normalizedRot = ScanImageMath.normalizeRotationDegrees(rotationDegrees)
            rotated = if (normalizedRot != 0) {
                val matrix = Matrix().apply { postRotate(normalizedRot.toFloat()) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }

            val target = ScanImageMath.calculateScaledDimensions(rotated.width, rotated.height)
            scaled = if (target.width != rotated.width || target.height != rotated.height) {
                Bitmap.createScaledBitmap(rotated, target.width, target.height, true)
            } else {
                rotated
            }

            val finalBitmap = if (enhanceContrast) {
                enhanced = applyReadabilityContrast(scaled)
                enhanced
            } else {
                scaled
            }

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                out.flush()
            }
        } finally {
            if (enhanced != null && enhanced !== scaled && !enhanced.isRecycled) enhanced.recycle()
            if (scaled != null && scaled !== rotated && !scaled.isRecycled) scaled.recycle()
            if (rotated != null && rotated !== decoded && !rotated.isRecycled) rotated.recycle()
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    /**
     * Gentle readability boost (slight contrast + brightness lift) that keeps printed text crisp
     * without clipping highlights or destroying light gray ink.
     */
    private fun applyReadabilityContrast(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val contrast = 1.22f
        val translate = (-0.5f * contrast + 0.5f) * 255f + 8f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }
}
