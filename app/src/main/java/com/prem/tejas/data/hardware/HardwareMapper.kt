package com.prem.tejas.data.hardware

import android.hardware.Sensor
import android.os.PowerManager
import android.view.Surface
import com.prem.tejas.domain.model.ThermalStatusLevel
import java.util.Locale

object HardwareMapper {

    private const val LONG_RUNNING_THRESHOLD_MILLIS = 7L * 24L * 60L * 60L * 1000L

    fun sanitizeField(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }

    fun mapThermalStatus(status: Int?): ThermalStatusLevel = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> ThermalStatusLevel.NONE
        PowerManager.THERMAL_STATUS_LIGHT -> ThermalStatusLevel.LIGHT
        PowerManager.THERMAL_STATUS_MODERATE -> ThermalStatusLevel.MODERATE
        PowerManager.THERMAL_STATUS_SEVERE -> ThermalStatusLevel.SEVERE
        PowerManager.THERMAL_STATUS_CRITICAL -> ThermalStatusLevel.CRITICAL
        PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalStatusLevel.EMERGENCY
        PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalStatusLevel.SHUTDOWN
        else -> ThermalStatusLevel.UNAVAILABLE
    }

    fun isThermalWarning(level: ThermalStatusLevel): Boolean = when (level) {
        ThermalStatusLevel.MODERATE,
        ThermalStatusLevel.SEVERE,
        ThermalStatusLevel.CRITICAL,
        ThermalStatusLevel.EMERGENCY,
        ThermalStatusLevel.SHUTDOWN -> true
        else -> false
    }

    fun mapRotationDegrees(rotation: Int?): Int? = when (rotation) {
        Surface.ROTATION_0 -> 0
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> null
    }

    @Suppress("DEPRECATION")
    fun mapSensorTypeName(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_LIGHT -> "Light"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Acceleration"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Humidity"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Ambient Temperature"
        Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> "Uncalibrated Magnetometer"
        Sensor.TYPE_GAME_ROTATION_VECTOR -> "Game Rotation Vector"
        Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> "Uncalibrated Gyroscope"
        Sensor.TYPE_SIGNIFICANT_MOTION -> "Significant Motion"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> "Geomagnetic Rotation"
        Sensor.TYPE_HEART_RATE -> "Heart Rate"
        Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> "Uncalibrated Accelerometer"
        Sensor.TYPE_HINGE_ANGLE -> "Hinge Angle"
        else -> "Sensor ($type)"
    }

    fun isLongRunningDevice(elapsedRealtimeMillis: Long): Boolean =
        elapsedRealtimeMillis >= LONG_RUNNING_THRESHOLD_MILLIS

    fun formatDuration(millis: Long): String {
        if (millis < 0L) return "Not available"
        val totalSeconds = millis / 1000L
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            days > 0L -> String.format(Locale.US, "%dd %dh %dm", days, hours, minutes)
            hours > 0L -> String.format(Locale.US, "%dh %dm %ds", hours, minutes, seconds)
            minutes > 0L -> String.format(Locale.US, "%dm %ds", minutes, seconds)
            else -> String.format(Locale.US, "%ds", seconds)
        }
    }

    fun parseCpuInfoProcessor(cpuInfoText: String?): String? {
        if (cpuInfoText.isNullOrBlank()) return null
        val lines = cpuInfoText.lineSequence()
        for (prefix in listOf("Hardware", "model name")) {
            val match = lines.firstOrNull { line ->
                line.trimStart().startsWith(prefix, ignoreCase = true) && line.contains(':')
            }
            if (match != null) {
                val value = match.substringAfter(':').trim()
                if (value.isNotEmpty() && !value.equals("unknown", ignoreCase = true)) {
                    return value
                }
            }
        }
        val processorLine = lines.firstOrNull { line ->
            line.trimStart().startsWith("Processor", ignoreCase = false) && line.contains(':')
        }
        if (processorLine != null) {
            val value = processorLine.substringAfter(':').trim()
            if (value.isNotEmpty() && !value.equals("unknown", ignoreCase = true) && value.any { !it.isDigit() }) {
                return value
            }
        }
        return null
    }
}

