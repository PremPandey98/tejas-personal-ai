package com.prem.tejas.ui.screens.battery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.repository.BatteryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BatteryViewModel @Inject constructor(
    private val batteryRepository: BatteryRepository
) : ViewModel() {

    private val manualSnapshot = MutableStateFlow<BatterySnapshot?>(null)
    private val isAdvancedExpanded = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val liveBatteryFlow = batteryRepository.observeBatteryUpdates()
        .onEach { live ->
            // Clear stale manual snapshot when a newer broadcast arrives
            val manual = manualSnapshot.value
            if (manual == null || live.refreshedAtMillis >= manual.refreshedAtMillis) {
                manualSnapshot.value = live
            }
        }
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to read battery information."
            emit(
                BatterySnapshot(
                    percentage = null,
                    level = null,
                    scale = null,
                    isPresent = null,
                    chargingStatus = com.prem.tejas.domain.model.BatteryChargingStatus.UNKNOWN,
                    powerSource = com.prem.tejas.domain.model.BatteryPowerSource.UNKNOWN,
                    isCharging = false,
                    healthStatus = com.prem.tejas.domain.model.BatteryHealthStatus.UNKNOWN,
                    temperatureCelsius = null,
                    voltageVolts = null,
                    technology = null,
                    chargeCounterMicroAh = null,
                    currentNowMicroA = null,
                    currentAverageMicroA = null,
                    energyCounterNwh = null,
                    capacityPercent = null,
                    chargeTimeRemainingMillis = null,
                    refreshedAtMillis = System.currentTimeMillis()
                )
            )
        }

    val uiState: StateFlow<BatteryUiState> = combine(
        liveBatteryFlow,
        manualSnapshot,
        isAdvancedExpanded,
        isRefreshing,
        errorMessage
    ) { live, manual, expanded, refreshing, error ->
        val latest = if (manual != null && manual.refreshedAtMillis >= live.refreshedAtMillis) {
            manual
        } else {
            live
        }
        BatteryUiState(
            isLoading = false,
            snapshot = latest,
            isAdvancedExpanded = expanded,
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BatteryUiState(isLoading = true)
    )

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            runCatching {
                batteryRepository.getCurrentBatterySnapshot()
            }.onSuccess { fresh ->
                manualSnapshot.value = fresh
                errorMessage.value = null
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to refresh battery status."
            }
            isRefreshing.value = false
        }
    }

    fun toggleAdvancedMetrics() {
        isAdvancedExpanded.value = !isAdvancedExpanded.value
    }

    fun dismissError() {
        errorMessage.value = null
    }
}

