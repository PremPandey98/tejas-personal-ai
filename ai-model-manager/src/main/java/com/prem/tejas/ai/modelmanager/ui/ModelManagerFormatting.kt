package com.prem.tejas.ai.modelmanager.ui

import com.prem.tejas.ai.modelmanager.util.DecimalByteFormatter

internal fun formatBytesHuman(bytes: Long?): String =
    DecimalByteFormatter.formatBytes(bytes, invalidText = "Unknown")

internal fun formatSpeedHuman(bytesPerSec: Long?): String? =
    DecimalByteFormatter.formatSpeed(bytesPerSec)

internal fun formatEtaHuman(etaSeconds: Long?): String? {
    if (etaSeconds == null || etaSeconds < 0L) return null
    return when {
        etaSeconds < 60L -> "${etaSeconds}s left"
        etaSeconds < 3600L -> "${etaSeconds / 60}m ${etaSeconds % 60}s left"
        else -> "${etaSeconds / 3600}h ${(etaSeconds % 3600) / 60}m left"
    }
}
