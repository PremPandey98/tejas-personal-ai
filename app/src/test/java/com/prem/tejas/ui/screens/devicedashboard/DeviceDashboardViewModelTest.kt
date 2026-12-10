package com.prem.tejas.ui.screens.devicedashboard

import com.prem.tejas.domain.calculator.DeviceDashboardHealthEvaluatorTest.Companion.sampleBattery
import com.prem.tejas.domain.calculator.DeviceDashboardHealthEvaluatorTest.Companion.sampleHardware
import com.prem.tejas.domain.calculator.DeviceDashboardHealthEvaluatorTest.Companion.sampleMemory
import com.prem.tejas.domain.calculator.DeviceDashboardHealthEvaluatorTest.Companion.sampleNetwork
import com.prem.tejas.domain.calculator.DeviceDashboardHealthEvaluatorTest.Companion.sampleStorage
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.OverallDeviceHealth
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.repository.BatteryRepository
import com.prem.tejas.domain.repository.HardwareRepository
import com.prem.tejas.domain.repository.MemoryRepository
import com.prem.tejas.domain.repository.NetworkRepository
import com.prem.tejas.domain.repository.StorageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun aggregatesAllFiveModulesAndSupportsRefresh() = runTest {
        val batteryRepo = FakeBatteryRepo()
        val memoryRepo = FakeMemoryRepo()
        val storageRepo = FakeStorageRepo()
        val networkRepo = FakeNetworkRepo()
        val hardwareRepo = FakeHardwareRepo()

        val vm = DeviceDashboardViewModel(
            batteryRepository = batteryRepo,
            memoryRepository = memoryRepo,
            storageRepository = storageRepo,
            networkRepository = networkRepo,
            hardwareRepository = hardwareRepo
        )
        assertTrue(vm.uiState.value.isLoading)

        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        val initial = vm.uiState.value
        assertFalse(initial.isLoading)
        assertTrue(initial.battery is DashboardModuleData.Available)
        assertTrue(initial.memory is DashboardModuleData.Available)
        assertTrue(initial.storage is DashboardModuleData.Available)
        assertTrue(initial.network is DashboardModuleData.Available)
        assertTrue(initial.hardware is DashboardModuleData.Available)
        assertEquals(OverallDeviceHealth.HEALTHY, initial.healthEvaluation.status)

        storageRepo.next = sampleStorage(health = StorageHealthStatus.LOW, usagePercent = 88)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(OverallDeviceHealth.ATTENTION_REQUIRED, vm.uiState.value.healthEvaluation.status)
        job.cancel()
    }

    @Test
    fun partialRepositoryFailure_keepsOtherFourModulesAvailable() = runTest {
        val vm = DeviceDashboardViewModel(
            batteryRepository = FakeBatteryRepo(),
            memoryRepository = FakeMemoryRepo(shouldFail = true),
            storageRepository = FakeStorageRepo(),
            networkRepository = FakeNetworkRepo(),
            hardwareRepository = FakeHardwareRepo()
        )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.battery is DashboardModuleData.Available)
        assertTrue(state.memory is DashboardModuleData.Unavailable)
        assertTrue(state.storage is DashboardModuleData.Available)
        assertTrue(state.network is DashboardModuleData.Available)
        assertTrue(state.hardware is DashboardModuleData.Available)
        assertTrue(state.healthEvaluation.isPartialData)
        assertEquals(OverallDeviceHealth.HEALTHY, state.healthEvaluation.status)
        job.cancel()
    }

    private class FakeBatteryRepo : BatteryRepository {
        private val flow = MutableStateFlow(sampleBattery())
        override fun observeBatteryUpdates(): Flow<BatterySnapshot> = flow
        override suspend fun getCurrentBatterySnapshot(): BatterySnapshot = flow.value
    }

    private class FakeMemoryRepo(private val shouldFail: Boolean = false) : MemoryRepository {
        private val flow = MutableStateFlow(sampleMemory())
        override fun observeMemoryUpdates(intervalMillis: Long): Flow<MemorySnapshot> =
            if (shouldFail) flow { throw IllegalStateException("Memory fail") } else flow
        override suspend fun getCurrentMemorySnapshot(): MemorySnapshot =
            if (shouldFail) throw IllegalStateException("Memory fail") else flow.value
    }

    private class FakeStorageRepo : StorageRepository {
        var next: StorageSnapshot = sampleStorage()
        override suspend fun getStorageSnapshot(): StorageSnapshot = next
    }

    private class FakeNetworkRepo : NetworkRepository {
        private val flow = MutableStateFlow(sampleNetwork())
        override fun observeNetworkUpdates(): Flow<NetworkSnapshot> = flow
        override suspend fun getCurrentNetworkSnapshot(): NetworkSnapshot = flow.value
    }

    private class FakeHardwareRepo : HardwareRepository {
        private val flow = MutableStateFlow(sampleHardware())
        override fun observeHardwareUpdates(): Flow<HardwareSnapshot> = flow
        override suspend fun getHardwareSnapshot(): HardwareSnapshot = flow.value
    }
}

