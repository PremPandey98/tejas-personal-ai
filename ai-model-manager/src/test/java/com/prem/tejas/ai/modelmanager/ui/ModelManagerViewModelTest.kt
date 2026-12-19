package com.prem.tejas.ai.modelmanager.ui

import com.prem.tejas.ai.modelmanager.FakeLocalModelRuntime
import com.prem.tejas.ai.modelmanager.FakeMemoryAvailabilityProvider
import com.prem.tejas.ai.modelmanager.FakeNetworkPolicyChecker
import com.prem.tejas.ai.modelmanager.InMemoryModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.InMemoryModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.ModelManagerTestFixtures
import com.prem.tejas.ai.modelmanager.NoopDownloadServiceController
import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.download.ModelDownloadDataSource
import com.prem.tejas.ai.modelmanager.data.importer.ModelInstallationDataSource
import com.prem.tejas.ai.modelmanager.data.importer.UriSourceMetadata
import com.prem.tejas.ai.modelmanager.data.repository.ModelManagerRepositoryImpl
import com.prem.tejas.ai.modelmanager.data.runtime.DefaultModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.data.runtime.ProcessRuntimeLifecycleCoordinator
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.usecase.ModelManagerUseCases
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ModelManagerViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `viewmodel orchestrates import activate unload wifi preference and delete confirmation`() = runTest(testDispatcher) {
        val managedDir = File(tempFolder.root, "ai_models").apply { mkdirs() }
        val tempDir = File(tempFolder.root, "ai_models_tmp").apply { mkdirs() }
        val localDb = InMemoryModelMetadataLocalDataSource()
        val prefs = InMemoryModelPreferencesDataSource()
        val storage = ModelStorageDataSource(managedDir, tempDir) { 8_000_000_000L }
        val inspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L))
        val catalog = ModelCatalogDataSource()
        val runtime = FakeLocalModelRuntime()
        val lifecycle = ProcessRuntimeLifecycleCoordinator()
        val memory = FakeMemoryAvailabilityProvider()

        val coordinator = DefaultModelActivationCoordinator(
            localModelRuntime = runtime,
            memoryProvider = memory,
            localDataSource = localDb,
            preferencesDataSource = prefs,
            storageDataSource = storage,
            catalogDataSource = catalog,
            ggufInspector = inspector,
            lifecycleCoordinator = lifecycle,
            ioDispatcher = testDispatcher,
            minRamFloorBytes = 1_500_000_000L
        )
        val downloader = ModelDownloadDataSource(
            catalogDataSource = catalog,
            storageDataSource = storage,
            localDataSource = localDb,
            preferencesDataSource = prefs,
            networkPolicyChecker = FakeNetworkPolicyChecker(),
            ggufInspector = inspector,
            serviceController = NoopDownloadServiceController(),
            ioDispatcher = testDispatcher
        )
        val bytes = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 256)
        val importer = ModelInstallationDataSource(
            storageDataSource = storage,
            localDataSource = localDb,
            ggufInspector = inspector,
            ioDispatcher = testDispatcher,
            metadataReader = { UriSourceMetadata("vm_test.gguf", bytes.size.toLong()) },
            streamOpener = { ByteArrayInputStream(bytes) },
            storageSafetyBufferBytes = 1024L
        )
        val repo = ModelManagerRepositoryImpl(
            catalogDataSource = catalog,
            localDataSource = localDb,
            preferencesDataSource = prefs,
            downloadDataSource = downloader,
            installationDataSource = importer,
            storageDataSource = storage,
            ggufInspector = inspector,
            activationCoordinator = coordinator,
            activeModelProvider = coordinator,
            ioDispatcher = testDispatcher
        )
        val vm = ModelManagerViewModel(ModelManagerUseCases(repo, coordinator), lifecycle)
        val collectorJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.availableCatalogModels.size == 2)
        assertTrue(vm.uiState.value.preferences.wifiOnlyDownloads)

        vm.setWifiOnlyDownloads(false)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.preferences.wifiOnlyDownloads)

        vm.importGgufUri("content://vm/test.gguf")
        advanceUntilIdle()
        val installed = vm.uiState.value.installedModels.single()
        assertNotNull(installed)

        vm.activateModel(installed.id)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.activeSnapshot.activeResidentModelCount)

        vm.unloadActiveModel()
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.activeSnapshot.activeResidentModelCount)

        vm.requestDeleteConfirmation(installed.id)
        advanceUntilIdle()
        assertEquals(installed.id, vm.uiState.value.pendingDeleteModelId)
        vm.confirmDeleteModel()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDeleteModelId)
        assertTrue(vm.uiState.value.installedModels.isEmpty())

        collectorJob.cancel()
    }
}

