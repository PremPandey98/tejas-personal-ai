package com.prem.tejas.domain.calculator

import com.prem.tejas.domain.model.AndroidSystemInfo
import com.prem.tejas.domain.model.AppMemoryInfo
import com.prem.tejas.domain.model.AppStorageInfo
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.CpuProcessorInfo
import com.prem.tejas.domain.model.DashboardAlertSeverity
import com.prem.tejas.domain.model.DashboardTargetModule
import com.prem.tejas.domain.model.DeviceIdentityInfo
import com.prem.tejas.domain.model.DisplayMetricsInfo
import com.prem.tejas.domain.model.GpuGraphicsInfo
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.InternalStorageInfo
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.MobileNetworkInfo
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkOverview
import com.prem.tejas.domain.model.NetworkQualityInfo
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.AdvancedNetworkInfo
import com.prem.tejas.domain.model.OverallDeviceHealth
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
import com.prem.tejas.domain.model.ThermalStatusInfo
import com.prem.tejas.domain.model.ThermalStatusLevel
import com.prem.tejas.domain.model.UptimeBootInfo
import com.prem.tejas.domain.model.WifiNetworkInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceDashboardHealthEvaluatorTest {

    @Test
    fun allHealthyModules_evaluatesHealthyWithNoAlerts() {
        val result = DeviceDashboardHealthEvaluator.evaluate(
            battery = sampleBattery(),
            memory = sampleMemory(),
            storage = sampleStorage(),
            network = sampleNetwork(isConnected = true),
            hardware = sampleHardware()
        )
        assertEquals(OverallDeviceHealth.HEALTHY, result.status)
        assertFalse(result.isPartialData)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun disconnectedNetwork_emitsInfoAlertAndDoesNotDegradeHealth() {
        val result = DeviceDashboardHealthEvaluator.evaluate(
            battery = sampleBattery(),
            memory = sampleMemory(),
            storage = sampleStorage(),
            network = sampleNetwork(isConnected = false),
            hardware = sampleHardware()
        )
        assertEquals(OverallDeviceHealth.HEALTHY, result.status)
        assertEquals(1, result.alerts.size)
        assertEquals(DashboardAlertSeverity.INFO, result.alerts.first().severity)
        assertEquals(DashboardTargetModule.NETWORK, result.alerts.first().module)
    }

    @Test
    fun storageLowAndMemoryHigh_triggerAttentionRequiredAndWarnings() {
        val result = DeviceDashboardHealthEvaluator.evaluate(
            battery = sampleBattery(),
            memory = sampleMemory(pressure = MemoryPressureLevel.HIGH, usagePercent = 84),
            storage = sampleStorage(health = StorageHealthStatus.LOW, usagePercent = 88),
            network = sampleNetwork(isConnected = true),
            hardware = sampleHardware(thermal = ThermalStatusLevel.MODERATE)
        )
        assertEquals(OverallDeviceHealth.ATTENTION_REQUIRED, result.status)
        assertEquals(3, result.alerts.size)
        assertTrue(result.alerts.all { it.severity == DashboardAlertSeverity.WARNING })
    }

    @Test
    fun thermalSevereOrBatteryOverheatOrMemoryCritical_triggerCritical() {
        val result = DeviceDashboardHealthEvaluator.evaluate(
            battery = sampleBattery(health = BatteryHealthStatus.OVERHEAT),
            memory = sampleMemory(pressure = MemoryPressureLevel.CRITICAL, isLowMemory = true),
            storage = sampleStorage(health = StorageHealthStatus.CRITICAL),
            network = sampleNetwork(isConnected = true),
            hardware = sampleHardware(thermal = ThermalStatusLevel.SEVERE)
        )
        assertEquals(OverallDeviceHealth.CRITICAL, result.status)
        assertEquals(4, result.alerts.size)
        assertTrue(result.alerts.all { it.severity == DashboardAlertSeverity.CRITICAL })
    }

    @Test
    fun allMissingData_evaluatesUnknownAndPartialData() {
        val result = DeviceDashboardHealthEvaluator.evaluate(
            battery = null,
            memory = null,
            storage = null,
            network = null,
            hardware = null
        )
        assertEquals(OverallDeviceHealth.UNKNOWN, result.status)
        assertTrue(result.isPartialData)
    }

    companion object {
        fun sampleBattery(health: BatteryHealthStatus = BatteryHealthStatus.GOOD) = BatterySnapshot(
            percentage = 88,
            level = 88,
            scale = 100,
            isPresent = true,
            chargingStatus = BatteryChargingStatus.DISCHARGING,
            powerSource = BatteryPowerSource.UNKNOWN,
            isCharging = false,
            healthStatus = health,
            temperatureCelsius = 32.0f,
            voltageVolts = 4.15f,
            technology = "Li-poly",
            chargeCounterMicroAh = 3_500_000L,
            currentNowMicroA = -200_000L,
            currentAverageMicroA = null,
            energyCounterNwh = null,
            capacityPercent = 88,
            chargeTimeRemainingMillis = null,
            refreshedAtMillis = 1_000L
        )

        fun sampleMemory(
            pressure: MemoryPressureLevel = MemoryPressureLevel.NORMAL,
            usagePercent: Int = 55,
            isLowMemory: Boolean = false
        ) = MemorySnapshot(
            system = SystemMemoryInfo(
                totalBytes = 12L * 1024 * 1024 * 1024,
                availableBytes = 5L * 1024 * 1024 * 1024,
                usedBytes = 7L * 1024 * 1024 * 1024,
                usagePercent = usagePercent,
                thresholdBytes = 256L * 1024 * 1024,
                isLowMemory = isLowMemory,
                pressureLevel = pressure
            ),
            app = AppMemoryInfo(120_000, 80_000, 10_000, 20_000, 40_000, 60_000, 16_000_000L, 256_000_000L, 12_000_000L, 20_000_000L),
            refreshedAtMillis = 1_000L
        )

        fun sampleStorage(
            health: StorageHealthStatus = StorageHealthStatus.HEALTHY,
            usagePercent: Int = 50
        ) = StorageSnapshot(
            internal = InternalStorageInfo(
                totalBytes = 220L * 1024 * 1024 * 1024,
                availableBytes = 110L * 1024 * 1024 * 1024,
                freeBytes = 112L * 1024 * 1024 * 1024,
                usedBytes = 110L * 1024 * 1024 * 1024,
                usagePercent = usagePercent,
                blockSizeBytes = 4096L,
                totalBlocks = 57_000_000L,
                availableBlocks = 28_500_000L,
                healthStatus = health
            ),
            volumes = emptyList(),
            categories = emptyList(),
            appStorage = AppStorageInfo(100L, 0L, 0L, 0L, 500_000L, 500_100L),
            recommendations = emptyList(),
            refreshedAtMillis = 1_000L
        )

        fun sampleNetwork(isConnected: Boolean = true) = NetworkSnapshot(
            overview = NetworkOverview(
                isConnected = isConnected,
                connectionType = if (isConnected) NetworkConnectionType.WIFI else NetworkConnectionType.NONE,
                hasInternetCapability = isConnected,
                isInternetValidated = isConnected,
                isMetered = if (isConnected) false else null,
                isNotRestricted = if (isConnected) true else null,
                isCaptivePortal = if (isConnected) false else null,
                isSuspended = if (isConnected) false else null,
                isVpnActive = false,
                transports = if (isConnected) listOf("Wi-Fi") else emptyList()
            ),
            wifi = WifiNetworkInfo(true, isConnected, 866, "5 GHz", 5180, -45, "WPA2/WPA3-PSK"),
            mobile = MobileNetworkInfo(false, false, NetworkGeneration.UNKNOWN, null, null),
            quality = NetworkQualityInfo(70_000, 40_000, listOf("Internet", "Validated")),
            advanced = AdvancedNetworkInfo("wlan0", listOf("192.168.1.10/24"), listOf("192.168.1.1"), false, null, 1500),
            refreshedAtMillis = 1_000L
        )

        fun sampleHardware(thermal: ThermalStatusLevel = ThermalStatusLevel.NONE) = HardwareSnapshot(
            device = DeviceIdentityInfo("vivo", "I2217", "I2217", "I2217", "iQOO", "qcom", "taro"),
            system = AndroidSystemInfo("16", 36, "REL", "BUILD", "2026-07-01", "5.10", listOf("arm64-v8a"), "aarch64", "fp"),
            cpu = CpuProcessorInfo("QTI", "SM8475", null, "aarch64", listOf("arm64-v8a"), 8, "qcom", "taro"),
            gpu = GpuGraphicsInfo("Adreno (TM) 730", "Qualcomm", "OpenGL ES 3.2", emptyList()),
            display = DisplayMetricsInfo(1080, 2400, 1080, 2400, 2.75f, 440, 60f, 0, "1080x2400 @ 60 Hz", emptyList()),
            sensors = emptyList(),
            thermal = ThermalStatusInfo(thermal, thermal >= ThermalStatusLevel.MODERATE, true, "PowerManager"),
            uptime = UptimeBootInfo(3_600_000L, 7_200_000L, 1_700_000_000_000L, false),
            refreshedAtMillis = 1_000L
        )
    }
}

