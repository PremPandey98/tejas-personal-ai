package com.prem.tejas.data.battery

import android.os.BatteryManager
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryMapperTest {

    @Test
    fun mapChargingStatus_mapsAllSupportedStates() {
        assertEquals(
            BatteryChargingStatus.CHARGING,
            BatteryMapper.mapChargingStatus(BatteryManager.BATTERY_STATUS_CHARGING)
        )
        assertEquals(
            BatteryChargingStatus.DISCHARGING,
            BatteryMapper.mapChargingStatus(BatteryManager.BATTERY_STATUS_DISCHARGING)
        )
        assertEquals(
            BatteryChargingStatus.FULL,
            BatteryMapper.mapChargingStatus(BatteryManager.BATTERY_STATUS_FULL)
        )
        assertEquals(
            BatteryChargingStatus.NOT_CHARGING,
            BatteryMapper.mapChargingStatus(BatteryManager.BATTERY_STATUS_NOT_CHARGING)
        )
        assertEquals(
            BatteryChargingStatus.UNKNOWN,
            BatteryMapper.mapChargingStatus(BatteryManager.BATTERY_STATUS_UNKNOWN)
        )
    }

    @Test
    fun mapPowerSource_mapsAcUsbWirelessDockAndUnknown() {
        assertEquals(
            BatteryPowerSource.AC,
            BatteryMapper.mapPowerSource(BatteryManager.BATTERY_PLUGGED_AC)
        )
        assertEquals(
            BatteryPowerSource.USB,
            BatteryMapper.mapPowerSource(BatteryManager.BATTERY_PLUGGED_USB)
        )
        assertEquals(
            BatteryPowerSource.WIRELESS,
            BatteryMapper.mapPowerSource(BatteryManager.BATTERY_PLUGGED_WIRELESS)
        )
        assertEquals(
            BatteryPowerSource.DOCK,
            BatteryMapper.mapPowerSource(BatteryManager.BATTERY_PLUGGED_DOCK)
        )
        assertEquals(
            BatteryPowerSource.UNKNOWN,
            BatteryMapper.mapPowerSource(0)
        )
    }

    @Test
    fun mapHealthStatus_mapsKnownAndUnknown() {
        assertEquals(
            BatteryHealthStatus.GOOD,
            BatteryMapper.mapHealthStatus(BatteryManager.BATTERY_HEALTH_GOOD)
        )
        assertEquals(
            BatteryHealthStatus.OVERHEAT,
            BatteryMapper.mapHealthStatus(BatteryManager.BATTERY_HEALTH_OVERHEAT)
        )
        assertEquals(
            BatteryHealthStatus.UNKNOWN,
            BatteryMapper.mapHealthStatus(BatteryManager.BATTERY_HEALTH_UNKNOWN)
        )
    }

    @Test
    fun convertTemperatureTenthsToCelsius_handlesValidAndInvalid() {
        assertEquals(32.5f, BatteryMapper.convertTemperatureTenthsToCelsius(325)!!, 0.01f)
        assertEquals(0.0f, BatteryMapper.convertTemperatureTenthsToCelsius(0)!!, 0.01f)
        assertNull(BatteryMapper.convertTemperatureTenthsToCelsius(null))
        assertNull(BatteryMapper.convertTemperatureTenthsToCelsius(Int.MIN_VALUE))
        assertNull(BatteryMapper.convertTemperatureTenthsToCelsius(-3000))
    }

    @Test
    fun convertMillivoltsToVolts_handlesValidAndInvalid() {
        assertEquals(4.215f, BatteryMapper.convertMillivoltsToVolts(4215)!!, 0.001f)
        assertNull(BatteryMapper.convertMillivoltsToVolts(0))
        assertNull(BatteryMapper.convertMillivoltsToVolts(-100))
        assertNull(BatteryMapper.convertMillivoltsToVolts(Int.MIN_VALUE))
        assertNull(BatteryMapper.convertMillivoltsToVolts(null))
    }

    @Test
    fun sanitizeLongAndCapacityProperties_rejectsSentinelsAndInvalidValues() {
        assertNull(BatteryMapper.sanitizeLongProperty(Int.MIN_VALUE.toLong()))
        assertNull(BatteryMapper.sanitizeLongProperty(Long.MIN_VALUE))
        assertNull(BatteryMapper.sanitizeLongProperty(0L))
        assertEquals(-350_000L, BatteryMapper.sanitizeLongProperty(-350_000L, allowNegative = true))
        assertNull(BatteryMapper.sanitizeLongProperty(Int.MIN_VALUE.toLong(), allowNegative = true))
        assertEquals(4_850_000L, BatteryMapper.sanitizeLongProperty(4_850_000L))

        assertNull(BatteryMapper.sanitizeCapacityProperty(Int.MIN_VALUE))
        assertNull(BatteryMapper.sanitizeCapacityProperty(-1))
        assertNull(BatteryMapper.sanitizeCapacityProperty(101))
        assertEquals(84, BatteryMapper.sanitizeCapacityProperty(84))
    }

    @Test
    fun computePercentage_usesLevelScaleAndFallsBackSafely() {
        assertEquals(84, BatteryMapper.computePercentage(84, 100, null))
        assertEquals(50, BatteryMapper.computePercentage(1, 2, null))
        assertEquals(76, BatteryMapper.computePercentage(null, null, 76))
        assertNull(BatteryMapper.computePercentage(-1, 0, null))
    }
}

