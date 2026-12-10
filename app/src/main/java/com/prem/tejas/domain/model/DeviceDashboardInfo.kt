package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

enum class OverallDeviceHealth {
    HEALTHY,
    GOOD,
    ATTENTION_REQUIRED,
    CRITICAL,
    UNKNOWN
}

enum class DashboardAlertSeverity {
    INFO,
    WARNING,
    CRITICAL
}

enum class DashboardTargetModule {
    BATTERY,
    MEMORY,
    STORAGE,
    NETWORK,
    HARDWARE
}

@Immutable
data class DashboardAlert(
    val id: String,
    val module: DashboardTargetModule,
    val severity: DashboardAlertSeverity,
    val title: String,
    val reason: String
)

@Immutable
data class DeviceHealthEvaluation(
    val status: OverallDeviceHealth,
    val summary: String,
    val isPartialData: Boolean,
    val alerts: List<DashboardAlert>
)

@Immutable
sealed interface DashboardModuleData<out T> {
    data object Loading : DashboardModuleData<Nothing>
    data class Available<T>(val data: T) : DashboardModuleData<T>
    data class Unavailable(val reason: String) : DashboardModuleData<Nothing>
}

