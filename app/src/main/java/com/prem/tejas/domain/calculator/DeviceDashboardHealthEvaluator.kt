package com.prem.tejas.domain.calculator

import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.DashboardAlert
import com.prem.tejas.domain.model.DashboardAlertSeverity
import com.prem.tejas.domain.model.DashboardTargetModule
import com.prem.tejas.domain.model.DeviceHealthEvaluation
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.OverallDeviceHealth
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.ThermalStatusLevel

/**
 * Pure rule-based evaluator for the unified Device Intelligence Dashboard.
 *
 * Decision rules:
 * - CRITICAL: Thermal SEVERE/CRITICAL/EMERGENCY/SHUTDOWN, Memory CRITICAL (or lowMemory),
 *   Storage CRITICAL, or Battery health problem (DEAD/OVERHEAT/OVER_VOLTAGE/COLD/UNSPECIFIED_FAILURE).
 * - ATTENTION_REQUIRED: Thermal MODERATE, Memory HIGH, or Storage LOW.
 * - GOOD: Thermal LIGHT, Memory MODERATE, or Storage MODERATE.
 * - HEALTHY: All available health signals are normal.
 * - UNKNOWN: No health signals are available from any module.
 * - Disconnected network emits an INFO alert only and never degrades OverallDeviceHealth.
 */
object DeviceDashboardHealthEvaluator {

    fun evaluate(
        battery: BatterySnapshot?,
        memory: MemorySnapshot?,
        storage: StorageSnapshot?,
        network: NetworkSnapshot?,
        hardware: HardwareSnapshot?
    ): DeviceHealthEvaluation {
        val alerts = LinkedHashMap<String, DashboardAlert>()

        val batteryHealth = battery?.healthStatus
        val hasBatteryIssue = batteryHealth != null && batteryHealth !in setOf(
            BatteryHealthStatus.GOOD,
            BatteryHealthStatus.UNKNOWN
        )
        if (hasBatteryIssue) {
            alerts["battery_health"] = DashboardAlert(
                id = "battery_health",
                module = DashboardTargetModule.BATTERY,
                severity = DashboardAlertSeverity.CRITICAL,
                title = "Battery health warning",
                reason = "Android reports battery health as ${batteryHealth.name.lowercase().replace('_', ' ')}."
            )
        }

        val memoryPressure = memory?.system?.pressureLevel
        val isLowMemory = memory?.system?.isLowMemory == true
        when {
            memoryPressure == MemoryPressureLevel.CRITICAL || isLowMemory -> {
                alerts["memory_critical"] = DashboardAlert(
                    id = "memory_critical",
                    module = DashboardTargetModule.MEMORY,
                    severity = DashboardAlertSeverity.CRITICAL,
                    title = "Memory pressure critical",
                    reason = "Available system RAM is at or below Android's low-memory threshold."
                )
            }
            memoryPressure == MemoryPressureLevel.HIGH -> {
                alerts["memory_high"] = DashboardAlert(
                    id = "memory_high",
                    module = DashboardTargetModule.MEMORY,
                    severity = DashboardAlertSeverity.WARNING,
                    title = "Memory usage high",
                    reason = "System RAM utilization is elevated (${memory.system.usagePercent ?: 0}%)."
                )
            }
        }

        val storageHealth = storage?.internal?.healthStatus
        when (storageHealth) {
            StorageHealthStatus.CRITICAL -> {
                alerts["storage_critical"] = DashboardAlert(
                    id = "storage_critical",
                    module = DashboardTargetModule.STORAGE,
                    severity = DashboardAlertSeverity.CRITICAL,
                    title = "Storage critically low",
                    reason = "Internal storage is nearly full (${storage.internal.usagePercent ?: 0}% used)."
                )
            }
            StorageHealthStatus.LOW -> {
                alerts["storage_low"] = DashboardAlert(
                    id = "storage_low",
                    module = DashboardTargetModule.STORAGE,
                    severity = DashboardAlertSeverity.WARNING,
                    title = "Storage running low",
                    reason = "Internal storage usage is ${storage.internal.usagePercent ?: 0}%."
                )
            }
            else -> Unit
        }

        val thermalStatus = hardware?.thermal?.status
        when (thermalStatus) {
            ThermalStatusLevel.SEVERE,
            ThermalStatusLevel.CRITICAL,
            ThermalStatusLevel.EMERGENCY,
            ThermalStatusLevel.SHUTDOWN -> {
                alerts["thermal_severe"] = DashboardAlert(
                    id = "thermal_severe",
                    module = DashboardTargetModule.HARDWARE,
                    severity = DashboardAlertSeverity.CRITICAL,
                    title = "Thermal warning active",
                    reason = "Android reports ${thermalStatus.name.lowercase()} thermal throttling."
                )
            }
            ThermalStatusLevel.MODERATE -> {
                alerts["thermal_moderate"] = DashboardAlert(
                    id = "thermal_moderate",
                    module = DashboardTargetModule.HARDWARE,
                    severity = DashboardAlertSeverity.WARNING,
                    title = "Device warming up",
                    reason = "Android thermal status is moderate."
                )
            }
            else -> Unit
        }

        if (network != null && !network.overview.isConnected) {
            alerts["network_disconnected"] = DashboardAlert(
                id = "network_disconnected",
                module = DashboardTargetModule.NETWORK,
                severity = DashboardAlertSeverity.INFO,
                title = "Network disconnected",
                reason = "No active Wi-Fi or cellular connection. Device hardware health is unaffected."
            )
        }

        val availableCoreModules = listOfNotNull(battery, memory, storage, hardware).size
        val isPartialData = availableCoreModules in 1..3 || network == null

        val overallStatus = when {
            availableCoreModules == 0 -> OverallDeviceHealth.UNKNOWN
            hasBatteryIssue ||
                memoryPressure == MemoryPressureLevel.CRITICAL ||
                isLowMemory ||
                storageHealth == StorageHealthStatus.CRITICAL ||
                thermalStatus in setOf(
                    ThermalStatusLevel.SEVERE,
                    ThermalStatusLevel.CRITICAL,
                    ThermalStatusLevel.EMERGENCY,
                    ThermalStatusLevel.SHUTDOWN
                ) -> OverallDeviceHealth.CRITICAL

            memoryPressure == MemoryPressureLevel.HIGH ||
                storageHealth == StorageHealthStatus.LOW ||
                thermalStatus == ThermalStatusLevel.MODERATE -> OverallDeviceHealth.ATTENTION_REQUIRED

            memoryPressure == MemoryPressureLevel.MODERATE ||
                storageHealth == StorageHealthStatus.MODERATE ||
                thermalStatus == ThermalStatusLevel.LIGHT -> OverallDeviceHealth.GOOD

            else -> OverallDeviceHealth.HEALTHY
        }

        val summary = when (overallStatus) {
            OverallDeviceHealth.HEALTHY -> if (isPartialData) {
                "Available device telemetry looks healthy (partial data)"
            } else {
                "All monitored device systems are operating normally"
            }
            OverallDeviceHealth.GOOD -> "Device systems are in good condition"
            OverallDeviceHealth.ATTENTION_REQUIRED -> "One or more resources need attention"
            OverallDeviceHealth.CRITICAL -> "Critical resource or thermal condition detected"
            OverallDeviceHealth.UNKNOWN -> "Device health telemetry is currently unavailable"
        }

        return DeviceHealthEvaluation(
            status = overallStatus,
            summary = summary,
            isPartialData = isPartialData,
            alerts = alerts.values.toList()
        )
    }
}
