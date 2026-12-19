package com.prem.tejas.ai.modelmanager.data.importer

import com.prem.tejas.ai.modelmanager.InMemoryModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.ModelManagerTestFixtures
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

class ModelInstallationDataSourceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var managedDir: File
    private lateinit var tempDir: File
    private lateinit var sourceDir: File
    private lateinit var localDataSource: InMemoryModelMetadataLocalDataSource

    @Before
    fun setUp() {
        managedDir = File(tempFolder.root, "ai_models").apply { mkdirs() }
        tempDir = File(tempFolder.root, "ai_models_tmp").apply { mkdirs() }
        sourceDir = File(tempFolder.root, "user_downloads").apply { mkdirs() }
        localDataSource = InMemoryModelMetadataLocalDataSource()
    }

    @Test
    fun `valid gguf import calculates sha256 prevents duplicates and keeps original file`() = runTest {
        val bytes = ModelManagerTestFixtures.buildValidGgufBytes(architecture = "llama", name = "Custom-Llama-1B", paddingBytes = 512)
        val originalFile = File(sourceDir, "Custom-Llama-1B-Q4_K_M.gguf").apply { writeBytes(bytes) }
        val storage = ModelStorageDataSource(managedDir, tempDir) { 5_000_000_000L }
        val inspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L))

        val importer = ModelInstallationDataSource(
            storageDataSource = storage,
            localDataSource = localDataSource,
            ggufInspector = inspector,
            ioDispatcher = Dispatchers.IO,
            metadataReader = { UriSourceMetadata(originalFile.name, originalFile.length()) },
            streamOpener = { FileInputStream(originalFile) },
            storageSafetyBufferBytes = 1024L
        )

        val firstOutcome = importer.importFromUri("content://com.example.docs/1")
        assertTrue("Expected Success, got $firstOutcome", firstOutcome is ModelInstallationState.Success)
        val installed = (firstOutcome as ModelInstallationState.Success).model
        assertEquals(ModelManagerTestFixtures.sha256Hex(bytes), installed.sha256Hash)
        assertEquals(ChecksumProvenance.LOCALLY_CALCULATED, installed.checksumProvenance)
        assertEquals(ModelVerificationStatus.VERIFIED_LOCAL_SHA256, installed.verificationStatus)
        assertEquals("Q4_K_M", installed.quantization)
        assertTrue("Original user file must not be deleted", originalFile.exists())
        assertEquals(0, tempDir.listFiles()?.size ?: 0)

        // Second import of identical binary must detect duplicate via SHA-256
        val secondOutcome = importer.importFromUri("content://com.example.docs/2")
        assertTrue(secondOutcome is ModelInstallationState.DuplicateDetected)
        assertEquals(1, localDataSource.getAllInstalledModels().size)
    }

    @Test
    fun `invalid extension and non-gguf content are rejected cleanly`() = runTest {
        val storage = ModelStorageDataSource(managedDir, tempDir) { 5_000_000_000L }
        val inspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L))

        val badExtImporter = ModelInstallationDataSource(
            storageDataSource = storage,
            localDataSource = localDataSource,
            ggufInspector = inspector,
            ioDispatcher = Dispatchers.IO,
            metadataReader = { UriSourceMetadata("weights.bin", 1024L) },
            streamOpener = { ByteArrayInputStream(ByteArray(1024)) },
            storageSafetyBufferBytes = 1024L
        )
        val badExt = badExtImporter.importFromUri("content://docs/weights.bin")
        assertTrue(badExt is ModelInstallationState.Failed)

        val badMagicImporter = ModelInstallationDataSource(
            storageDataSource = storage,
            localDataSource = localDataSource,
            ggufInspector = inspector,
            ioDispatcher = Dispatchers.IO,
            metadataReader = { UriSourceMetadata("corrupt.gguf", 512L) },
            streamOpener = { ByteArrayInputStream(ByteArray(512) { 0x11 }) },
            storageSafetyBufferBytes = 1024L
        )
        val badMagic = badMagicImporter.importFromUri("content://docs/corrupt.gguf")
        assertTrue(badMagic is ModelInstallationState.Failed)
        assertEquals(0, localDataSource.getAllInstalledModels().size)
        assertEquals(0, tempDir.listFiles()?.size ?: 0)
    }
}

