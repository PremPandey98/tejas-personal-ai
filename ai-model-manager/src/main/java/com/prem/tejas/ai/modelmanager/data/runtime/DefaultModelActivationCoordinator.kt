package com.prem.tejas.ai.modelmanager.data.runtime

import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.di.ModelManagerIoDispatcher
import com.prem.tejas.ai.modelmanager.domain.model.ActivationError
import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ActivationState
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.modelmanager.domain.model.SwitchPhase
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.ai.modelmanager.domain.runtime.ModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator
import com.prem.tejas.ai.runtime.LocalModelRuntime
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeInitResult
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.ai.runtime.memory.MemoryAvailabilityProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates safe single-resident model loading, switching, unloading, and deletion protection
 * on top of `:ai-runtime`'s [LocalModelRuntime].
 *
 * Strictly enforces `activeResidentModelCount <= 1` and never publishes a failed model as active.
 */
@Singleton
class DefaultModelActivationCoordinator internal constructor(
    private val localModelRuntime: LocalModelRuntime,
    private val memoryProvider: MemoryAvailabilityProvider,
    private val localDataSource: ModelMetadataLocalDataSource,
    private val preferencesDataSource: ModelPreferencesDataSource,
    private val storageDataSource: ModelStorageDataSource,
    private val catalogDataSource: ModelCatalogDataSource,
    private val ggufInspector: GgufMetadataInspector,
    private val lifecycleCoordinator: RuntimeLifecycleCoordinator,
    private val ioDispatcher: CoroutineDispatcher,
    private val minRamFloorBytes: Long = DEFAULT_MIN_RAM_FLOOR_BYTES,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : ModelActivationCoordinator, ActiveModelProvider {

    @Inject
    constructor(
        localModelRuntime: LocalModelRuntime,
        memoryProvider: MemoryAvailabilityProvider,
        localDataSource: ModelMetadataLocalDataSource,
        preferencesDataSource: ModelPreferencesDataSource,
        storageDataSource: ModelStorageDataSource,
        catalogDataSource: ModelCatalogDataSource,
        ggufInspector: GgufMetadataInspector,
        lifecycleCoordinator: RuntimeLifecycleCoordinator,
        @ModelManagerIoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(
        localModelRuntime = localModelRuntime,
        memoryProvider = memoryProvider,
        localDataSource = localDataSource,
        preferencesDataSource = preferencesDataSource,
        storageDataSource = storageDataSource,
        catalogDataSource = catalogDataSource,
        ggufInspector = ggufInspector,
        lifecycleCoordinator = lifecycleCoordinator,
        ioDispatcher = ioDispatcher,
        minRamFloorBytes = DEFAULT_MIN_RAM_FLOOR_BYTES
    )

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private var residentRecord: InstalledModelRecord? = null
    private var lastError: ActivationError? = null

    private val _activationState = MutableStateFlow<ActivationState>(ActivationState.Idle())
    override val activationState: StateFlow<ActivationState> = _activationState.asStateFlow()

    private val _activeModelSnapshot = MutableStateFlow(ActiveModelSnapshot())
    override val activeModelSnapshot: StateFlow<ActiveModelSnapshot> = _activeModelSnapshot.asStateFlow()

    init {
        scope.launch {
            localModelRuntime.runtimeState.collect { rtState ->
                syncExternalRuntimeChange(rtState)
            }
        }
        scope.launch {
            preferencesDataSource.observePreferences().collect {
                publishSnapshot(localModelRuntime.getRuntimeState())
            }
        }
    }

    override fun getResidentModelCount(): Int {
        val state = localModelRuntime.getRuntimeState()
        return when (state) {
            is RuntimeState.Ready,
            is RuntimeState.Generating,
            is RuntimeState.Cancelling -> 1
            else -> 0
        }
    }

    suspend fun isModelProtectedFromDeletion(modelId: String): Boolean = mutex.withLock {
        val runtimeState = localModelRuntime.getRuntimeState()
        val isRuntimeBusy = runtimeState is RuntimeState.Initializing ||
            runtimeState is RuntimeState.Generating ||
            runtimeState is RuntimeState.Cancelling
        if (isRuntimeBusy) {
            return@withLock true
        }
        if (residentRecord?.modelId == modelId && runtimeState is RuntimeState.Ready) {
            return@withLock true
        }
        val targetPath = localDataSource.getInstalledModelById(modelId)
            ?.let { runCatching { storageDataSource.resolveManagedFile(it.managedRelativePath).canonicalPath }.getOrNull() }
        if (targetPath != null && runtimeState is RuntimeState.Ready && runtimeState.modelInfo.modelPath == targetPath) {
            return@withLock true
        }
        false
    }

    override suspend fun activateModel(
        modelId: String,
        contextLengthOverride: Int?,
        threadCountOverride: Int?
    ): ActivationResult = mutex.withLock {
        lastError = null
        val previousResident = residentRecord

        // 1. Lifecycle safety guard
        _activationState.value = ActivationState.Switching(
            targetModelId = modelId,
            previousModelId = previousResident?.modelId,
            phase = SwitchPhase.CHECKING_LIFECYCLE
        )
        if (!lifecycleCoordinator.isForegroundSafeForModelLoad.value) {
            return@withLock failActivation(modelId, ActivationError.UnsafeLifecycleState)
        }

        // 2. Verify installed record exists
        val record = localDataSource.getInstalledModelById(modelId)
            ?: return@withLock failActivation(modelId, ActivationError.ModelNotInstalled)

        // 3. Validate managed file existence, size, and GGUF structure BEFORE unloading any active model
        _activationState.value = ActivationState.Switching(
            targetModelId = modelId,
            previousModelId = previousResident?.modelId,
            phase = SwitchPhase.VALIDATING_MODEL
        )
        val managedFile: File = try {
            storageDataSource.resolveManagedFile(record.managedRelativePath)
        } catch (t: Throwable) {
            return@withLock failActivation(
                modelId,
                ActivationError.MissingFile(t.message ?: "Invalid managed model path.")
            )
        }

        if (!managedFile.exists() || !managedFile.isFile) {
            localDataSource.updateVerification(
                modelId = modelId,
                status = ModelVerificationStatus.MISSING_FILE,
                provenance = record.checksumProvenance,
                verifiedAtMillis = clockMillis()
            )
            return@withLock failActivation(
                modelId,
                ActivationError.MissingFile("Model file '${managedFile.name}' is missing from TEJAS storage.")
            )
        }

        if (record.fileSizeBytes > 0L && managedFile.length() != record.fileSizeBytes) {
            localDataSource.updateVerification(
                modelId = modelId,
                status = ModelVerificationStatus.FAILED,
                provenance = ChecksumProvenance.MISMATCH,
                verifiedAtMillis = clockMillis()
            )
            return@withLock failActivation(
                modelId,
                ActivationError.CorruptOrInvalidGguf(
                    "Model file size mismatch on disk (${managedFile.length()} B vs expected ${record.fileSizeBytes} B)."
                )
            )
        }

        val inspection = withContext(ioDispatcher) { ggufInspector.inspect(managedFile) }
        if (!inspection.isValid || !inspection.isRuntimeArchitectureSupported) {
            localDataSource.updateVerification(
                modelId = modelId,
                status = ModelVerificationStatus.FAILED,
                provenance = record.checksumProvenance,
                verifiedAtMillis = clockMillis()
            )
            return@withLock failActivation(
                modelId,
                ActivationError.CorruptOrInvalidGguf(
                    inspection.failureReason ?: "Model failed GGUF structural validation."
                )
            )
        }

        val requiredFreeRamBytes = resolveRequiredRamBytes(record)
        val requestedContext = contextLengthOverride ?: record.recommendedContextLength
        val requestedThreads = threadCountOverride ?: record.recommendedThreads
        val runtimeConfig = RuntimeConfiguration(
            modelPath = managedFile.canonicalPath,
            contextLength = requestedContext,
            threadCount = requestedThreads,
            minAvailableMemoryBytes = requiredFreeRamBytes
        )

        // Check if target model is already loaded with same config
        val currentState = localModelRuntime.getRuntimeState()
        if (currentState is RuntimeState.Ready &&
            currentState.modelInfo.modelPath == managedFile.canonicalPath &&
            currentState.modelInfo.contextLength == requestedContext &&
            currentState.modelInfo.threadCount == requestedThreads
        ) {
            residentRecord = record
            preferencesDataSource.setPreferredActiveModelId(modelId)
            val now = clockMillis()
            localDataSource.updateLastUsed(modelId, now)
            _activationState.value = ActivationState.Idle(
                residentModelId = modelId,
                loadedModelInfo = currentState.modelInfo,
                residentCount = 1
            )
            publishSnapshot(currentState)
            return@withLock ActivationResult.Activated(
                model = record.copy(lastUsedAtMillis = now),
                loadedInfo = currentState.modelInfo,
                memoryDeltaBytes = 0L
            )
        }

        // If no model is resident, check RAM right now before touching runtime
        if (getResidentModelCount() == 0) {
            val availableNow = memoryProvider.getAvailableSystemMemoryBytes()
            if (availableNow != null && availableNow < requiredFreeRamBytes) {
                return@withLock failActivation(
                    modelId,
                    ActivationError.InsufficientMemory(availableNow, requiredFreeRamBytes)
                )
            }
        }

        val rssBeforeSwitch = memoryProvider.getProcessMemorySnapshot().currentRssBytes

        // 4-6. Stop active generation & close previous model BEFORE loading new model
        if (currentState is RuntimeState.Generating || currentState is RuntimeState.Cancelling) {
            _activationState.value = ActivationState.Switching(
                targetModelId = modelId,
                previousModelId = previousResident?.modelId,
                phase = SwitchPhase.STOPPING_ACTIVE_GENERATION
            )
            withContext(NonCancellable) {
                localModelRuntime.cancel()
            }
        }

        if (getResidentModelCount() > 0 || currentState !is RuntimeState.Uninitialized) {
            _activationState.value = ActivationState.Switching(
                targetModelId = modelId,
                previousModelId = previousResident?.modelId,
                phase = SwitchPhase.UNLOADING_PREVIOUS_MODEL
            )
            withContext(NonCancellable) {
                localModelRuntime.close()
                residentRecord = null
            }
        }

        // Assert single-resident invariant: resident count MUST be 0 before loading new model
        check(getResidentModelCount() == 0) {
            "Runtime still reports an active model after close()."
        }

        // 7. Re-check RAM after previous model resources were released
        _activationState.value = ActivationState.Switching(
            targetModelId = modelId,
            previousModelId = previousResident?.modelId,
            phase = SwitchPhase.CHECKING_MEMORY
        )
        val availableAfterUnload = memoryProvider.getAvailableSystemMemoryBytes()
        if (availableAfterUnload != null && availableAfterUnload < requiredFreeRamBytes) {
            return@withLock failActivation(
                modelId,
                ActivationError.InsufficientMemory(availableAfterUnload, requiredFreeRamBytes)
            )
        }

        // Guard backgrounding before native load
        if (!lifecycleCoordinator.isForegroundSafeForModelLoad.value) {
            return@withLock failActivation(modelId, ActivationError.UnsafeLifecycleState)
        }

        // 8-10. Initialize selected model and confirm success
        _activationState.value = ActivationState.Switching(
            targetModelId = modelId,
            previousModelId = previousResident?.modelId,
            phase = SwitchPhase.INITIALIZING_MODEL
        )

        return@withLock try {
            currentCoroutineContext().ensureActive()
            val initResult = localModelRuntime.initialize(managedFile.canonicalPath, runtimeConfig)
            currentCoroutineContext().ensureActive()

            when (initResult) {
                is RuntimeInitResult.Loaded,
                is RuntimeInitResult.AlreadyLoaded -> {
                    val loadedInfo = when (initResult) {
                        is RuntimeInitResult.Loaded -> initResult.modelInfo
                        is RuntimeInitResult.AlreadyLoaded -> initResult.modelInfo
                        is RuntimeInitResult.Failed -> error("Unreachable")
                    }
                    val now = clockMillis()
                    residentRecord = record.copy(lastUsedAtMillis = now)
                    localDataSource.updateLastUsed(modelId, now)
                    preferencesDataSource.setPreferredActiveModelId(modelId)

                    val rssAfterLoad = memoryProvider.getProcessMemorySnapshot().currentRssBytes
                    val deltaBytes = if (rssBeforeSwitch != null && rssAfterLoad != null) {
                        rssAfterLoad - rssBeforeSwitch
                    } else null

                    _activationState.value = ActivationState.Idle(
                        residentModelId = modelId,
                        loadedModelInfo = loadedInfo,
                        residentCount = 1
                    )
                    publishSnapshot(localModelRuntime.getRuntimeState())
                    ActivationResult.Activated(
                        model = residentRecord!!,
                        loadedInfo = loadedInfo,
                        memoryDeltaBytes = deltaBytes
                    )
                }

                is RuntimeInitResult.Failed -> {
                    withContext(NonCancellable) {
                        localModelRuntime.close()
                        residentRecord = null
                    }
                    failActivation(
                        modelId,
                        ActivationError.NativeInitializationFailed(initResult.error)
                    )
                }
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                localModelRuntime.close()
                residentRecord = null
                failActivation(modelId, ActivationError.Cancelled)
            }
            throw ce
        }
    }

    override suspend fun unloadActiveModel(): Boolean = mutex.withLock {
        val state = localModelRuntime.getRuntimeState()
        if (state is RuntimeState.Generating || state is RuntimeState.Cancelling) {
            localModelRuntime.cancel()
        }
        localModelRuntime.close()
        residentRecord = null
        lastError = null
        _activationState.value = ActivationState.Idle(residentModelId = null, loadedModelInfo = null, residentCount = 0)
        publishSnapshot(localModelRuntime.getRuntimeState())
        getResidentModelCount() == 0
    }

    private suspend fun failActivation(
        attemptedModelId: String,
        error: ActivationError
    ): ActivationResult.Failed {
        residentRecord = if (getResidentModelCount() > 0) residentRecord else null
        lastError = error
        _activationState.value = ActivationState.Failed(attemptedModelId, error)
        publishSnapshot(localModelRuntime.getRuntimeState())
        return ActivationResult.Failed(error)
    }

    private fun resolveRequiredRamBytes(record: InstalledModelRecord): Long {
        val catalogMin = record.catalogId
            ?.let { catalogDataSource.findById(it)?.compatibility?.minRequiredFreeRamBytes }
        return catalogMin ?: maxOf(minRamFloorBytes, record.fileSizeBytes + 700L * 1024L * 1024L)
    }

    private suspend fun syncExternalRuntimeChange(rtState: RuntimeState) {
        when (rtState) {
            is RuntimeState.Closed,
            is RuntimeState.Uninitialized,
            is RuntimeState.Error -> {
                residentRecord = null
                if (_activationState.value is ActivationState.Idle) {
                    _activationState.value = ActivationState.Idle(
                        residentModelId = null,
                        loadedModelInfo = null,
                        residentCount = 0
                    )
                }
            }

            is RuntimeState.Ready,
            is RuntimeState.Generating,
            is RuntimeState.Cancelling -> {
                val activePath = when (rtState) {
                    is RuntimeState.Ready -> rtState.modelInfo.modelPath
                    is RuntimeState.Generating -> rtState.modelPath
                    is RuntimeState.Cancelling -> rtState.modelPath
                    else -> null
                }
                if (activePath != null && residentRecord == null) {
                    residentRecord = localDataSource.getAllInstalledModels().firstOrNull { rec ->
                        runCatching {
                            storageDataSource.resolveManagedFile(rec.managedRelativePath).canonicalPath
                        }.getOrNull() == activePath
                    }
                }
            }

            is RuntimeState.Initializing -> Unit
        }
        publishSnapshot(rtState)
    }

    private suspend fun publishSnapshot(rtState: RuntimeState) {
        val prefs = preferencesDataSource.getPreferences()
        val preferred = prefs.preferredActiveModelId?.let { id ->
            localDataSource.getInstalledModelById(id)
        }
        val residentCount = getResidentModelCount()
        val currentResident = if (residentCount == 1) residentRecord else null
        _activeModelSnapshot.value = ActiveModelSnapshot(
            residentModel = currentResident,
            preferredModel = preferred,
            runtimeState = rtState,
            activeResidentModelCount = residentCount,
            activationState = _activationState.value,
            lastActivationError = lastError
        )
    }

    companion object {
        private const val DEFAULT_MIN_RAM_FLOOR_BYTES = 1_600_000_000L
    }
}

