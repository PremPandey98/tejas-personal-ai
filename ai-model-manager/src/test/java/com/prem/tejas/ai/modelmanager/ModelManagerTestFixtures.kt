package com.prem.tejas.ai.modelmanager

import com.prem.tejas.ai.modelmanager.data.download.DownloadServiceController
import com.prem.tejas.ai.modelmanager.data.download.NetworkPolicyChecker
import com.prem.tejas.ai.modelmanager.data.download.NetworkStatus
import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.InferenceMetrics
import com.prem.tejas.ai.runtime.LoadedModelInfo
import com.prem.tejas.ai.runtime.LocalModelRuntime
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeError
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import com.prem.tejas.ai.runtime.RuntimeInitResult
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.ai.runtime.Token
import com.prem.tejas.ai.runtime.memory.MemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.memory.ProcessMemorySnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest

internal object ModelManagerTestFixtures {

    /**
     * Builds a minimal valid GGUF v3 binary containing `general.architecture` and `general.name` KV entries.
     */
    fun buildValidGgufBytes(
        architecture: String = "qwen2",
        name: String = "test-model",
        paddingBytes: Int = 256
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeLeInt(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeLeLong(v: Long) {
            for (s in 0 until 64 step 8) {
                out.write(((v ushr s) and 0xFFL).toInt())
            }
        }
        fun writeGgufString(s: String) {
            val bytes = s.toByteArray(Charsets.UTF_8)
            writeLeLong(bytes.size.toLong())
            out.write(bytes)
        }

        // Magic "GGUF" LE: 'G','G','U','F'
        out.write(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()))
        writeLeInt(3) // version 3
        writeLeLong(1L) // tensor count = 1
        writeLeLong(2L) // kv count = 2

        // KV 1: general.architecture -> TYPE_STRING (8)
        writeGgufString("general.architecture")
        writeLeInt(8)
        writeGgufString(architecture)

        // KV 2: general.name -> TYPE_STRING (8)
        writeGgufString("general.name")
        writeLeInt(8)
        writeGgufString(name)

        // Trailing non-empty payload
        repeat(paddingBytes) { idx -> out.write((idx and 0xFF)) }
        return out.toByteArray()
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

internal class InMemoryModelMetadataLocalDataSource : ModelMetadataLocalDataSource {
    private val map = linkedMapOf<String, InstalledModelRecord>()
    private val flow = MutableStateFlow<List<InstalledModelRecord>>(emptyList())

    override fun observeInstalledModels(): Flow<List<InstalledModelRecord>> = flow.asStateFlow()
    override suspend fun getAllInstalledModels(): List<InstalledModelRecord> = map.values.toList()
    override suspend fun getInstalledModelById(modelId: String): InstalledModelRecord? = map[modelId]
    override suspend fun findBySha256(sha256Hash: String): InstalledModelRecord? =
        map.values.firstOrNull { it.sha256Hash.equals(sha256Hash, ignoreCase = true) }

    override suspend fun upsertInstalledModel(record: InstalledModelRecord) {
        map[record.modelId] = record
        emit()
    }

    override suspend fun deleteInstalledModel(modelId: String): Int {
        val removed = if (map.remove(modelId) != null) 1 else 0
        emit()
        return removed
    }

    override suspend fun updateLastUsed(modelId: String, timestampMillis: Long) {
        val current = map[modelId] ?: return
        map[modelId] = current.copy(lastUsedAtMillis = timestampMillis)
        emit()
    }

    override suspend fun updateVerification(
        modelId: String,
        status: ModelVerificationStatus,
        provenance: ChecksumProvenance,
        verifiedAtMillis: Long
    ) {
        val current = map[modelId] ?: return
        map[modelId] = current.copy(
            verificationStatus = status,
            checksumProvenance = provenance,
            lastVerifiedAtMillis = verifiedAtMillis
        )
        emit()
    }

    private fun emit() {
        flow.value = map.values.sortedByDescending { it.installedAtMillis }
    }
}

internal class InMemoryModelPreferencesDataSource(
    initial: ModelManagerPreferences = ModelManagerPreferences()
) : ModelPreferencesDataSource {
    private val flow = MutableStateFlow(initial)
    override fun observePreferences(): Flow<ModelManagerPreferences> = flow.asStateFlow()
    override fun getPreferences(): ModelManagerPreferences = flow.value

    override suspend fun setDefaultModelId(modelId: String?) {
        flow.value = flow.value.copy(defaultModelId = modelId)
    }

    override suspend fun setPreferredActiveModelId(modelId: String?) {
        flow.value = flow.value.copy(preferredActiveModelId = modelId)
    }

    override suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        flow.value = flow.value.copy(wifiOnlyDownloads = enabled)
    }
}

internal class FakeNetworkPolicyChecker(
    var status: NetworkStatus = NetworkStatus(isConnected = true, isUnmeteredWifi = true)
) : NetworkPolicyChecker {
    override fun currentStatus(): NetworkStatus = status
}

internal class NoopDownloadServiceController : DownloadServiceController {
    var starts = 0
    var finishes = 0
    override fun onDownloadStarted(modelId: String, displayName: String) { starts++ }
    override fun onDownloadProgress(modelId: String, displayName: String, progressPercent: Int) {}
    override fun onDownloadFinished(modelId: String, remainingActiveDownloads: Int) { finishes++ }
}

internal class FakeMemoryAvailabilityProvider(
    var availableBytes: Long? = 6_000_000_000L,
    var currentRssBytes: Long = 200_000_000L
) : MemoryAvailabilityProvider {
    override fun getAvailableSystemMemoryBytes(): Long? = availableBytes
    override fun getProcessMemorySnapshot(): ProcessMemorySnapshot =
        ProcessMemorySnapshot(
            availableSystemMemoryBytes = availableBytes,
            peakRssBytes = currentRssBytes,
            currentRssBytes = currentRssBytes
        )
}

internal class FakeLocalModelRuntime : LocalModelRuntime {
    private val _runtimeState = MutableStateFlow<RuntimeState>(RuntimeState.Uninitialized)
    override val runtimeState: StateFlow<RuntimeState> = _runtimeState.asStateFlow()

    val initializeCalls = mutableListOf<String>()
    var closeCount = 0
    var cancelCount = 0
    var initDelayMs = 0L
    var failPaths = mutableSetOf<String>()
    var activeLoadedModels = mutableSetOf<String>()
    var maxObservedConcurrentResident = 0

    override suspend fun initialize(modelPath: String, configuration: RuntimeConfiguration): RuntimeInitResult {
        initializeCalls += modelPath
        _runtimeState.value = RuntimeState.Initializing(modelPath)
        if (initDelayMs > 0L) delay(initDelayMs)

        if (modelPath in failPaths) {
            val err = RuntimeError(RuntimeErrorCode.NATIVE_LOAD_FAILED, "Simulated native load failure")
            _runtimeState.value = RuntimeState.Error(err, modelPath)
            return RuntimeInitResult.Failed(err)
        }

        // Enforce single-resident invariant internally as real runtime does
        activeLoadedModels.clear()
        activeLoadedModels.add(modelPath)
        maxObservedConcurrentResident = maxOf(maxObservedConcurrentResident, activeLoadedModels.size)

        val info = LoadedModelInfo(
            modelPath = modelPath,
            fileSizeBytes = 512L,
            ggufVersion = 3,
            tensorCount = 1L,
            contextLength = configuration.contextLength,
            threadCount = configuration.threadCount,
            vocabSize = 32000,
            trainedContextLength = 32768,
            hasChatTemplate = true,
            kleidiAiEnabled = true,
            loadDurationMs = 15.0
        )
        _runtimeState.value = RuntimeState.Ready(info)
        return RuntimeInitResult.Loaded(info)
    }

    fun markGenerating(modelPath: String) {
        _runtimeState.value = RuntimeState.Generating(modelPath, "req-1")
    }

    override fun generate(request: GenerationRequest): Flow<Token> = emptyFlow()

    override suspend fun cancel() {
        cancelCount++
        val cur = _runtimeState.value
        if (cur is RuntimeState.Generating) {
            _runtimeState.value = RuntimeState.Ready(
                LoadedModelInfo(
                    modelPath = cur.modelPath,
                    fileSizeBytes = 512L,
                    ggufVersion = 3,
                    tensorCount = 1L,
                    contextLength = 2048,
                    threadCount = 4,
                    vocabSize = 32000,
                    trainedContextLength = 32768,
                    hasChatTemplate = true,
                    kleidiAiEnabled = true,
                    loadDurationMs = 10.0
                )
            )
        }
    }

    override fun getRuntimeState(): RuntimeState = _runtimeState.value
    override fun getInferenceMetrics(): InferenceMetrics? = null

    override fun close() {
        closeCount++
        activeLoadedModels.clear()
        _runtimeState.value = RuntimeState.Closed
    }
}

