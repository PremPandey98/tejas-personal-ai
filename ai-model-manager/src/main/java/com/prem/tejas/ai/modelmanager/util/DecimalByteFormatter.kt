package com.prem.tejas.ai.modelmanager.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Formats byte sizes and transfer speeds using base-10 (SI decimal) units:
 * - 1 KB = 1,000 bytes
 * - 1 MB = 1,000,000 bytes
 * - 1 GB = 1,000,000,000 bytes
 */
object DecimalByteFormatter {

    const val BYTES_PER_KB = 1_000L
    const val BYTES_PER_MB = 1_000_000L
    const val BYTES_PER_GB = 1_000_000_000L

    private val BD_KB = BigDecimal(BYTES_PER_KB)
    private val BD_MB = BigDecimal(BYTES_PER_MB)
    private val BD_GB = BigDecimal(BYTES_PER_GB)
    private val BD_THOUSAND = BigDecimal(1_000)

    fun formatBytes(bytes: Long?, invalidText: String = "Unknown"): String {
        if (bytes == null || bytes < 0L) return invalidText
        if (bytes < BYTES_PER_KB) return "$bytes B"

        val bdBytes = BigDecimal.valueOf(bytes)
        if (bytes < BYTES_PER_MB) {
            val kb = bdBytes.divide(BD_KB, 2, RoundingMode.HALF_UP)
            if (kb >= BD_THOUSAND) return "1 MB"
            return "${formatTwoDecimals(kb)} KB"
        }
        if (bytes < BYTES_PER_GB) {
            val mb = bdBytes.divide(BD_MB, 2, RoundingMode.HALF_UP)
            if (mb >= BD_THOUSAND) return "1 GB"
            return "${formatTwoDecimals(mb)} MB"
        }
        val gb = bdBytes.divide(BD_GB, 2, RoundingMode.HALF_UP)
        return "${formatTwoDecimals(gb)} GB"
    }

    fun formatAsMb(bytes: Long?, invalidText: String = "Unknown"): String {
        if (bytes == null || bytes < 0L) return invalidText
        val mb = BigDecimal.valueOf(bytes).divide(BD_MB, 0, RoundingMode.HALF_UP)
        return "${mb.toPlainString()} MB"
    }

    fun formatSpeed(bytesPerSec: Long?): String? {
        if (bytesPerSec == null || bytesPerSec <= 0L) return null
        return "${formatBytes(bytesPerSec)}/s"
    }

    private fun formatTwoDecimals(value: BigDecimal): String {
        val scaled = value.setScale(2, RoundingMode.HALF_UP).toPlainString()
        return if (scaled.endsWith(".00")) scaled.dropLast(3) else scaled
    }
}

