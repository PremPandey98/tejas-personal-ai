package com.prem.tejas.ui.screens.storage

import com.prem.tejas.domain.model.AppStorageInfo
import com.prem.tejas.domain.model.InternalStorageInfo
import com.prem.tejas.domain.model.StorageCategoryInfo
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageMeasurementType
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.StorageVolumeInfo
import com.prem.tejas.domain.model.StorageVolumeState
import com.prem.tejas.domain.repository.StorageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class StorageViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeStorageRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeStorageRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_loadsStorageSnapshotAndHandlesRefreshAndToggle() = runTest {
        val viewModel = StorageViewModel(fakeRepository)
        assertTrue(viewModel.uiState.value.isLoading)

        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals(62, initial.snapshot?.internal?.usagePercent)
        assertEquals(StorageHealthStatus.HEALTHY, initial.snapshot?.internal?.healthStatus)
        assertEquals(StorageMeasurementType.NOT_AVAILABLE, initial.snapshot?.categories?.first()?.measurementType)

        viewModel.toggleAdvancedMetrics()
        assertTrue(viewModel.uiState.value.isAdvancedExpanded)

        fakeRepository.nextSnapshot = sampleSnapshot(usagePercent = 88, health = StorageHealthStatus.LOW)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(88, viewModel.uiState.value.snapshot?.internal?.usagePercent)
        assertEquals(StorageHealthStatus.LOW, viewModel.uiState.value.snapshot?.internal?.healthStatus)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun repositoryFailure_surfacesErrorMessage() = runTest {
        fakeRepository.shouldThrow = true
        val viewModel = StorageViewModel(fakeRepository)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertNotNull(viewModel.uiState.value.errorMessage)
        viewModel.dismissError()
        assertNull(viewModel.uiState.value.errorMessage)
    }

    private class FakeStorageRepository : StorageRepository {
        var shouldThrow: Boolean = false
        var nextSnapshot: StorageSnapshot = sampleSnapshot()

        override suspend fun getStorageSnapshot(): StorageSnapshot {
            if (shouldThrow) throw IllegalStateException("Storage read error")
            return nextSnapshot
        }
    }

    companion object {
        private fun sampleSnapshot(
            usagePercent: Int = 62,
            health: StorageHealthStatus = StorageHealthStatus.HEALTHY
        ) = StorageSnapshot(
            internal = InternalStorageInfo(
                totalBytes = 220L * 1024 * 1024 * 1024,
                availableBytes = 84L * 1024 * 1024 * 1024,
                freeBytes = 86L * 1024 * 1024 * 1024,
                usedBytes = 136L * 1024 * 1024 * 1024,
                usagePercent = usagePercent,
                blockSizeBytes = 4096L,
                totalBlocks = 57_671_680L,
                availableBlocks = 22_020_096L,
                healthStatus = health
            ),
            volumes = listOf(
                StorageVolumeInfo(
                    id = "primary",
                    description = "Internal Shared Storage",
                    isPrimary = true,
                    isRemovable = false,
                    isEmulated = true,
                    state = StorageVolumeState.MOUNTED,
                    isReadable = true,
                    isWritable = true,
                    totalBytes = 220L * 1024 * 1024 * 1024,
                    availableBytes = 84L * 1024 * 1024 * 1024
                )
            ),
            categories = listOf(
                StorageCategoryInfo(
                    id = "apps",
                    label = "Applications",
                    sizeBytes = null,
                    itemCount = null,
                    measurementType = StorageMeasurementType.NOT_AVAILABLE,
                    note = "Requires Usage Access"
                )
            ),
            appStorage = AppStorageInfo(
                internalFilesBytes = 512_000L,
                cacheBytes = 128_000L,
                codeCacheBytes = 64_000L,
                externalFilesBytes = 0L,
                databaseBytes = 256_000L,
                totalMeasurableBytes = 960_000L
            ),
            recommendations = listOf("Storage headroom is healthy"),
            refreshedAtMillis = 1_000L
        )
    }
}

