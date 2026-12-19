package com.prem.tejas.ai.runtime.engine

import com.prem.tejas.ai.runtime.AiRuntimeException
import com.prem.tejas.ai.runtime.FinishReason
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.InferenceMetrics
import com.prem.tejas.ai.runtime.LoadedModelInfo
import com.prem.tejas.ai.runtime.LocalModelRuntime
import com.prem.tejas.ai.runtime.MetricsCalculator
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeError
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import com.prem.tejas.ai.runtime.RuntimeInitResult
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.ai.runtime.Token
import com.prem.tejas.ai.runtime.memory.MemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.nativebridge.LlamaNativeEngine
import com.prem.tejas.ai.runtime.nativebridge.NativeGenerationSummary
import com.prem.tejas.ai.runtime.nativebridge.NativeRuntimeException
import com.prem.tejas.ai.runtime.nativebridge.NativeTokenSink
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import com.prem.tejas.ai.runtime.validation.ModelValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thread-safe [LocalModelRuntime] backed by llama.cpp via [LlamaNativeEngine].
 *
 * Lifecycle guarantees:
 * - Only one resident model is held in native memory at a time; loading another model releases the prior one first.
 * - Repeated [initialize] calls with an identical canonical path and load config return [RuntimeInitResult.AlreadyLoaded].
 * - Concurrent [generate] calls fail immediately with [RuntimeErrorCode.RUNTIME_BUSY].
 * - Both Kotlin Flow cancellation and explicit [cancel] propagate immediately to native C++ flags.
 * - [close] is idempotent, signals native cancellation, awaits active generation unwind, and releases native memory.
 */
@Singleton
class LlamaCppLocalModelRuntime(
    private val nativeEngine: LlamaNativeEngine,
    private val modelFileValidator: ModelFileValidator,
    private val memoryProvider: MemoryAvailabilityProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : LocalModelRuntime {

    @Inject
    constructor(
        nativeEngine: LlamaNativeEngine,
        modelFileValidator: ModelFileValidator,
        memoryProvider: MemoryAvailabilityProvider
    ) : this(
        nativeEngine = nativeEngine,
        modelFileValidator = modelFileValidator,
        memoryProvider = memoryProvider,
        ioDispatcher = Dispatchers.IO
    )

    private val lifecycleMutex = Mutex()
    private val nativeResourceLock = Any()

    private val activeHandle = AtomicLong(0L)
    private val initializingHandle = AtomicLong(0L)
    private val cancelRequestedDuringInit = AtomicBoolean(false)
    private val generating = AtomicBoolean(false)
    private val activeGenerationLatch = AtomicReference<CountDownLatch?>(null)

    private val loadedModelInfo = AtomicReference<LoadedModelInfo?>(null)
    private val activeConfiguration = AtomicReference<RuntimeConfiguration?>(null)
    private val latestMetrics = AtomicReference<InferenceMetrics?>(null)

    private val _runtimeState = MutableStateFlow<RuntimeState>(RuntimeState.Uninitialized)
    override val runtimeState: StateFlow<RuntimeState> = _runtimeState.asStateFlow()

    override fun getRuntimeState(): RuntimeState = _runtimeState.value

    override fun getInferenceMetrics(): InferenceMetrics? = latestMetrics.get()

    override suspend fun initialize(
        modelPath: String,
        configuration: RuntimeConfiguration
    ): RuntimeInitResult = lifecycleMutex.withLock {
        if (generating.get() || _runtimeState.value is RuntimeState.Generating || _runtimeState.value is RuntimeState.Cancelling) {
            return@withLock RuntimeInitResult.Failed(
                RuntimeError(
                    code = RuntimeErrorCode.RUNTIME_BUSY,
                    message = "Cannot initialize while a generation is active."
                )
            )
        }

        val resolvedConfig = try {
            configuration.withModelPath(modelPath)
        } catch (t: IllegalArgumentException) {
            val err = RuntimeError(
                code = RuntimeErrorCode.INVALID_CONFIGURATION,
                message = t.message ?: "Invalid runtime configuration.",
                causeClassName = t::class.java.name
            )
            releaseLoadedResourcesOnError(err, loadedModelInfo.get()?.modelPath)
            return@withLock RuntimeInitResult.Failed(err)
        }

        val validation = withContext(ioDispatcher) {
            modelFileValidator.validate(modelPath)
        }
        val validatedFile = when (validation) {
            is ModelValidationResult.Valid -> validation.file
            is ModelValidationResult.Invalid -> {
                releaseLoadedResourcesOnError(validation.error, loadedModelInfo.get()?.modelPath)
                return@withLock RuntimeInitResult.Failed(validation.error)
            }
        }

        val canonicalConfig = resolvedConfig.withModelPath(validatedFile.canonicalPath)
        val currentState = _runtimeState.value
        val existingConfig = activeConfiguration.get()
        val existingInfo = loadedModelInfo.get()
        if (currentState is RuntimeState.Ready &&
            existingConfig != null &&
            existingInfo != null &&
            activeHandle.get() != 0L &&
            !existingConfig.requiresNativeReload(canonicalConfig)
        ) {
            activeConfiguration.set(canonicalConfig)
            return@withLock RuntimeInitResult.AlreadyLoaded(existingInfo)
        }

        // Release any previous model BEFORE loading another one so only one large LLM is in RAM.
        releaseActiveNativeModel()
        _runtimeState.value = RuntimeState.Initializing(validatedFile.canonicalPath)
        cancelRequestedDuringInit.set(false)

        val availableBytes = memoryProvider.getAvailableSystemMemoryBytes()
        if (availableBytes != null && canonicalConfig.minAvailableMemoryBytes > 0L) {
            val requiredBytes = maxOf(canonicalConfig.minAvailableMemoryBytes, validatedFile.fileSizeBytes)
            if (availableBytes < requiredBytes) {
                val err = RuntimeError(
                    code = RuntimeErrorCode.INSUFFICIENT_MEMORY,
                    message = "Insufficient available memory ($availableBytes bytes) for model " +
                        "(${validatedFile.fileSizeBytes} bytes, threshold $requiredBytes bytes)."
                )
                _runtimeState.value = RuntimeState.Error(err, validatedFile.canonicalPath)
                return@withLock RuntimeInitResult.Failed(err)
            }
        }

        var pendingHandle = 0L
        return@withLock try {
            withContext(ioDispatcher) {
                currentCoroutineContext().ensureActive()
                pendingHandle = nativeEngine.createHandle()
                initializingHandle.set(pendingHandle)
                if (cancelRequestedDuringInit.get()) {
                    throw CancellationException("Initialization cancelled before native load.")
                }

                val metadata = nativeEngine.loadModel(pendingHandle, validatedFile.canonicalPath, canonicalConfig)
                if (cancelRequestedDuringInit.get()) {
                    throw CancellationException("Initialization cancelled after native load.")
                }
                currentCoroutineContext().ensureActive()

                val modelInfo = LoadedModelInfo(
                    modelPath = validatedFile.canonicalPath,
                    fileSizeBytes = validatedFile.fileSizeBytes,
                    ggufVersion = validatedFile.ggufVersion,
                    tensorCount = validatedFile.tensorCount,
                    contextLength = canonicalConfig.contextLength,
                    threadCount = canonicalConfig.threadCount,
                    vocabSize = metadata.vocabSize,
                    trainedContextLength = metadata.trainedContextLength,
                    hasChatTemplate = metadata.hasChatTemplate,
                    kleidiAiEnabled = metadata.kleidiAiEnabled,
                    loadDurationMs = metadata.modelLoadDurationMs
                )

                synchronized(nativeResourceLock) {
                    activeHandle.set(pendingHandle)
                    initializingHandle.set(0L)
                    loadedModelInfo.set(modelInfo)
                    activeConfiguration.set(canonicalConfig)
                }

                val memSnapshot = memoryProvider.getProcessMemorySnapshot()
                latestMetrics.set(
                    InferenceMetrics(
                        modelPath = validatedFile.canonicalPath,
                        requestId = null,
                        modelLoadDurationMs = metadata.modelLoadDurationMs,
                        contextInitDurationMs = metadata.contextInitDurationMs,
                        timeToFirstTokenMs = null,
                        promptTokenCount = 0,
                        generatedTokenCount = 0,
                        promptEvalDurationMs = 0.0,
                        generationDurationMs = 0.0,
                        totalDurationMs = metadata.modelLoadDurationMs + metadata.contextInitDurationMs,
                        promptProcessingSpeedTokPerSec = null,
                        generationSpeedTokPerSec = null,
                        peakRssBytes = memSnapshot.peakRssBytes,
                        currentRssBytes = memSnapshot.currentRssBytes,
                        availableSystemMemoryBytesAfter = memSnapshot.availableSystemMemoryBytes,
                        finishReason = null
                    )
                )

                _runtimeState.value = RuntimeState.Ready(modelInfo)
                pendingHandle = 0L
                RuntimeInitResult.Loaded(modelInfo)
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                releasePendingInitHandle(pendingHandle)
                val err = RuntimeError(
                    code = RuntimeErrorCode.CANCELLED,
                    message = ce.message ?: "Model initialization was cancelled.",
                    causeClassName = ce::class.java.name
                )
                _runtimeState.value = RuntimeState.Error(err, validatedFile.canonicalPath)
            }
            RuntimeInitResult.Failed(
                RuntimeError(
                    code = RuntimeErrorCode.CANCELLED,
                    message = ce.message ?: "Model initialization was cancelled.",
                    causeClassName = ce::class.java.name
                )
            )
        } catch (nre: NativeRuntimeException) {
            releasePendingInitHandle(pendingHandle)
            val err = RuntimeError(
                code = nre.errorCode,
                message = nre.message ?: "Native initialization failed.",
                causeClassName = nre::class.java.name
            )
            _runtimeState.value = RuntimeState.Error(err, validatedFile.canonicalPath)
            RuntimeInitResult.Failed(err)
        } catch (t: Throwable) {
            releasePendingInitHandle(pendingHandle)
            val err = RuntimeError(
                code = RuntimeErrorCode.NATIVE_LOAD_FAILED,
                message = t.message ?: "Unexpected failure initializing local model.",
                causeClassName = t::class.java.name
            )
            _runtimeState.value = RuntimeState.Error(err, validatedFile.canonicalPath)
            RuntimeInitResult.Failed(err)
        } finally {
            initializingHandle.set(0L)
        }
    }

    override fun generate(request: GenerationRequest): Flow<Token> = channelFlow {
        val stateAtEntry = _runtimeState.value
        if (stateAtEntry is RuntimeState.Closed) {
            throw AiRuntimeException(
                RuntimeError(RuntimeErrorCode.RUNTIME_CLOSED, "Runtime has been closed.")
            )
        }

        if (!generating.compareAndSet(false, true)) {
            throw AiRuntimeException(
                RuntimeError(
                    code = RuntimeErrorCode.RUNTIME_BUSY,
                    message = "Another generation is already in progress."
                )
            )
        }

        val latch = CountDownLatch(1)
        activeGenerationLatch.set(latch)

        var acquiredModelInfo: LoadedModelInfo? = null
        var acquiredConfig: RuntimeConfiguration? = null
        var acquiredHandle = 0L

        try {
            synchronized(nativeResourceLock) {
                val stateNow = _runtimeState.value
                val handle = activeHandle.get()
                val info = loadedModelInfo.get()
                val cfg = activeConfiguration.get()
                if (stateNow is RuntimeState.Closed) {
                    throw AiRuntimeException(
                        RuntimeError(RuntimeErrorCode.RUNTIME_CLOSED, "Runtime has been closed.")
                    )
                }
                if (stateNow !is RuntimeState.Ready || handle == 0L || info == null || cfg == null) {
                    throw AiRuntimeException(
                        RuntimeError(
                            code = RuntimeErrorCode.RUNTIME_NOT_READY,
                            message = "Runtime is not ready for generation (state=$stateNow)."
                        )
                    )
                }
                acquiredHandle = handle
                acquiredModelInfo = info
                acquiredConfig = cfg
                _runtimeState.value = RuntimeState.Generating(info.modelPath, request.requestId)
            }

            val modelInfo = requireNotNull(acquiredModelInfo)
            val config = requireNotNull(acquiredConfig)

            try {
                request.validate(config.contextLength)
            } catch (t: IllegalArgumentException) {
                throw AiRuntimeException(
                    RuntimeError(
                        code = RuntimeErrorCode.INVALID_REQUEST,
                        message = t.message ?: "Invalid generation request.",
                        causeClassName = t::class.java.name
                    ),
                    t
                )
            }

            val effectiveMaxTokens = request.maxOutputTokens ?: config.maxOutputTokens
            val effectiveSampling = request.sampling ?: config.sampling
            val orderedMessages = request.toOrderedMessages()

            nativeEngine.resetCancel(acquiredHandle)
            invokeOnClose {
                nativeEngine.cancel(acquiredHandle)
            }

            var lastTokenIndex = -1
            var terminalFailure: AiRuntimeException? = null
            var generationSummary: NativeGenerationSummary? = null

            val worker = launch(ioDispatcher) {
                try {
                    val summary = nativeEngine.generate(
                        handle = acquiredHandle,
                        messages = orderedMessages,
                        maxOutputTokens = effectiveMaxTokens,
                        sampling = effectiveSampling,
                        sink = object : NativeTokenSink {
                            override fun onToken(textBytes: ByteArray, tokenId: Int, index: Int): Boolean {
                                lastTokenIndex = index
                                val text = textBytes.decodeToString()
                                val emitted = trySendBlocking(
                                    Token(
                                        text = text,
                                        tokenId = tokenId,
                                        index = index,
                                        isFinal = false,
                                        finishReason = null
                                    )
                                )
                                if (emitted.isClosed) {
                                    nativeEngine.cancel(acquiredHandle)
                                    return false
                                }
                                return true
                            }
                        }
                    )
                    generationSummary = summary
                    updateMetricsFromSummary(modelInfo, config, request.requestId, summary)

                    if (summary.finishReason == FinishReason.ERROR) {
                        val err = RuntimeError(
                            code = RuntimeErrorCode.NATIVE_INFERENCE_FAILED,
                            message = summary.errorMessage ?: "Native inference ended in error."
                        )
                        terminalFailure = AiRuntimeException(err)
                    } else {
                        trySendBlocking(
                            Token(
                                text = "",
                                tokenId = -1,
                                index = lastTokenIndex + 1,
                                isFinal = true,
                                finishReason = summary.finishReason
                            )
                        )
                    }
                } catch (nre: NativeRuntimeException) {
                    val err = RuntimeError(
                        code = nre.errorCode,
                        message = nre.message ?: "Native inference failed.",
                        causeClassName = nre::class.java.name
                    )
                    terminalFailure = AiRuntimeException(err, nre)
                } catch (ce: CancellationException) {
                    nativeEngine.cancel(acquiredHandle)
                    throw ce
                } catch (t: Throwable) {
                    val err = RuntimeError(
                        code = RuntimeErrorCode.NATIVE_INFERENCE_FAILED,
                        message = t.message ?: "Unexpected failure during generation.",
                        causeClassName = t::class.java.name
                    )
                    terminalFailure = AiRuntimeException(err, t)
                }
            }

            try {
                worker.join()
            } catch (ce: CancellationException) {
                withContext(NonCancellable) {
                    nativeEngine.cancel(acquiredHandle)
                    if (_runtimeState.value is RuntimeState.Generating) {
                        _runtimeState.value = RuntimeState.Cancelling(modelInfo.modelPath, request.requestId)
                    }
                    worker.join()
                }
                throw ce
            }

            val failure = terminalFailure
            if (failure != null) {
                throw failure
            }

            if (generationSummary?.finishReason == FinishReason.CANCELLED) {
                currentCoroutineContext().ensureActive()
            }
        } catch (ae: AiRuntimeException) {
            if (_runtimeState.value !is RuntimeState.Closed) {
                when {
                    ae.error.code == RuntimeErrorCode.RUNTIME_NOT_READY -> Unit
                    ae.error.code == RuntimeErrorCode.INVALID_REQUEST && acquiredModelInfo != null -> {
                        _runtimeState.value = RuntimeState.Ready(requireNotNull(acquiredModelInfo))
                    }
                    else -> {
                        _runtimeState.value = RuntimeState.Error(ae.error, acquiredModelInfo?.modelPath)
                    }
                }
            }
            throw ae
        } finally {
            withContext(NonCancellable) {
                val info = acquiredModelInfo
                if (info != null && activeHandle.get() == acquiredHandle) {
                    val st = _runtimeState.value
                    if (st is RuntimeState.Generating || st is RuntimeState.Cancelling) {
                        _runtimeState.value = RuntimeState.Ready(info)
                    }
                }
                generating.set(false)
                activeGenerationLatch.compareAndSet(latch, null)
                latch.countDown()
            }
        }
    }

    override suspend fun cancel() {
        cancelRequestedDuringInit.set(true)
        val initHandle = initializingHandle.get()
        if (initHandle != 0L) {
            nativeEngine.cancel(initHandle)
        }
        val genHandle = activeHandle.get()
        if (genHandle != 0L) {
            val st = _runtimeState.value
            if (st is RuntimeState.Generating) {
                _runtimeState.compareAndSet(st, RuntimeState.Cancelling(st.modelPath, st.requestId))
            }
            nativeEngine.cancel(genHandle)
        }
    }

    override fun close() {
        cancelRequestedDuringInit.set(true)
        val initHandle = initializingHandle.get()
        if (initHandle != 0L) {
            nativeEngine.cancel(initHandle)
        }
        val currentHandle = activeHandle.get()
        if (currentHandle != 0L) {
            val st = _runtimeState.value
            if (st is RuntimeState.Generating) {
                _runtimeState.compareAndSet(st, RuntimeState.Cancelling(st.modelPath, st.requestId))
            }
            nativeEngine.cancel(currentHandle)
        }

        val latch = activeGenerationLatch.get()
        if (latch != null && latch.count > 0L) {
            runCatching { latch.await(CLOSE_AWAIT_SECONDS, TimeUnit.SECONDS) }
        }

        synchronized(nativeResourceLock) {
            releaseActiveNativeModel()
            _runtimeState.value = RuntimeState.Closed
        }
    }

    private fun releaseLoadedResourcesOnError(error: RuntimeError, previousPath: String?) {
        releaseActiveNativeModel()
        _runtimeState.value = RuntimeState.Error(error, previousPath)
    }

    private fun releasePendingInitHandle(handle: Long) {
        if (handle != 0L && handle != activeHandle.get()) {
            runCatching { nativeEngine.releaseHandle(handle) }
        }
        initializingHandle.compareAndSet(handle, 0L)
    }

    private fun releaseActiveNativeModel() {
        synchronized(nativeResourceLock) {
            val handle = activeHandle.getAndSet(0L)
            if (handle != 0L) {
                nativeEngine.cancel(handle)
                runCatching { nativeEngine.releaseHandle(handle) }
            }
            loadedModelInfo.set(null)
            activeConfiguration.set(null)
        }
    }

    private fun updateMetricsFromSummary(
        modelInfo: LoadedModelInfo,
        config: RuntimeConfiguration,
        requestId: String,
        summary: NativeGenerationSummary
    ) {
        val memSnapshot = memoryProvider.getProcessMemorySnapshot()
        val prev = latestMetrics.get()
        val ctxInitMs = prev?.takeIf { it.modelPath == modelInfo.modelPath }?.contextInitDurationMs ?: 0.0
        val peakRss = summary.peakRssBytes ?: memSnapshot.peakRssBytes
        val currRss = summary.currentRssBytes ?: memSnapshot.currentRssBytes

        latestMetrics.set(
            InferenceMetrics(
                modelPath = modelInfo.modelPath,
                requestId = requestId,
                modelLoadDurationMs = modelInfo.loadDurationMs,
                contextInitDurationMs = ctxInitMs,
                timeToFirstTokenMs = summary.timeToFirstTokenMs,
                promptTokenCount = summary.promptTokenCount,
                generatedTokenCount = summary.generatedTokenCount,
                promptEvalDurationMs = summary.promptEvalDurationMs,
                generationDurationMs = summary.generationDurationMs,
                totalDurationMs = summary.totalDurationMs,
                promptProcessingSpeedTokPerSec = MetricsCalculator.computePromptTokensPerSec(
                    promptTokenCount = summary.promptTokenCount,
                    promptEvalDurationMs = summary.promptEvalDurationMs
                ),
                generationSpeedTokPerSec = MetricsCalculator.computeGenerationTokensPerSec(
                    generatedTokenCount = summary.generatedTokenCount,
                    generationDurationMs = summary.generationDurationMs
                ),
                peakRssBytes = peakRss,
                currentRssBytes = currRss,
                availableSystemMemoryBytesAfter = memSnapshot.availableSystemMemoryBytes,
                finishReason = summary.finishReason
            )
        )
    }

    companion object {
        private const val CLOSE_AWAIT_SECONDS = 5L
    }
}
