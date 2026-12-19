package com.prem.tejas.ai.modelmanager

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.importer.ModelInstallationDataSource
import com.prem.tejas.ai.modelmanager.data.importer.UriSourceMetadata
import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.data.local.SharedPreferencesModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.data.runtime.DefaultModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.data.runtime.ProcessRuntimeLifecycleCoordinator
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.engine.LlamaCppLocalModelRuntime
import com.prem.tejas.ai.runtime.memory.AndroidMemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.nativebridge.JniLlamaNativeBridge
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileInputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ModelManagerDeviceInstrumentedTest {

    @Test
    fun preferencesPersistAcrossRecreatedDataSourceInstances() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = SharedPreferencesModelPreferencesDataSource(context)
        first.setWifiOnlyDownloads(false)
        first.setDefaultModelId("qwen2_5_1_5b_instruct_q4_k_m")
        first.setPreferredActiveModelId("qwen2_5_1_5b_instruct_q4_k_m")

        val recreated = SharedPreferencesModelPreferencesDataSource(context)
        val restored = recreated.getPreferences()
        assertFalse(restored.wifiOnlyDownloads)
        assertEquals("qwen2_5_1_5b_instruct_q4_k_m", restored.defaultModelId)
        assertEquals("qwen2_5_1_5b_instruct_q4_k_m", restored.preferredActiveModelId)

        // Restore default safe value
        recreated.setWifiOnlyDownloads(true)
        recreated.setDefaultModelId(null)
        recreated.setPreferredActiveModelId(null)
    }

    @Test
    fun storageDataSourcePromotesVerifiesSha256AndCleansUpTempFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sandboxRoot = File(context.cacheDir, "mm_instr_${UUID.randomUUID()}")
        val managedDir = File(sandboxRoot, "ai_models").apply { mkdirs() }
        val tempDir = File(sandboxRoot, "ai_models_tmp").apply { mkdirs() }
        try {
            val storage = ModelStorageDataSource(managedDir, tempDir) { managedDir.usableSpace }
            val tempFile = storage.getPartialFileForModel("fixture_instr")
            val payload = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) +
                ByteArray(128) { 0x2A }
            tempFile.writeBytes(payload)

            val sha = storage.calculateSha256(tempFile)
            assertEquals(64, sha.length)
            val relPath = storage.buildManagedRelativePath("fixture_instr", sha)
            val promoted = storage.promoteTempToManaged(tempFile, relPath)
            assertTrue(promoted.exists())
            assertFalse(tempFile.exists())
            assertTrue(storage.deleteManagedFile(relPath))
            assertFalse(promoted.exists())
        } finally {
            sandboxRoot.deleteRecursively()
        }
    }

    @Test
    fun realDeviceSingleResidentModelSwitchAndInferenceWhenTestModelsPresent() = runBlocking {
        val qwenFile = File("/data/local/tmp/tejas_test_models/qwen2.5-1.5b-instruct-q4_k_m.gguf")
        val llamaFile = File("/data/local/tmp/tejas_test_models/Llama-3.2-1B-Instruct-Q4_K_M.gguf")
        if (!qwenFile.exists() || !llamaFile.exists()) {
            // Skip physical inference section when temporary large GGUF fixtures are absent on device.
            return@runBlocking
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sandboxRoot = File(context.filesDir, "mm_real_device_${UUID.randomUUID()}")
        val managedDir = File(sandboxRoot, "ai_models").apply { mkdirs() }
        val tempDir = File(sandboxRoot, "ai_models_tmp").apply { mkdirs() }

        val localDb = RecordingLocalDataSource()
        val storage = ModelStorageDataSource(managedDir, tempDir) { managedDir.usableSpace }
        val inspector = GgufMetadataInspector(ModelFileValidator())
        val runtime = LlamaCppLocalModelRuntime(
            nativeEngine = JniLlamaNativeBridge(),
            modelFileValidator = ModelFileValidator(),
            memoryProvider = AndroidMemoryAvailabilityProvider(context)
        )
        val prefs = SharedPreferencesModelPreferencesDataSource(context)

        try {
            val importer = ModelInstallationDataSource(
                storageDataSource = storage,
                localDataSource = localDb,
                ggufInspector = inspector,
                ioDispatcher = Dispatchers.IO,
                metadataReader = { uri ->
                    val f = File(uri)
                    UriSourceMetadata(f.name, f.length())
                },
                streamOpener = { uri -> FileInputStream(File(uri)) }
            )

            val qwenImport = importer.importFromUri(qwenFile.absolutePath) as ModelInstallationState.Success
            val llamaImport = importer.importFromUri(llamaFile.absolutePath) as ModelInstallationState.Success
            assertEquals(
                "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
                qwenImport.model.sha256Hash
            )
            assertEquals(
                "6f85a640a97cf2bf5b8e764087b1e83da0fdb51d7c9fab7d0fece9385611df83",
                llamaImport.model.sha256Hash
            )

            val coordinator = DefaultModelActivationCoordinator(
                localModelRuntime = runtime,
                memoryProvider = AndroidMemoryAvailabilityProvider(context),
                localDataSource = localDb,
                preferencesDataSource = prefs,
                storageDataSource = storage,
                catalogDataSource = ModelCatalogDataSource(),
                ggufInspector = inspector,
                lifecycleCoordinator = ProcessRuntimeLifecycleCoordinator(),
                ioDispatcher = Dispatchers.IO
            )

            val act1 = coordinator.activateModel(qwenImport.model.modelId)
            assertTrue("Expected Qwen activation, got $act1", act1 is ActivationResult.Activated)
            assertEquals(1, coordinator.getResidentModelCount())

            // Switch to Llama 3.2 1B -> must unload Qwen first and maintain activeResidentModelCount <= 1
            val act2 = coordinator.activateModel(llamaImport.model.modelId)
            assertTrue("Expected Llama switch, got $act2", act2 is ActivationResult.Activated)
            assertEquals(1, coordinator.getResidentModelCount())
            assertEquals(llamaImport.model.modelId, coordinator.activeModelSnapshot.value.residentModel?.modelId)

            // Short offline inference test on active model
            val tokens = runtime.generate(
                GenerationRequest(
                    userPrompt = "Reply with OK.",
                    maxOutputTokens = 8
                )
            ).toList()
            assertTrue(tokens.isNotEmpty())

            // Unload, reclaim storage on Llama, and reactivate Qwen
            assertTrue(coordinator.unloadActiveModel())
            assertEquals(0, coordinator.getResidentModelCount())
            assertTrue(storage.deleteManagedFile(llamaImport.model.managedRelativePath))

            val reactivate = coordinator.activateModel(qwenImport.model.modelId)
            assertTrue(reactivate is ActivationResult.Activated)
            assertEquals(1, coordinator.getResidentModelCount())
            assertTrue(coordinator.unloadActiveModel())
        } finally {
            runtime.close()
            prefs.setDefaultModelId(null)
            prefs.setPreferredActiveModelId(null)
            sandboxRoot.deleteRecursively()
        }
    }

    private class RecordingLocalDataSource : ModelMetadataLocalDataSource {
        private val map = linkedMapOf<String, InstalledModelRecord>()
        private val flow = MutableStateFlow<List<InstalledModelRecord>>(emptyList())

        override fun observeInstalledModels() = flow.asStateFlow()
        override suspend fun getAllInstalledModels() = map.values.toList()
        override suspend fun getInstalledModelById(modelId: String) = map[modelId]
        override suspend fun findBySha256(sha256Hash: String) =
            map.values.firstOrNull { it.sha256Hash.equals(sha256Hash, ignoreCase = true) }

        override suspend fun upsertInstalledModel(record: InstalledModelRecord) {
            map[record.modelId] = record
            flow.value = map.values.toList()
        }

        override suspend fun deleteInstalledModel(modelId: String): Int {
            val res = if (map.remove(modelId) != null) 1 else 0
            flow.value = map.values.toList()
            return res
        }

        override suspend fun updateLastUsed(modelId: String, timestampMillis: Long) {
            map[modelId]?.let { map[modelId] = it.copy(lastUsedAtMillis = timestampMillis) }
            flow.value = map.values.toList()
        }

        override suspend fun updateVerification(
            modelId: String,
            status: ModelVerificationStatus,
            provenance: ChecksumProvenance,
            verifiedAtMillis: Long
        ) {
            map[modelId]?.let {
                map[modelId] = it.copy(
                    verificationStatus = status,
                    checksumProvenance = provenance,
                    lastVerifiedAtMillis = verifiedAtMillis
                )
            }
            flow.value = map.values.toList()
        }
    }
}
