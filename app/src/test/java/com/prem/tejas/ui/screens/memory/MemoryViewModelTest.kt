package com.prem.tejas.ui.screens.memory

import com.prem.tejas.domain.model.AppMemoryInfo
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
import com.prem.tejas.domain.repository.MemoryRepository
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
class MemoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeMemoryRepository
    private lateinit var viewModel: MemoryViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeMemoryRepository()
        viewModel = MemoryViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_loadsSnapshotAndUpdatesOnFlowEmission() = runTest {
        assertTrue(viewModel.uiState.value.isLoading)

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals(60, initial.snapshot?.system?.usagePercent)
        assertEquals(MemoryPressureLevel.NORMAL, initial.snapshot?.system?.pressureLevel)
        assertEquals(120_000, initial.snapshot?.app?.totalPssKb)

        fakeRepository.emit(
            sampleSnapshot(
                usagePercent = 85,
                pressure = MemoryPressureLevel.HIGH,
                refreshedAtMillis = 2_000L
            )
        )
        advanceUntilIdle()

        assertEquals(85, viewModel.uiState.value.snapshot?.system?.usagePercent)
        assertEquals(MemoryPressureLevel.HIGH, viewModel.uiState.value.snapshot?.system?.pressureLevel)
        job.cancel()
    }

    @Test
    fun refreshAndToggleAdvanced_updatesState() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isAdvancedExpanded)
        viewModel.toggleAdvancedMetrics()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isAdvancedExpanded)

        fakeRepository.nextRefresh = sampleSnapshot(
            usagePercent = 92,
            pressure = MemoryPressureLevel.CRITICAL,
            isLowMemory = true,
            refreshedAtMillis = 5_000L
        )
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(92, viewModel.uiState.value.snapshot?.system?.usagePercent)
        assertTrue(viewModel.uiState.value.snapshot?.system?.isLowMemory == true)
        assertNull(viewModel.uiState.value.errorMessage)
        job.cancel()
    }

    @Test
    fun repositoryError_surfacesErrorMessage() = runTest {
        val failingRepo = FakeMemoryRepository(throwOnObserve = true)
        val failingVm = MemoryViewModel(failingRepo)
        val job = launch { failingVm.uiState.collect() }
        advanceUntilIdle()

        assertNotNull(failingVm.uiState.value.errorMessage)
        failingVm.dismissError()
        advanceUntilIdle()
        assertNull(failingVm.uiState.value.errorMessage)
        job.cancel()
    }

    private class FakeMemoryRepository(
        private val throwOnObserve: Boolean = false
    ) : MemoryRepository {
        private val flowState = MutableStateFlow(sampleSnapshot())
        var nextRefresh: MemorySnapshot = sampleSnapshot(refreshedAtMillis = 1_500L)

        fun emit(snapshot: MemorySnapshot) {
            flowState.value = snapshot
        }

        override fun observeMemoryUpdates(intervalMillis: Long): Flow<MemorySnapshot> {
            if (throwOnObserve) {
                return flow { throw IllegalStateException("Memory read failed") }
            }
            return flowState
        }

        override suspend fun getCurrentMemorySnapshot(): MemorySnapshot = nextRefresh
    }

    companion object {
        private fun sampleSnapshot(
            usagePercent: Int = 60,
            pressure: MemoryPressureLevel = MemoryPressureLevel.NORMAL,
            isLowMemory: Boolean = false,
            refreshedAtMillis: Long = 1_000L
        ) = MemorySnapshot(
            system = SystemMemoryInfo(
                totalBytes = 12L * 1024 * 1024 * 1024,
                availableBytes = 4_800L * 1024 * 1024,
                usedBytes = 7_200L * 1024 * 1024,
                usagePercent = usagePercent,
                thresholdBytes = 512L * 1024 * 1024,
                isLowMemory = isLowMemory,
                pressureLevel = pressure
            ),
            app = AppMemoryInfo(
                totalPssKb = 120_000,
                totalPrivateDirtyKb = 85_000,
                totalPrivateCleanKb = 12_000,
                dalvikPssKb = 28_000,
                nativePssKb = 45_000,
                otherPssKb = 47_000,
                runtimeUsedBytes = 32L * 1024 * 1024,
                runtimeMaxBytes = 512L * 1024 * 1024,
                nativeHeapAllocatedBytes = 24L * 1024 * 1024,
                nativeHeapSizeBytes = 36L * 1024 * 1024
            ),
            refreshedAtMillis = refreshedAtMillis
        )
    }
}

