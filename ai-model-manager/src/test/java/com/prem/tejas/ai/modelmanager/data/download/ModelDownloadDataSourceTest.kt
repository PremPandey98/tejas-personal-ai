package com.prem.tejas.ai.modelmanager.data.download

import com.prem.tejas.ai.modelmanager.FakeNetworkPolicyChecker
import com.prem.tejas.ai.modelmanager.InMemoryModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.InMemoryModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.ModelManagerTestFixtures
import com.prem.tejas.ai.modelmanager.NoopDownloadServiceController
import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.DownloadActionResult
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibility
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelDownloadState
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelLicense
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelMetadata
import com.prem.tejas.ai.modelmanager.domain.model.ModelSource
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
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
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ModelDownloadDataSourceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var managedDir: File
    private lateinit var tempDir: File
    private lateinit var localDataSource: InMemoryModelMetadataLocalDataSource
    private lateinit var prefsDataSource: InMemoryModelPreferencesDataSource
    private lateinit var networkChecker: FakeNetworkPolicyChecker
    private var simulatedAvailableBytes: Long = 10_000_000_000L

    @Before
    fun setUp() {
        managedDir = File(tempFolder.root, "ai_models").apply { mkdirs() }
        tempDir = File(tempFolder.root, "ai_models_tmp").apply { mkdirs() }
        localDataSource = InMemoryModelMetadataLocalDataSource()
        prefsDataSource = InMemoryModelPreferencesDataSource(ModelManagerPreferences(wifiOnlyDownloads = true))
        networkChecker = FakeNetworkPolicyChecker()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun createDownloader(meta: ModelMetadata): ModelDownloadDataSource {
        val storage = ModelStorageDataSource(managedDir, tempDir) { simulatedAvailableBytes }
        val inspector = GgufMetadataInspector(ModelFileValidator(minFileSizeBytes = 64L))
        return ModelDownloadDataSource(
            catalogDataSource = ModelCatalogDataSource(),
            storageDataSource = storage,
            localDataSource = localDataSource,
            preferencesDataSource = prefsDataSource,
            networkPolicyChecker = networkChecker,
            ggufInspector = inspector,
            serviceController = NoopDownloadServiceController(),
            ioDispatcher = Dispatchers.IO,
            allowLoopbackHttpForTesting = true,
            storageSafetyBufferBytes = 1024L,
            customCatalogLookup = { id -> if (id == meta.id) meta else null }
        )
    }

    private fun fixtureMeta(
        id: String,
        bytes: ByteArray,
        expectedSha: String? = ModelManagerTestFixtures.sha256Hex(bytes),
        path: String = "/model.gguf"
    ): ModelMetadata {
        val url = "http://127.0.0.1:${server.address.port}$path"
        return ModelMetadata(
            id = id,
            displayName = "Test Model",
            family = "Qwen2",
            parameterSize = "Fixture",
            quantization = "Q4_K_M",
            format = ModelFormat.GGUF,
            fileName = "test.gguf",
            approximateSizeBytes = bytes.size.toLong(),
            expectedSha256 = expectedSha,
            checksumProvenance = ChecksumProvenance.PUBLISHER_VERIFIED,
            publisher = "Unit Test",
            license = ModelLicense("Apache-2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
            source = ModelSource.CatalogDownload(url, "https://huggingface.co/Qwen"),
            compatibility = ModelCompatibility(
                status = ModelCompatibilityStatus.VERIFIED_RECOMMENDED,
                supportedArchitecture = "qwen2",
                requiredRuntime = "llama.cpp",
                defaultContextLength = 2048,
                maxVerifiedContextLength = 2048,
                nativeMaxContextLength = 4096,
                recommendedThreadCount = 4,
                expectedPeakRamBytes = 1_600_000_000L,
                minRequiredFreeRamBytes = 1_600_000_000L,
                notes = "Test fixture"
            )
        )
    }

    @Test
    fun `successful download verifies SHA256 and GGUF then promotes atomically`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 4096)
        val expectedSha = ModelManagerTestFixtures.sha256Hex(payload)
        server.createContext("/valid.gguf") { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }

        val meta = fixtureMeta("fixture_ok", payload, expectedSha, "/valid.gguf")
        val dl = createDownloader(meta)

        val result = dl.startOrResumeDownload(meta.id)
        assertEquals(DownloadActionResult.Started, result)
        dl.awaitActiveDownloadForTesting(meta.id)

        val state = dl.downloads.value[meta.id]
        assertTrue("Expected Completed, got $state", state is ModelDownloadState.Completed)

        val installed = localDataSource.getInstalledModelById(meta.id)
        assertNotNull(installed)
        assertEquals(expectedSha, installed!!.sha256Hash)
        assertEquals(ModelVerificationStatus.VERIFIED_PUBLISHER, installed.verificationStatus)
        assertTrue(File(managedDir, installed.managedRelativePath).exists())
        assertEquals(0, tempDir.listFiles()?.size ?: 0)
    }

    @Test
    fun `sha256 mismatch rejects corrupt file and leaves no installed record or temp file`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 1024)
        server.createContext("/badsha.gguf") { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }

        val wrongSha = "0".repeat(64)
        val meta = fixtureMeta("fixture_badsha", payload, wrongSha, "/badsha.gguf")
        val dl = createDownloader(meta)

        assertEquals(DownloadActionResult.Started, dl.startOrResumeDownload(meta.id))
        dl.awaitActiveDownloadForTesting(meta.id)

        val state = dl.downloads.value[meta.id]
        assertTrue("Expected Failed state, got $state", state is ModelDownloadState.Failed)
        assertNull(localDataSource.getInstalledModelById(meta.id))
        assertEquals(0, managedDir.listFiles()?.size ?: 0)
        assertEquals(0, tempDir.listFiles()?.size ?: 0)
    }

    @Test
    fun `retry succeeds after transient HTTP 500 error`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 1024)
        val calls = AtomicInteger(0)
        server.createContext("/flaky.gguf") { ex ->
            if (calls.incrementAndGet() == 1) {
                ex.sendResponseHeaders(500, -1)
                ex.close()
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
        }

        val meta = fixtureMeta("fixture_retry", payload, path = "/flaky.gguf")
        val dl = createDownloader(meta)

        assertEquals(DownloadActionResult.Started, dl.startOrResumeDownload(meta.id))
        dl.awaitActiveDownloadForTesting(meta.id)
        assertTrue(dl.downloads.value[meta.id] is ModelDownloadState.Failed)

        assertEquals(DownloadActionResult.Started, dl.startOrResumeDownload(meta.id))
        dl.awaitActiveDownloadForTesting(meta.id)
        assertTrue(dl.downloads.value[meta.id] is ModelDownloadState.Completed)
    }

    @Test
    fun `range resume finishes partial download and verifies checksum`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 8192)
        val half = payload.size / 2
        val partFile = File(tempDir, "fixture_resume.gguf.part")
        partFile.writeBytes(payload.copyOfRange(0, half))

        var observedRange: String? = null
        server.createContext("/resume.gguf") { ex ->
            observedRange = ex.requestHeaders.getFirst("Range")
            val remaining = payload.copyOfRange(half, payload.size)
            ex.responseHeaders.add("Content-Range", "bytes $half-${payload.size - 1}/${payload.size}")
            ex.sendResponseHeaders(206, remaining.size.toLong())
            ex.responseBody.use { it.write(remaining) }
        }

        val meta = fixtureMeta("fixture_resume", payload, path = "/resume.gguf")
        val dl = createDownloader(meta)

        assertEquals(DownloadActionResult.Started, dl.startOrResumeDownload(meta.id))
        dl.awaitActiveDownloadForTesting(meta.id)

        assertEquals("bytes=$half-", observedRange)
        assertTrue(dl.downloads.value[meta.id] is ModelDownloadState.Completed)
        assertNotNull(localDataSource.getInstalledModelById(meta.id))
    }

    @Test
    fun `wifi only policy blocks metered cellular downloads until disabled`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 256)
        val meta = fixtureMeta("fixture_wifi", payload)
        networkChecker.status = NetworkStatus(isConnected = true, isUnmeteredWifi = false)
        val dl = createDownloader(meta)

        val blocked = dl.startOrResumeDownload(meta.id)
        assertTrue(blocked is DownloadActionResult.BlockedWifiOnly)

        prefsDataSource.setWifiOnlyDownloads(false)
        server.createContext("/model.gguf") { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        val allowed = dl.startOrResumeDownload(meta.id)
        assertEquals(DownloadActionResult.Started, allowed)
        dl.awaitActiveDownloadForTesting(meta.id)
        assertTrue(dl.downloads.value[meta.id] is ModelDownloadState.Completed)
    }

    @Test
    fun `insufficient storage rejects download before network transfer`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 4096)
        val meta = fixtureMeta("fixture_space", payload)
        simulatedAvailableBytes = 100L
        val dl = createDownloader(meta)

        val res = dl.startOrResumeDownload(meta.id)
        assertTrue(res is DownloadActionResult.BlockedInsufficientStorage)
    }

    @Test
    fun `cancel removes partial temp file and updates state`() = runTest {
        val payload = ModelManagerTestFixtures.buildValidGgufBytes(paddingBytes = 512)
        val meta = fixtureMeta("fixture_cancel", payload)
        File(tempDir, "${meta.id}.gguf.part").writeBytes(payload.copyOfRange(0, 128))
        val dl = createDownloader(meta)
        dl.restorePartialStatesFromDisk()
        assertTrue(dl.downloads.value[meta.id] is ModelDownloadState.Paused)

        dl.cancelDownload(meta.id)
        assertEquals(ModelDownloadState.Cancelled, dl.downloads.value[meta.id])
        assertFalse(File(tempDir, "${meta.id}.gguf.part").exists())
    }
}

