package com.prem.tejas.ui.screens.battery

import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.repository.BatteryRepository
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeBatteryRepository
    private lateinit var viewModel: BatteryViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeBatteryRepository()
        viewModel = BatteryViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_loadsLiveSnapshotAndUpdatesOnBroadcast() = runTest {
        assertTrue(viewModel.uiState.value.isLoading)

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals(82, initial.snapshot?.percentage)
        assertEquals(BatteryChargingStatus.DISCHARGING, initial.snapshot?.chargingStatus)

        fakeRepository.emitSnapshot(
            sampleSnapshot(
                percentage = 85,
                chargingStatus = BatteryChargingStatus.CHARGING,
                powerSource = BatteryPowerSource.USB,
                isCharging = true,
                refreshedAtMillis = 2_000L
            )
        )
        advanceUntilIdle()

        val updated = viewModel.uiState.value
        assertEquals(85, updated.snapshot?.percentage)
        assertEquals(BatteryChargingStatus.CHARGING, updated.snapshot?.chargingStatus)
        assertEquals(BatteryPowerSource.USB, updated.snapshot?.powerSource)
        job.cancel()
    }

    @Test
    fun refresh_updatesSnapshotAndToggleAdvancedWorks() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isAdvancedExpanded)
        viewModel.toggleAdvancedMetrics()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isAdvancedExpanded)

        fakeRepository.nextRefreshSnapshot = sampleSnapshot(
            percentage = 90,
            chargingStatus = BatteryChargingStatus.CHARGING,
            powerSource = BatteryPowerSource.AC,
            isCharging = true,
            refreshedAtMillis = 5_000L
        )
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(90, viewModel.uiState.value.snapshot?.percentage)
        assertEquals(BatteryPowerSource.AC, viewModel.uiState.value.snapshot?.powerSource)
        assertNull(viewModel.uiState.value.errorMessage)
        job.cancel()
    }

    @Test
    fun repositoryError_surfacesErrorMessage() = runTest {
        val failingRepo = FakeBatteryRepository(throwOnObserve = true)
        val failingVm = BatteryViewModel(failingRepo)
        val job = launch { failingVm.uiState.collect() }
        advanceUntilIdle()

        assertNotNull(failingVm.uiState.value.errorMessage)
        failingVm.dismissError()
        advanceUntilIdle()
        assertNull(failingVm.uiState.value.errorMessage)
        job.cancel()
    }

    private class FakeBatteryRepository(
        private val throwOnObserve: Boolean = false
    ) : BatteryRepository {
        private val updates = MutableStateFlow(sampleSnapshot())
        var nextRefreshSnapshot: BatterySnapshot = sampleSnapshot(refreshedAtMillis = 1_500L)

        fun emitSnapshot(snapshot: BatterySnapshot) {
            updates.value = snapshot
        }

        override fun observeBatteryUpdates(): Flow<BatterySnapshot> {
            if (throwOnObserve) {
                return flow { throw IllegalStateException("Battery service unavailable") }
            }
            return updates
        }

        override suspend fun getCurrentBatterySnapshot(): BatterySnapshot = nextRefreshSnapshot
    }

    companion object {
        private fun sampleSnapshot(
            percentage: Int? = 82,
            chargingStatus: BatteryChargingStatus = BatteryChargingStatus.DISCHARGING,
            powerSource: BatteryPowerSource = BatteryPowerSource.UNKNOWN,
            isCharging: Boolean = false,
            refreshedAtMillis: Long = 1_000L
        ) = BatterySnapshot(
            percentage = percentage,
            level = percentage,
            scale = 100,
            isPresent = true,
            chargingStatus = chargingStatus,
            powerSource = powerSource,
            isCharging = isCharging,
            healthStatus = BatteryHealthStatus.GOOD,
            temperatureCelsius = 31.4f,
            voltageVolts = 4.12f,
            technology = "Li-ion",
            chargeCounterMicroAh = 3_900_000L,
            currentNowMicroA = -250_000L,
            currentAverageMicroA = null,
            energyCounterNwh = null,
            capacityPercent = percentage,
            chargeTimeRemainingMillis = null,
            refreshedAtMillis = refreshedAtMillis
        )
    }
}

