package com.prem.tejas.ai.modelmanager.data.repository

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
import com.prem.tejas.ai.modelmanager.data.runtime.DefaultModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.data.runtime.ProcessRuntimeLifecycleCoordinator
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.DeleteModelOutcome
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationOutcome
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class ModelManagerRepositoryImplTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var managedDir: File
    private lateinit var tempDir: File
    private lateinit var localDataSource: InMemoryModelMetadataLocalDataSource
    private lateinit var prefsDataSource: InMemoryModelPreferencesDataSource
    private lateinit var runtime: FakeLocalModelRuntime
    private lateinit var storageDataSource: ModelStorageDataSource
    private lateinit var repo: ModelManagerRepositoryImpl

    @Before
    fun setUp() {
        managedDir = File(tempFolder.root, "ai_models").apply { mkdirs() }
        tempDir = File(tempFolder.root, "ai_models_tmp").apply { mkdirs() }
        localDataSource = InMemoryModelMetadataLocalDataSource()
        prefsDataSource = InMemoryModelPreferencesDataSource()
        runtime = FakeLocalModelRuntime()
        storageDataSource = ModelStorageDataSource(managedDir, tempDir) { 8_000_000_000L }
        val inspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L))
        val catalog = ModelCatalogDataSource()
        val lifecycle = ProcessRuntimeLifecycleCoordinator()
        val memory = FakeMemoryAvailabilityProvider()
        val coordinator = DefaultModelActivationCoordinator(
            localModelRuntime = runtime,
            memoryProvider = memory,
            localDataSource = localDataSource,
            preferencesDataSource = prefsDataSource,
            storageDataSource = storageDataSource,
            catalogDataSource = catalog,
            ggufInspector = inspector,
            lifecycleCoordinator = lifecycle,
            ioDispatcher = Dispatchers.Unconfined,
            minRamFloorBytes = 1_500_000_000L
        )
        val downloader = ModelDownloadDataSource(
            catalogDataSource = catalog,
            storageDataSource = storageDataSource,
            localDataSource = localDataSource,
            preferencesDataSource = prefsDataSource,
            networkPolicyChecker = FakeNetworkPolicyChecker(),
            ggufInspector = inspector,
            serviceController = NoopDownloadServiceController(),
            ioDispatcher = Dispatchers.Unconfined
        )
        val bytes = ModelManagerTestFixtures.buildValidGgufBytes(architecture = "qwen2", name = "Imported-Test", paddingBytes = 256)
        val importer = ModelInstallationDataSource(
            storageDataSource = storageDataSource,
            localDataSource = localDataSource,
            ggufInspector = inspector,
            ioDispatcher = Dispatchers.Unconfined,
            metadataReader = { UriSourceMetadata("imported_test.gguf", bytes.size.toLong()) },
            streamOpener = { ByteArrayInputStream(bytes) },
            storageSafetyBufferBytes = 1024L
        )

        repo = ModelManagerRepositoryImpl(
            catalogDataSource = catalog,
            localDataSource = localDataSource,
            preferencesDataSource = prefsDataSource,
            downloadDataSource = downloader,
            installationDataSource = importer,
            storageDataSource = storageDataSource,
            ggufInspector = inspector,
            activationCoordinator = coordinator,
            activeModelProvider = coordinator,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun `active model is protected from deletion until unloaded then storage is reclaimed`() = runTest {
        val importState = repo.importGgufFromUri("content://test/imported_test.gguf")
        assertTrue(importState is ModelInstallationState.Success)
        val modelId = (importState as ModelInstallationState.Success).model.modelId
        repo.setDefaultModel(modelId)

        assertTrue(repo.activateModel(modelId) is ActivationResult.Activated)

        val blocked = repo.deleteInstalledModel(modelId)
        assertTrue(blocked is DeleteModelOutcome.BlockedActiveModel)

        assertTrue(repo.unloadActiveModel())
        val deleted = repo.deleteInstalledModel(modelId)
        assertTrue(deleted is DeleteModelOutcome.Deleted)
        assertNull(localDataSource.getInstalledModelById(modelId))
        assertEquals(0, managedDir.listFiles()?.size ?: 0)
        assertNull(repo.observePreferences().first().defaultModelId)
    }

    @Test
    fun `verifyInstalledModel detects file corruption or removal`() = runTest {
        val importState = repo.importGgufFromUri("content://test/imported_test.gguf")
        val rec = (importState as ModelInstallationState.Success).model

        val validOutcome = repo.verifyInstalledModel(rec.modelId)
        assertTrue(validOutcome is ModelVerificationOutcome.Verified)

        // Corrupt bytes on disk
        val managedFile = storageDataSource.resolveManagedFile(rec.managedRelativePath)
        managedFile.writeBytes(ByteArray(managedFile.length().toInt()) { 0x77 })
        val failedOutcome = repo.verifyInstalledModel(rec.modelId)
        assertTrue(failedOutcome is ModelVerificationOutcome.Failed)
        assertEquals(ModelVerificationStatus.FAILED, (failedOutcome as ModelVerificationOutcome.Failed).status)

        // Missing file
        assertTrue(managedFile.delete())
        val missingOutcome = repo.verifyInstalledModel(rec.modelId)
        assertTrue(missingOutcome is ModelVerificationOutcome.Failed)
        assertEquals(ModelVerificationStatus.MISSING_FILE, (missingOutcome as ModelVerificationOutcome.Failed).status)
    }
}
