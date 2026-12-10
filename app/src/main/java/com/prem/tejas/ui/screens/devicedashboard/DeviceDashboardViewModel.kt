package com.prem.tejas.ui.screens.devicedashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.calculator.DeviceDashboardHealthEvaluator
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.repository.BatteryRepository
import com.prem.tejas.domain.repository.HardwareRepository
import com.prem.tejas.domain.repository.MemoryRepository
import com.prem.tejas.domain.repository.NetworkRepository
import com.prem.tejas.domain.repository.StorageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import javax.inject.Inject

@HiltViewModel
class DeviceDashboardViewModel @Inject constructor(
    private val batteryRepository: BatteryRepository,
    private val memoryRepository: MemoryRepository,
    private val storageRepository: StorageRepository,
    private val networkRepository: NetworkRepository,
    private val hardwareRepository: HardwareRepository
) : ViewModel() {

    private val manualBattery = MutableStateFlow<DashboardModuleData<BatterySnapshot>?>(null)
    private val manualMemory = MutableStateFlow<DashboardModuleData<MemorySnapshot>?>(null)
    private val storageState = MutableStateFlow<DashboardModuleData<StorageSnapshot>>(DashboardModuleData.Loading)
    private val manualNetwork = MutableStateFlow<DashboardModuleData<NetworkSnapshot>?>(null)
    private val manualHardware = MutableStateFlow<DashboardModuleData<HardwareSnapshot>?>(null)
    private val isRefreshing = MutableStateFlow(false)

    init {
        refreshStorageOnly()
    }

    private val batteryFlow = batteryRepository.observeBatteryUpdates()
        .map<BatterySnapshot, DashboardModuleData<BatterySnapshot>> { DashboardModuleData.Available(it) }
        .onEach { manualBattery.value = null }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Battery unavailable")) }

    private val memoryFlow = memoryRepository.observeMemoryUpdates(intervalMillis = 8_000L)
        .map<MemorySnapshot, DashboardModuleData<MemorySnapshot>> { DashboardModuleData.Available(it) }
        .onEach { manualMemory.value = null }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Memory unavailable")) }

    private val networkFlow = networkRepository.observeNetworkUpdates()
        .map<NetworkSnapshot, DashboardModuleData<NetworkSnapshot>> { DashboardModuleData.Available(it) }
        .onEach { manualNetwork.value = null }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Network unavailable")) }

    private val hardwareFlow = hardwareRepository.observeHardwareUpdates()
        .map<HardwareSnapshot, DashboardModuleData<HardwareSnapshot>> { DashboardModuleData.Available(it) }
        .onEach { manualHardware.value = null }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Hardware unavailable")) }

    private val liveStreamsFlow = combine(
        batteryFlow,
        memoryFlow,
        storageState,
        networkFlow,
        hardwareFlow
    ) { b, m, s, n, h ->
        ModuleBundle(b, m, s, n, h)
    }

    private val manualOverridesFlow = combine(
        manualBattery,
        manualMemory,
        manualNetwork,
        manualHardware,
        isRefreshing
    ) { b, m, n, h, refreshing ->
        ManualOverrides(b, m, n, h, refreshing)
    }

    val uiState: StateFlow<DeviceDashboardUiState> = combine(
        liveStreamsFlow,
        manualOverridesFlow
    ) { live, overrides ->
        val battery = overrides.battery ?: live.battery
        val memory = overrides.memory ?: live.memory
        val storage = live.storage
        val network = overrides.network ?: live.network
        val hardware = overrides.hardware ?: live.hardware

        val batteryData = (battery as? DashboardModuleData.Available)?.data
        val memoryData = (memory as? DashboardModuleData.Available)?.data
        val storageData = (storage as? DashboardModuleData.Available)?.data
        val networkData = (network as? DashboardModuleData.Available)?.data
        val hardwareData = (hardware as? DashboardModuleData.Available)?.data

        val evaluation = DeviceDashboardHealthEvaluator.evaluate(
            battery = batteryData,
            memory = memoryData,
            storage = storageData,
            network = networkData,
            hardware = hardwareData
        )

        val timestamps = listOfNotNull(
            batteryData?.refreshedAtMillis,
            memoryData?.refreshedAtMillis,
            storageData?.refreshedAtMillis,
            networkData?.refreshedAtMillis,
            hardwareData?.refreshedAtMillis
        )

        DeviceDashboardUiState(
            isLoading = false,
            battery = battery,
            memory = memory,
            storage = storage,
            network = network,
            hardware = hardware,
            healthEvaluation = evaluation,
            lastRefreshedAtMillis = timestamps.maxOrNull(),
            isRefreshing = overrides.isRefreshing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DeviceDashboardUiState(isLoading = true)
    )

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch {
            supervisorScope {
                val bJob = async {
                    runCatching { batteryRepository.getCurrentBatterySnapshot() }
                        .fold(
                            onSuccess = { DashboardModuleData.Available(it) },
                            onFailure = { DashboardModuleData.Unavailable(it.message ?: "Battery unavailable") }
                        )
                }
                val mJob = async {
                    runCatching { memoryRepository.getCurrentMemorySnapshot() }
                        .fold(
                            onSuccess = { DashboardModuleData.Available(it) },
                            onFailure = { DashboardModuleData.Unavailable(it.message ?: "Memory unavailable") }
                        )
                }
                val sJob = async {
                    runCatching { storageRepository.getStorageSnapshot() }
                        .fold(
                            onSuccess = { DashboardModuleData.Available(it) },
                            onFailure = { DashboardModuleData.Unavailable(it.message ?: "Storage unavailable") }
                        )
                }
                val nJob = async {
                    runCatching { networkRepository.getCurrentNetworkSnapshot() }
                        .fold(
                            onSuccess = { DashboardModuleData.Available(it) },
                            onFailure = { DashboardModuleData.Unavailable(it.message ?: "Network unavailable") }
                        )
                }
                val hJob = async {
                    runCatching { hardwareRepository.getHardwareSnapshot() }
                        .fold(
                            onSuccess = { DashboardModuleData.Available(it) },
                            onFailure = { DashboardModuleData.Unavailable(it.message ?: "Hardware unavailable") }
                        )
                }

                manualBattery.value = bJob.await()
                manualMemory.value = mJob.await()
                storageState.value = sJob.await()
                manualNetwork.value = nJob.await()
                manualHardware.value = hJob.await()
            }
            isRefreshing.value = false
        }
    }

    private fun refreshStorageOnly() {
        viewModelScope.launch {
            storageState.value = runCatching { storageRepository.getStorageSnapshot() }
                .fold(
                    onSuccess = { DashboardModuleData.Available(it) },
                    onFailure = { DashboardModuleData.Unavailable(it.message ?: "Storage unavailable") }
                )
        }
    }

    private data class ModuleBundle(
        val battery: DashboardModuleData<BatterySnapshot>,
        val memory: DashboardModuleData<MemorySnapshot>,
        val storage: DashboardModuleData<StorageSnapshot>,
        val network: DashboardModuleData<NetworkSnapshot>,
        val hardware: DashboardModuleData<HardwareSnapshot>
    )

    private data class ManualOverrides(
        val battery: DashboardModuleData<BatterySnapshot>?,
        val memory: DashboardModuleData<MemorySnapshot>?,
        val network: DashboardModuleData<NetworkSnapshot>?,
        val hardware: DashboardModuleData<HardwareSnapshot>?,
        val isRefreshing: Boolean
    )
}

