package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

enum class ThermalStatusLevel {
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
    EMERGENCY,
    SHUTDOWN,
    UNAVAILABLE
}

@Immutable
data class DeviceIdentityInfo(
    val manufacturer: String?,
    val model: String?,
    val deviceName: String?,
    val product: String?,
    val brand: String?,
    val hardware: String?,
    val board: String?
)

@Immutable
data class AndroidSystemInfo(
    val androidVersion: String?,
    val apiLevel: Int,
    val codename: String?,
    val buildId: String?,
    val securityPatch: String?,
    val kernelVersion: String?,
    val supportedAbis: List<String>,
    val osArch: String?,
    val fingerprint: String?
)

@Immutable
data class CpuProcessorInfo(
    val socManufacturer: String?,
    val socModel: String?,
    val processorName: String?,
    val architecture: String?,
    val supportedAbis: List<String>,
    val coreCount: Int,
    val hardware: String?,
    val board: String?
)

@Immutable
data class GpuGraphicsInfo(
    val renderer: String?,
    val vendor: String?,
    val glEsVersion: String?,
    val glEsExtensions: List<String>
)

@Immutable
data class DisplayMetricsInfo(
    val physicalWidthPx: Int?,
    val physicalHeightPx: Int?,
    val logicalWidthPx: Int?,
    val logicalHeightPx: Int?,
    val density: Float?,
    val densityDpi: Int?,
    val refreshRateHz: Float?,
    val rotationDegrees: Int?,
    val currentModeSummary: String?,
    val supportedModes: List<String>
)

@Immutable
data class SensorSummaryInfo(
    val name: String,
    val typeName: String,
    val vendor: String,
    val version: Int,
    val maxRange: Float,
    val resolution: Float,
    val powerMa: Float,
    val isWakeUp: Boolean,
    val isDynamic: Boolean
)

@Immutable
data class ThermalStatusInfo(
    val status: ThermalStatusLevel,
    val isWarning: Boolean,
    val isApiSupported: Boolean,
    val sourceNote: String
)

@Immutable
data class UptimeBootInfo(
    val uptimeMillis: Long,
    val elapsedRealtimeMillis: Long,
    val estimatedBootTimeMillis: Long,
    val isLongRunning: Boolean
)

@Immutable
data class HardwareSnapshot(
    val device: DeviceIdentityInfo,
    val system: AndroidSystemInfo,
    val cpu: CpuProcessorInfo,
    val gpu: GpuGraphicsInfo,
    val display: DisplayMetricsInfo,
    val sensors: List<SensorSummaryInfo>,
    val thermal: ThermalStatusInfo,
    val uptime: UptimeBootInfo,
    val refreshedAtMillis: Long
)

