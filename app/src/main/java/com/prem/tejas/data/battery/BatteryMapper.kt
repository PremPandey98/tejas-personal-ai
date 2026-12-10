package com.prem.tejas.data.battery

import android.os.BatteryManager
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource

object BatteryMapper {

    fun mapChargingStatus(status: Int): BatteryChargingStatus = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> BatteryChargingStatus.CHARGING
        BatteryManager.BATTERY_STATUS_DISCHARGING -> BatteryChargingStatus.DISCHARGING
        BatteryManager.BATTERY_STATUS_FULL -> BatteryChargingStatus.FULL
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> BatteryChargingStatus.NOT_CHARGING
        else -> BatteryChargingStatus.UNKNOWN
    }

    fun mapPowerSource(plugged: Int): BatteryPowerSource = when {
        (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> BatteryPowerSource.AC
        (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> BatteryPowerSource.USB
        (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> BatteryPowerSource.WIRELESS
        (plugged and BatteryManager.BATTERY_PLUGGED_DOCK) != 0 -> BatteryPowerSource.DOCK
        else -> BatteryPowerSource.UNKNOWN
    }

    fun mapHealthStatus(health: Int): BatteryHealthStatus = when (health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealthStatus.GOOD
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealthStatus.OVERHEAT
        BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealthStatus.DEAD
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealthStatus.OVER_VOLTAGE
        BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealthStatus.COLD
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> BatteryHealthStatus.UNSPECIFIED_FAILURE
        else -> BatteryHealthStatus.UNKNOWN
    }

    fun computePercentage(level: Int?, scale: Int?, capacityFallback: Int?): Int? {
        if (level != null && scale != null && level >= 0 && scale > 0) {
            return ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        }
        return capacityFallback?.takeIf { it in 0..100 }
    }

    fun convertTemperatureTenthsToCelsius(tenths: Int?): Float? {
        if (tenths == null || tenths == Int.MIN_VALUE || tenths <= -2730) return null
        return tenths / 10f
    }

    fun convertMillivoltsToVolts(millivolts: Int?): Float? {
        if (millivolts == null || millivolts == Int.MIN_VALUE || millivolts <= 0) return null
        return millivolts / 1000f
    }

    fun sanitizeLongProperty(raw: Long, allowNegative: Boolean = false): Long? {
        if (raw == Long.MIN_VALUE || raw == Int.MIN_VALUE.toLong()) return null
        if (!allowNegative && raw <= 0L) return null
        return raw
    }

    fun sanitizeCapacityProperty(raw: Int): Int? {
        if (raw == Int.MIN_VALUE || raw !in 0..100) return null
        return raw
    }
}

