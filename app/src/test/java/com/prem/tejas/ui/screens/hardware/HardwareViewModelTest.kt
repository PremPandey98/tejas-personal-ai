package com.prem.tejas.ui.screens.hardware

import com.prem.tejas.domain.model.AndroidSystemInfo
import com.prem.tejas.domain.model.CpuProcessorInfo
import com.prem.tejas.domain.model.DeviceIdentityInfo
import com.prem.tejas.domain.model.DisplayMetricsInfo
import com.prem.tejas.domain.model.GpuGraphicsInfo
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.SensorSummaryInfo
import com.prem.tejas.domain.model.ThermalStatusInfo
import com.prem.tejas.domain.model.ThermalStatusLevel
import com.prem.tejas.domain.model.UptimeBootInfo
import com.prem.tejas.domain.repository.HardwareRepository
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
class HardwareViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeHardwareRepository
    private lateinit var viewModel: HardwareViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeHardwareRepository()
        viewModel = HardwareViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_loadsSnapshotAndUpdatesOnThermalCallback() = runTest {
        assertTrue(viewModel.uiState.value.isLoading)

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals("iQOO", initial.snapshot?.device?.brand)
        assertEquals(ThermalStatusLevel.NONE, initial.snapshot?.thermal?.status)
        assertEquals(1, initial.snapshot?.sensors?.size)

        fakeRepository.emit(
            sampleSnapshot(
                thermalLevel = ThermalStatusLevel.MODERATE,
                isWarning = true,
                refreshedAtMillis = 2_000L
            )
        )
        advanceUntilIdle()

        assertEquals(ThermalStatusLevel.MODERATE, viewModel.uiState.value.snapshot?.thermal?.status)
        assertTrue(viewModel.uiState.value.snapshot?.thermal?.isWarning == true)
        job.cancel()
    }

    @Test
    fun refreshAndToggles_updateStateCleanly() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSensorsExpanded)
        assertFalse(viewModel.uiState.value.isAdvancedExpanded)

        viewModel.toggleSensorsExpanded()
        viewModel.toggleAdvancedExpanded()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isSensorsExpanded)
        assertTrue(viewModel.uiState.value.isAdvancedExpanded)

        fakeRepository.nextRefresh = sampleSnapshot(
            thermalLevel = ThermalStatusLevel.LIGHT,
            refreshedAtMillis = 5_000L
        )
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(ThermalStatusLevel.LIGHT, viewModel.uiState.value.snapshot?.thermal?.status)
        assertNull(viewModel.uiState.value.errorMessage)
        job.cancel()
    }

    @Test
    fun repositoryError_surfacesErrorMessage() = runTest {
        val failingRepo = FakeHardwareRepository(throwOnObserve = true)
        val failingVm = HardwareViewModel(failingRepo)
        val job = launch { failingVm.uiState.collect() }
        advanceUntilIdle()

        assertNotNull(failingVm.uiState.value.errorMessage)
        failingVm.dismissError()
        advanceUntilIdle()
        assertNull(failingVm.uiState.value.errorMessage)
        job.cancel()
    }

    private class FakeHardwareRepository(
        private val throwOnObserve: Boolean = false
    ) : HardwareRepository {
        private val updates = MutableStateFlow(sampleSnapshot())
        var nextRefresh: HardwareSnapshot = sampleSnapshot(refreshedAtMillis = 1_500L)

        fun emit(snapshot: HardwareSnapshot) {
            updates.value = snapshot
        }

        override fun observeHardwareUpdates(): Flow<HardwareSnapshot> {
            if (throwOnObserve) {
                return flow { throw IllegalStateException("Hardware read error") }
            }
            return updates
        }

        override suspend fun getHardwareSnapshot(): HardwareSnapshot = nextRefresh
    }

    companion object {
        private fun sampleSnapshot(
            thermalLevel: ThermalStatusLevel = ThermalStatusLevel.NONE,
            isWarning: Boolean = false,
            refreshedAtMillis: Long = 1_000L
        ) = HardwareSnapshot(
            device = DeviceIdentityInfo(
                manufacturer = "vivo",
                model = "I2217",
                deviceName = "I2217",
                product = "I2217",
                brand = "iQOO",
                hardware = "qcom",
                board = "taro"
            ),
            system = AndroidSystemInfo(
                androidVersion = "15",
                apiLevel = 35,
                codename = "REL",
                buildId = "AP3A.240905.015",
                securityPatch = "2026-01-01",
                kernelVersion = "5.10.198",
                supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
                osArch = "aarch64",
                fingerprint = "iQOO/I2217/I2217:15/AP3A"
            ),
            cpu = CpuProcessorInfo(
                socManufacturer = "QTI",
                socModel = "SM8475",
                processorName = "Qualcomm Technologies, Inc TARO",
                architecture = "aarch64",
                supportedAbis = listOf("arm64-v8a"),
                coreCount = 8,
                hardware = "qcom",
                board = "taro"
            ),
            gpu = GpuGraphicsInfo(
                renderer = "Adreno (TM) 730",
                vendor = "Qualcomm",
                glEsVersion = "OpenGL ES 3.2",
                glEsExtensions = listOf("GL_OES_EGL_image")
            ),
            display = DisplayMetricsInfo(
                physicalWidthPx = 1080,
                physicalHeightPx = 2400,
                logicalWidthPx = 1080,
                logicalHeightPx = 2400,
                density = 2.75f,
                densityDpi = 440,
                refreshRateHz = 120f,
                rotationDegrees = 0,
                currentModeSummary = "1080×2400 @ 120 Hz",
                supportedModes = listOf("1080×2400 @ 120 Hz", "1080×2400 @ 60 Hz")
            ),
            sensors = listOf(
                SensorSummaryInfo(
                    name = "LSM6DSO Accelerometer",
                    typeName = "Accelerometer",
                    vendor = "STMicro",
                    version = 1,
                    maxRange = 78.4f,
                    resolution = 0.002f,
                    powerMa = 0.25f,
                    isWakeUp = false,
                    isDynamic = false
                )
            ),
            thermal = ThermalStatusInfo(
                status = thermalLevel,
                isWarning = isWarning,
                isApiSupported = true,
                sourceNote = "PowerManager.currentThermalStatus"
            ),
            uptime = UptimeBootInfo(
                uptimeMillis = 3_600_000L,
                elapsedRealtimeMillis = 7_200_000L,
                estimatedBootTimeMillis = 1_700_000_000_000L,
                isLongRunning = false
            ),
            refreshedAtMillis = refreshedAtMillis
        )
    }
}

