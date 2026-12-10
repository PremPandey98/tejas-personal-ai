package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

enum class BatteryChargingStatus {
    CHARGING,
    DISCHARGING,
    FULL,
    NOT_CHARGING,
    UNKNOWN
}

enum class BatteryPowerSource {
    AC,
    USB,
    WIRELESS,
    DOCK,
    UNKNOWN
}

enum class BatteryHealthStatus {
    GOOD,
    OVERHEAT,
    DEAD,
    OVER_VOLTAGE,
    COLD,
    UNSPECIFIED_FAILURE,
    UNKNOWN
}

@Immutable
data class BatterySnapshot(
    val percentage: Int?,
    val level: Int?,
    val scale: Int?,
    val isPresent: Boolean?,
    val chargingStatus: BatteryChargingStatus,
    val powerSource: BatteryPowerSource,
    val isCharging: Boolean,
    val healthStatus: BatteryHealthStatus,
    val temperatureCelsius: Float?,
    val voltageVolts: Float?,
    val technology: String?,
    val chargeCounterMicroAh: Long?,
    val currentNowMicroA: Long?,
    val currentAverageMicroA: Long?,
    val energyCounterNwh: Long?,
    val capacityPercent: Int?,
    val chargeTimeRemainingMillis: Long?,
    val refreshedAtMillis: Long
)

