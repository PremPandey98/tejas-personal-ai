package com.prem.tejas.ai.modelmanager.data.runtime

import com.prem.tejas.ai.modelmanager.FakeLocalModelRuntime
import com.prem.tejas.ai.modelmanager.FakeMemoryAvailabilityProvider
import com.prem.tejas.ai.modelmanager.InMemoryModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.InMemoryModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.ModelManagerTestFixtures
import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.model.ActivationError
import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ActivationState
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.InstalledSourceType
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelActivationCoordinatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var managedDir: File
    private lateinit var tempDir: File
    private lateinit var runtime: FakeLocalModelRuntime
    private lateinit var memoryProvider: FakeMemoryAvailabilityProvider
    private lateinit var localDataSource: InMemoryModelMetadataLocalDataSource
    private lateinit var prefsDataSource: InMemoryModelPreferencesDataSource
    private lateinit var storageDataSource: ModelStorageDataSource
    private lateinit var lifecycleCoordinator: ProcessRuntimeLifecycleCoordinator
    private lateinit var coordinator: DefaultModelActivationCoordinator

    @Before
    fun setUp() {
        managedDir = File(tempFolder.root, "ai_models").apply { mkdirs() }
        tempDir = File(tempFolder.root, "ai_models_tmp").apply { mkdirs() }
        runtime = FakeLocalModelRuntime()
        memoryProvider = FakeMemoryAvailabilityProvider(availableBytes = 6_000_000_000L)
        localDataSource = InMemoryModelMetadataLocalDataSource()
        prefsDataSource = InMemoryModelPreferencesDataSource()
        storageDataSource = ModelStorageDataSource(managedDir, tempDir) { 20_000_000_000L }
        lifecycleCoordinator = ProcessRuntimeLifecycleCoordinator()

        coordinator = DefaultModelActivationCoordinator(
            localModelRuntime = runtime,
            memoryProvider = memoryProvider,
            localDataSource = localDataSource,
            preferencesDataSource = prefsDataSource,
            storageDataSource = storageDataSource,
            catalogDataSource = ModelCatalogDataSource(),
            ggufInspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L)),
            lifecycleCoordinator = lifecycleCoordinator,
            ioDispatcher = Dispatchers.Unconfined,
            minRamFloorBytes = 1_500_000_000L
        )
    }

    private suspend fun installValidFixture(modelId: String, arch: String = "qwen2"): InstalledModelRecord {
        val bytes = ModelManagerTestFixtures.buildValidGgufBytes(architecture = arch, name = modelId, paddingBytes = 256)
        val sha = ModelManagerTestFixtures.sha256Hex(bytes)
        val rel = storageDataSource.buildManagedRelativePath(modelId, sha)
        File(managedDir, rel).writeBytes(bytes)
        val rec = InstalledModelRecord(
            modelId = modelId,
            catalogId = null,
            displayName = modelId,
            family = arch,
            parameterSize = "1.5B",
            quantization = "Q4_K_M",
            modelFormat = ModelFormat.GGUF,
            architecture = arch,
            managedRelativePath = rel,
            fileSizeBytes = bytes.size.toLong(),
            sha256Hash = sha,
            checksumProvenance = ChecksumProvenance.LOCALLY_CALCULATED,
            publisher = "Test",
            licenseName = "Apache-2.0",
            licenseUrl = null,
            sourceType = InstalledSourceType.MANUAL_IMPORT,
            sourceDisplayName = "$modelId.gguf",
            installedAtMillis = 1000L,
            lastUsedAtMillis = null,
            lastVerifiedAtMillis = 1000L,
            verificationStatus = ModelVerificationStatus.VERIFIED_LOCAL_SHA256,
            compatibilityStatus = ModelCompatibilityStatus.MANUALLY_IMPORTED_COMPATIBLE,
            ggufVersion = 3,
            recommendedContextLength = 2048,
            recommendedThreads = 4,
            expectedPeakRamBytes = 1_800_000_000L
        )
        localDataSource.upsertInstalledModel(rec)
        return rec
    }

    @Test
    fun `switching models unloads previous model first and enforces single resident invariant`() = runTest {
        installValidFixture("qwen_model", "qwen2")
        installValidFixture("llama_model", "llama")

        val res1 = coordinator.activateModel("qwen_model")
        assertTrue(res1 is ActivationResult.Activated)
        assertEquals(1, coordinator.getResidentModelCount())
        assertEquals("qwen_model", coordinator.activeModelSnapshot.value.residentModel?.modelId)

        // Simulate active generation to verify switch cancels generation & closes runtime before loading next model
        val qwenPath = File(managedDir, localDataSource.getInstalledModelById("qwen_model")!!.managedRelativePath).canonicalPath
        runtime.markGenerating(qwenPath)

        val res2 = coordinator.activateModel("llama_model")
        assertTrue(res2 is ActivationResult.Activated)
        assertTrue(runtime.cancelCount >= 1)
        assertTrue(runtime.closeCount >= 1)
        assertEquals(1, runtime.maxObservedConcurrentResident)
        assertEquals(1, coordinator.getResidentModelCount())
        assertEquals("llama_model", coordinator.activeModelSnapshot.value.residentModel?.modelId)
    }

    @Test
    fun `native initialization failure never claims failed model active or falls back silently`() = runTest {
        installValidFixture("good_model")
        val badRec = installValidFixture("broken_native_model")
        val badPath = File(managedDir, badRec.managedRelativePath).canonicalPath

        assertTrue(coordinator.activateModel("good_model") is ActivationResult.Activated)

        runtime.failPaths.add(badPath)
        val failRes = coordinator.activateModel("broken_native_model")
        assertTrue(failRes is ActivationResult.Failed)
        assertTrue((failRes as ActivationResult.Failed).error is ActivationError.NativeInitializationFailed)

        assertEquals(0, coordinator.getResidentModelCount())
        assertNull(coordinator.activeModelSnapshot.value.residentModel)
    }

    @Test
    fun `insufficient ram and missing file and unsafe lifecycle reject cleanly`() = runTest {
        installValidFixture("qwen_ram")
        memoryProvider.availableBytes = 500_000_000L
        val ramFail = coordinator.activateModel("qwen_ram")
        assertTrue((ramFail as ActivationResult.Failed).error is ActivationError.InsufficientMemory)
        assertEquals(0, coordinator.getResidentModelCount())

        memoryProvider.availableBytes = 6_000_000_000L
        lifecycleCoordinator.onForegroundStateChanged(false)
        val bgFail = coordinator.activateModel("qwen_ram")
        assertEquals(ActivationError.UnsafeLifecycleState, (bgFail as ActivationResult.Failed).error)

        lifecycleCoordinator.onForegroundStateChanged(true)
        val missingRec = localDataSource.getInstalledModelById("qwen_ram")!!
        File(managedDir, missingRec.managedRelativePath).delete()
        val missingFail = coordinator.activateModel("qwen_ram")
        assertTrue((missingFail as ActivationResult.Failed).error is ActivationError.MissingFile)
    }

    @Test
    fun `cancellation during switching leaves zero resident models`() = runTest {
        installValidFixture("slow_model")
        runtime.initDelayMs = 5_000L

        val job = launch { coordinator.activateModel("slow_model") }
        delay(50L)
        job.cancelAndJoin()
        val state = coordinator.activationState.value
        assertTrue(state is ActivationState.Failed)
        assertEquals(ActivationError.Cancelled, (state as ActivationState.Failed).error)
        assertEquals(0, coordinator.getResidentModelCount())
        assertTrue(runtime.getRuntimeState() is RuntimeState.Closed)
    }
}

