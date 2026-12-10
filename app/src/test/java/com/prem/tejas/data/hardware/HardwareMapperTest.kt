package com.prem.tejas.data.hardware

import android.hardware.Sensor
import android.os.PowerManager
import android.view.Surface
import com.prem.tejas.domain.model.ThermalStatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareMapperTest {

    @Test
    fun sanitizeField_rejectsBlankAndUnknown() {
        assertNull(HardwareMapper.sanitizeField(null))
        assertNull(HardwareMapper.sanitizeField("   "))
        assertNull(HardwareMapper.sanitizeField("unknown"))
        assertEquals("Snapdragon 8+ Gen 1", HardwareMapper.sanitizeField(" Snapdragon 8+ Gen 1 "))
    }

    @Test
    fun mapThermalStatus_mapsAllLevelsAndWarningFlag() {
        assertEquals(ThermalStatusLevel.NONE, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_NONE))
        assertEquals(ThermalStatusLevel.LIGHT, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_LIGHT))
        assertEquals(ThermalStatusLevel.MODERATE, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_MODERATE))
        assertEquals(ThermalStatusLevel.SEVERE, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_SEVERE))
        assertEquals(ThermalStatusLevel.CRITICAL, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_CRITICAL))
        assertEquals(ThermalStatusLevel.EMERGENCY, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_EMERGENCY))
        assertEquals(ThermalStatusLevel.SHUTDOWN, HardwareMapper.mapThermalStatus(PowerManager.THERMAL_STATUS_SHUTDOWN))
        assertEquals(ThermalStatusLevel.UNAVAILABLE, HardwareMapper.mapThermalStatus(null))
        assertEquals(ThermalStatusLevel.UNAVAILABLE, HardwareMapper.mapThermalStatus(999))

        assertFalse(HardwareMapper.isThermalWarning(ThermalStatusLevel.NONE))
        assertFalse(HardwareMapper.isThermalWarning(ThermalStatusLevel.LIGHT))
        assertTrue(HardwareMapper.isThermalWarning(ThermalStatusLevel.MODERATE))
        assertTrue(HardwareMapper.isThermalWarning(ThermalStatusLevel.CRITICAL))
        assertFalse(HardwareMapper.isThermalWarning(ThermalStatusLevel.UNAVAILABLE))
    }

    @Test
    fun mapRotationAndSensorType_mapsCorrectly() {
        assertEquals(0, HardwareMapper.mapRotationDegrees(Surface.ROTATION_0))
        assertEquals(90, HardwareMapper.mapRotationDegrees(Surface.ROTATION_90))
        assertEquals(180, HardwareMapper.mapRotationDegrees(Surface.ROTATION_180))
        assertEquals(270, HardwareMapper.mapRotationDegrees(Surface.ROTATION_270))
        assertNull(HardwareMapper.mapRotationDegrees(null))

        assertEquals("Accelerometer", HardwareMapper.mapSensorTypeName(Sensor.TYPE_ACCELEROMETER))
        assertEquals("Gyroscope", HardwareMapper.mapSensorTypeName(Sensor.TYPE_GYROSCOPE))
        assertEquals("Sensor (9999)", HardwareMapper.mapSensorTypeName(9999))
    }

    @Test
    fun formatDurationAndLongRunning_computesCorrectly() {
        assertEquals("Not available", HardwareMapper.formatDuration(-1L))
        assertEquals("45s", HardwareMapper.formatDuration(45_000L))
        assertEquals("2m 5s", HardwareMapper.formatDuration(125_000L))
        assertEquals("1h 1m 0s", HardwareMapper.formatDuration(3_660_000L))
        assertEquals("2d 3h 0m", HardwareMapper.formatDuration(((2 * 24 + 3) * 3600L) * 1000L))

        assertFalse(HardwareMapper.isLongRunningDevice(3_600_000L))
        assertTrue(HardwareMapper.isLongRunningDevice(8L * 24 * 3600 * 1000L))
    }

    @Test
    fun parseCpuInfoProcessor_extractsHardwareOrFallsBackToNull() {
        val sample = """
            processor : 0
            BogoMIPS  : 38.40
            Hardware  : Qualcomm Technologies, Inc TARO
        """.trimIndent()
        assertEquals("Qualcomm Technologies, Inc TARO", HardwareMapper.parseCpuInfoProcessor(sample))
        assertNull(HardwareMapper.parseCpuInfoProcessor(null))
        assertNull(HardwareMapper.parseCpuInfoProcessor("processor : 0"))
    }
}

