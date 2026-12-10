package com.prem.tejas.ui.screens.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.AdvancedNetworkInfo
import com.prem.tejas.domain.model.MobileNetworkInfo
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkOverview
import com.prem.tejas.domain.model.NetworkQualityInfo
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.WifiNetworkInfo
import com.prem.tejas.domain.repository.NetworkRepository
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
class NetworkViewModel @Inject constructor(
    private val networkRepository: NetworkRepository
) : ViewModel() {

    private val manualSnapshot = MutableStateFlow<NetworkSnapshot?>(null)
    private val isAdvancedExpanded = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val liveNetworkFlow = networkRepository.observeNetworkUpdates()
        .onEach { live ->
            val manual = manualSnapshot.value
            if (manual == null || live.refreshedAtMillis >= manual.refreshedAtMillis) {
                manualSnapshot.value = live
            }
        }
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to read network status."
            emit(
                NetworkSnapshot(
                    overview = NetworkOverview(
                        isConnected = false,
                        connectionType = NetworkConnectionType.NONE,
                        hasInternetCapability = false,
                        isInternetValidated = false,
                        isMetered = null,
                        isNotRestricted = null,
                        isCaptivePortal = null,
                        isSuspended = null,
                        isVpnActive = false,
                        transports = emptyList()
                    ),
                    wifi = WifiNetworkInfo(null, false, null, null, null, null, null),
                    mobile = MobileNetworkInfo(false, null, NetworkGeneration.UNKNOWN, null, null),
                    quality = NetworkQualityInfo(null, null, emptyList()),
                    advanced = AdvancedNetworkInfo(null, emptyList(), emptyList(), null, null, null),
                    refreshedAtMillis = System.currentTimeMillis()
                )
            )
        }

    val uiState: StateFlow<NetworkUiState> = combine(
        liveNetworkFlow,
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
        NetworkUiState(
            isLoading = false,
            snapshot = latest,
            isAdvancedExpanded = expanded,
            isRefreshing = refreshing,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NetworkUiState(isLoading = true)
    )

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            runCatching {
                networkRepository.getCurrentNetworkSnapshot()
            }.onSuccess { fresh ->
                manualSnapshot.value = fresh
                errorMessage.value = null
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to refresh network status."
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

