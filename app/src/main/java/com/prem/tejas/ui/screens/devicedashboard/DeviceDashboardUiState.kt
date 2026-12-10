package com.prem.tejas.ui.screens.devicedashboard

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.DeviceHealthEvaluation
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.OverallDeviceHealth
import com.prem.tejas.domain.model.StorageSnapshot

@Immutable
data class DeviceDashboardUiState(
    val isLoading: Boolean = true,
    val battery: DashboardModuleData<BatterySnapshot> = DashboardModuleData.Loading,
    val memory: DashboardModuleData<MemorySnapshot> = DashboardModuleData.Loading,
    val storage: DashboardModuleData<StorageSnapshot> = DashboardModuleData.Loading,
    val network: DashboardModuleData<NetworkSnapshot> = DashboardModuleData.Loading,
    val hardware: DashboardModuleData<HardwareSnapshot> = DashboardModuleData.Loading,
    val healthEvaluation: DeviceHealthEvaluation = DeviceHealthEvaluation(
        status = OverallDeviceHealth.UNKNOWN,
        summary = "Loading device telemetry...",
        isPartialData = false,
        alerts = emptyList()
    ),
    val lastRefreshedAtMillis: Long? = null,
    val isRefreshing: Boolean = false
)

