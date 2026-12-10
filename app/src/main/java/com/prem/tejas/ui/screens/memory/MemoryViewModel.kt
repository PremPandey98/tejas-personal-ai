package com.prem.tejas.ui.screens.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.AppMemoryInfo
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
import com.prem.tejas.domain.repository.MemoryRepository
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
class MemoryViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository
) : ViewModel() {

    private val manualSnapshot = MutableStateFlow<MemorySnapshot?>(null)
    private val isAdvancedExpanded = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val liveMemoryFlow = memoryRepository.observeMemoryUpdates(intervalMillis = 6_000L)
        .onEach { live ->
            val manual = manualSnapshot.value
            if (manual == null || live.refreshedAtMillis >= manual.refreshedAtMillis) {
                manualSnapshot.value = live
            }
        }
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to read memory information."
            emit(
                MemorySnapshot(
                    system = SystemMemoryInfo(
                        totalBytes = null,
                        availableBytes = null,
                        usedBytes = null,
                        usagePercent = null,
                        thresholdBytes = null,
                        isLowMemory = null,
                        pressureLevel = MemoryPressureLevel.UNKNOWN
                    ),
                    app = AppMemoryInfo(
                        totalPssKb = null,
                        totalPrivateDirtyKb = null,
                        totalPrivateCleanKb = null,
                        dalvikPssKb = null,
                        nativePssKb = null,
                        otherPssKb = null,
                        runtimeUsedBytes = null,
                        runtimeMaxBytes = null,
                        nativeHeapAllocatedBytes = null,
                        nativeHeapSizeBytes = null
                    ),
                    refreshedAtMillis = System.currentTimeMillis()
                )
            )
        }

    val uiState: StateFlow<MemoryUiState> = combine(
        liveMemoryFlow,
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
        MemoryUiState(
            isLoading = false,
            snapshot = latest,
            isAdvancedExpanded = expanded,
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MemoryUiState(isLoading = true)
    )

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            runCatching {
                memoryRepository.getCurrentMemorySnapshot()
            }.onSuccess { fresh ->
                manualSnapshot.value = fresh
                errorMessage.value = null
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to refresh memory status."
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

