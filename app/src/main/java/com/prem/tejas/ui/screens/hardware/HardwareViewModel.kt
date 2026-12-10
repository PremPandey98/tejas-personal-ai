package com.prem.tejas.ui.screens.hardware

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.repository.HardwareRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HardwareViewModel @Inject constructor(
    private val hardwareRepository: HardwareRepository
) : ViewModel() {

    private val manualSnapshot = MutableStateFlow<HardwareSnapshot?>(null)
    private val isSensorsExpanded = MutableStateFlow(false)
    private val isAdvancedExpanded = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val liveHardwareFlow = hardwareRepository.observeHardwareUpdates()
        .map<HardwareSnapshot, HardwareSnapshot?> { it }
        .onEach { live ->
            if (live != null) {
                val manual = manualSnapshot.value
                if (manual == null || live.refreshedAtMillis >= manual.refreshedAtMillis) {
                    manualSnapshot.value = live
                }
            }
        }
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to read hardware information."
            emit(null)
        }

    val uiState: StateFlow<HardwareUiState> = combine(
        liveHardwareFlow,
        manualSnapshot,
        isSensorsExpanded,
        isAdvancedExpanded,
        isRefreshing,
        errorMessage
    ) { values ->
        val live = values[0] as HardwareSnapshot?
        val manual = values[1] as HardwareSnapshot?
        val sensorsExpanded = values[2] as Boolean
        val advancedExpanded = values[3] as Boolean
        val refreshing = values[4] as Boolean
        val error = values[5] as String?

        val latest = when {
            manual != null && (live == null || manual.refreshedAtMillis >= live.refreshedAtMillis) -> manual
            else -> live
        }
        HardwareUiState(
            isLoading = false,
            snapshot = latest,
            isSensorsExpanded = sensorsExpanded,
            isAdvancedExpanded = advancedExpanded,
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HardwareUiState(isLoading = true)
    )

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            runCatching {
                hardwareRepository.getHardwareSnapshot()
            }.onSuccess { fresh ->
                manualSnapshot.value = fresh
                errorMessage.value = null
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to refresh hardware snapshot."
            }
            isRefreshing.value = false
        }
    }

    fun toggleSensorsExpanded() {
        isSensorsExpanded.value = !isSensorsExpanded.value
    }

    fun toggleAdvancedExpanded() {
        isAdvancedExpanded.value = !isAdvancedExpanded.value
    }

    fun dismissError() {
        errorMessage.value = null
    }
}

