package com.prem.tejas.ai.runtime.engine

import com.prem.tejas.ai.runtime.AiRuntimeException
import com.prem.tejas.ai.runtime.ChatMessage
import com.prem.tejas.ai.runtime.FinishReason
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import com.prem.tejas.ai.runtime.RuntimeInitResult
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.ai.runtime.SamplingParameters
import com.prem.tejas.ai.runtime.Token
import com.prem.tejas.ai.runtime.memory.MemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.memory.ProcessMemorySnapshot
import com.prem.tejas.ai.runtime.nativebridge.LlamaNativeEngine
import com.prem.tejas.ai.runtime.nativebridge.NativeGenerationSummary
import com.prem.tejas.ai.runtime.nativebridge.NativeModelMetadata
import com.prem.tejas.ai.runtime.nativebridge.NativeRuntimeException
import com.prem.tejas.ai.runtime.nativebridge.NativeTokenSink
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import com.prem.tejas.ai.runtime.validation.ModelFileValidatorTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class LlamaCppLocalModelRuntimeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var modelFileA: File
    private lateinit var modelFileB: File
    private lateinit var fakeEngine: FakeLlamaNativeEngine
    private lateinit var fakeMemory: FakeMemoryProvider
    private lateinit var runtime: LlamaCppLocalModelRuntime

    @Before
    fun setUp() {
        modelFileA = tempFolder.newFile("model_a.gguf").apply {
            writeBytes(ModelFileValidatorTest.buildGgufStub())
        }
        modelFileB = tempFolder.newFile("model_b.gguf").apply {
            writeBytes(ModelFileValidatorTest.buildGgufStub())
        }
        fakeEngine = FakeLlamaNativeEngine()
        fakeMemory = FakeMemoryProvider(availableBytes = 4_000_000_000L)
        runtime = LlamaCppLocalModelRuntime(
            nativeEngine = fakeEngine,
            modelFileValidator = ModelFileValidator(),
            memoryProvider = fakeMemory,
            ioDispatcher = Dispatchers.IO
        )
    }

    private fun testConfig(path: String = modelFileA.absolutePath, minFreeBytes: Long = 1_000_000_000L) =
        RuntimeConfiguration(
            modelPath = path,
            contextLength = 2048,
            threadCount = 4,
            minAvailableMemoryBytes = minFreeBytes
        )

    @Test
    fun `initializes cleanly and avoids redundant reloads on identical config`() = runBlocking {
        assertEquals(RuntimeState.Uninitialized, runtime.getRuntimeState())
        assertNull(runtime.getInferenceMetrics())

        val first = runtime.initialize(modelFileA.absolutePath, testConfig())
        assertTrue(first is RuntimeInitResult.Loaded)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
        assertEquals(1, fakeEngine.loadCount.get())
        assertNotNull(runtime.getInferenceMetrics())

        val second = runtime.initialize(modelFileA.absolutePath, testConfig())
        assertTrue(second is RuntimeInitResult.AlreadyLoaded)
        assertEquals(1, fakeEngine.loadCount.get())
    }

    @Test
    fun `switching to different model releases prior native model first`() = runBlocking {
        assertTrue(runtime.initialize(modelFileA.absolutePath, testConfig()) is RuntimeInitResult.Loaded)
        assertEquals(1, fakeEngine.liveHandles.size)

        val second = runtime.initialize(modelFileB.absolutePath, testConfig(modelFileB.absolutePath))
        assertTrue(second is RuntimeInitResult.Loaded)
        assertEquals(1, fakeEngine.releaseCount.get())
        assertEquals(1, fakeEngine.liveHandles.size)
        assertEquals(modelFileB.canonicalPath, (runtime.getRuntimeState() as RuntimeState.Ready).modelInfo.modelPath)
    }

    @Test
    fun `rejects insufficient memory gracefully without calling native load`() = runBlocking {
        fakeMemory.availableBytes = 500_000_000L
        val result = runtime.initialize(
            modelFileA.absolutePath,
            testConfig(minFreeBytes = 2_400_000_000L)
        )
        assertTrue(result is RuntimeInitResult.Failed)
        assertEquals(RuntimeErrorCode.INSUFFICIENT_MEMORY, (result as RuntimeInitResult.Failed).error.code)
        assertEquals(0, fakeEngine.loadCount.get())
        assertTrue(runtime.getRuntimeState() is RuntimeState.Error)
    }

    @Test
    fun `streams tokens incrementally and records separated metrics`() = runBlocking {
        fakeEngine.tokensToEmit = listOf("Hello", " ", "TEJAS", "!")
        runtime.initialize(modelFileA.absolutePath, testConfig())

        val collected = runtime.generate(GenerationRequest(userPrompt = "Greet user")).toList()

        assertEquals(5, collected.size)
        assertEquals(listOf("Hello", " ", "TEJAS", "!", ""), collected.map { it.text })
        assertFalse(collected[0].isFinal)
        assertTrue(collected.last().isFinal)
        assertEquals(FinishReason.EOS, collected.last().finishReason)
        assertEquals(RuntimeState.Ready::class, runtime.getRuntimeState()::class)

        val metrics = runtime.getInferenceMetrics()!!
        assertEquals(4, metrics.generatedTokenCount)
        assertEquals(24, metrics.promptTokenCount)
        assertNotNull(metrics.timeToFirstTokenMs)
        assertNotNull(metrics.promptProcessingSpeedTokPerSec)
        assertNotNull(metrics.generationSpeedTokPerSec)
        assertEquals(FinishReason.EOS, metrics.finishReason)
    }

    @Test
    fun `downstream flow take cancellation interrupts native loop cleanly`() = runBlocking {
        fakeEngine.tokensToEmit = listOf("t0", "t1", "t2", "t3", "t4", "t5")
        fakeEngine.tokenDelayMs = 25L
        runtime.initialize(modelFileA.absolutePath, testConfig())

        val partial = runtime.generate(GenerationRequest(userPrompt = "Long output"))
            .take(2)
            .toList()

        assertEquals(2, partial.size)
        assertTrue(fakeEngine.cancelCount.get() >= 1)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
    }

    @Test
    fun `explicit cancel during generation stops native generation cleanly`() = runBlocking {
        fakeEngine.tokensToEmit = (0 until 50).map { "tok$it " }
        fakeEngine.tokenDelayMs = 20L
        runtime.initialize(modelFileA.absolutePath, testConfig())

        val firstTokenLatch = CountDownLatch(1)
        fakeEngine.onAfterFirstToken = { firstTokenLatch.countDown() }

        val emitted = CopyOnWriteArrayList<Token>()
        val job = async(Dispatchers.Default) {
            runtime.generate(GenerationRequest(userPrompt = "Generate long text")).collect {
                emitted.add(it)
            }
        }

        assertTrue(firstTokenLatch.await(2, TimeUnit.SECONDS))
        runtime.cancel()
        job.await()

        assertTrue(emitted.size < 50)
        assertEquals(FinishReason.CANCELLED, emitted.last().finishReason)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
    }

    @Test
    fun `cancel during initialization aborts cleanly and recovers on retry`() = runBlocking {
        val initEntered = CountDownLatch(1)
        fakeEngine.blockLoadLatch = CountDownLatch(1)
        fakeEngine.onLoadEntered = { initEntered.countDown() }

        val initDeferred = async(Dispatchers.Default) {
            runtime.initialize(modelFileA.absolutePath, testConfig())
        }
        assertTrue(initEntered.await(2, TimeUnit.SECONDS))
        runtime.cancel()
        val result = initDeferred.await()

        assertTrue(result is RuntimeInitResult.Failed)
        assertEquals(RuntimeErrorCode.CANCELLED, (result as RuntimeInitResult.Failed).error.code)
        assertEquals(0, fakeEngine.liveHandles.size)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Error)

        fakeEngine.blockLoadLatch = null
        val recovered = runtime.initialize(modelFileA.absolutePath, testConfig())
        assertTrue(recovered is RuntimeInitResult.Loaded)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
    }

    @Test
    fun `concurrent generate call is rejected immediately without disrupting active stream`() = runBlocking {
        fakeEngine.tokensToEmit = listOf("one", "two", "three")
        fakeEngine.blockGenerateUntilLatch = CountDownLatch(1)
        runtime.initialize(modelFileA.absolutePath, testConfig())

        val genStarted = CountDownLatch(1)
        fakeEngine.onGenerateEntered = { genStarted.countDown() }

        val first = async(Dispatchers.Default) {
            runtime.generate(GenerationRequest(userPrompt = "First prompt")).toList()
        }
        assertTrue(genStarted.await(2, TimeUnit.SECONDS))

        try {
            runtime.generate(GenerationRequest(userPrompt = "Second prompt")).toList()
            fail("Expected RUNTIME_BUSY rejection for concurrent generation")
        } catch (ex: AiRuntimeException) {
            assertEquals(RuntimeErrorCode.RUNTIME_BUSY, ex.error.code)
        }

        fakeEngine.blockGenerateUntilLatch!!.countDown()
        val result = first.await()
        assertEquals(4, result.size)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
    }

    @Test
    fun `close while generating waits for native unwind before releasing handle and supports reload`() = runBlocking {
        fakeEngine.tokensToEmit = (0 until 100).map { "x$it" }
        fakeEngine.tokenDelayMs = 20L
        runtime.initialize(modelFileA.absolutePath, testConfig())

        val started = CountDownLatch(1)
        fakeEngine.onAfterFirstToken = { started.countDown() }

        val genJob = launch(Dispatchers.Default) {
            runCatching {
                runtime.generate(GenerationRequest(userPrompt = "Stream")).collect { }
            }
        }
        assertTrue(started.await(2, TimeUnit.SECONDS))

        runtime.close()
        genJob.join()

        assertFalse(fakeEngine.releasedWhileGenerating.get())
        assertEquals(RuntimeState.Closed, runtime.getRuntimeState())
        assertEquals(0, fakeEngine.liveHandles.size)

        // Repeated close is idempotent
        runtime.close()
        assertEquals(1, fakeEngine.releaseCount.get())

        // Generate after close fails cleanly
        try {
            runtime.generate(GenerationRequest(userPrompt = "After close")).toList()
            fail("Expected RUNTIME_CLOSED")
        } catch (ex: AiRuntimeException) {
            assertEquals(RuntimeErrorCode.RUNTIME_CLOSED, ex.error.code)
        }

        // Reload after close succeeds
        val reloaded = runtime.initialize(modelFileA.absolutePath, testConfig())
        assertTrue(reloaded is RuntimeInitResult.Loaded)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
    }

    @Test
    fun `error during load or inference recovers cleanly on next valid initialization`() = runBlocking {
        fakeEngine.failNextLoad = true
        val badLoad = runtime.initialize(modelFileA.absolutePath, testConfig())
        assertTrue(badLoad is RuntimeInitResult.Failed)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Error)

        fakeEngine.failNextLoad = false
        assertTrue(runtime.initialize(modelFileA.absolutePath, testConfig()) is RuntimeInitResult.Loaded)

        fakeEngine.failNextGenerate = true
        try {
            runtime.generate(GenerationRequest(userPrompt = "Will fail")).toList()
            fail("Expected native error exception")
        } catch (ex: AiRuntimeException) {
            assertEquals(RuntimeErrorCode.NATIVE_INFERENCE_FAILED, ex.error.code)
        }
        assertTrue(runtime.getRuntimeState() is RuntimeState.Error)

        fakeEngine.failNextGenerate = false
        val recovered = runtime.initialize(modelFileA.absolutePath, testConfig())
        assertTrue(recovered is RuntimeInitResult.Loaded)
    }

    @Test
    fun `generate when uninitialized fails cleanly without mutating Uninitialized state`() = runBlocking {
        try {
            runtime.generate(GenerationRequest(userPrompt = "No model")).toList()
            fail("Expected RUNTIME_NOT_READY")
        } catch (ex: AiRuntimeException) {
            assertEquals(RuntimeErrorCode.RUNTIME_NOT_READY, ex.error.code)
        }
        assertEquals(RuntimeState.Uninitialized, runtime.getRuntimeState())
    }

    private class FakeMemoryProvider(var availableBytes: Long?) : MemoryAvailabilityProvider {
        override fun getAvailableSystemMemoryBytes(): Long? = availableBytes
        override fun getProcessMemorySnapshot(): ProcessMemorySnapshot =
            ProcessMemorySnapshot(availableBytes, 1_500_000_000L, 1_200_000_000L)
    }

    private class FakeLlamaNativeEngine : LlamaNativeEngine {
        private val nextHandle = AtomicLong(1L)
        val liveHandles = CopyOnWriteArrayList<Long>()
        val cancelledHandles = ConcurrentHandleFlags()
        val activelyGenerating = AtomicBoolean(false)
        val releasedWhileGenerating = AtomicBoolean(false)

        val loadCount = AtomicInteger(0)
        val cancelCount = AtomicInteger(0)
        val releaseCount = AtomicInteger(0)

        var tokensToEmit: List<String> = listOf("ok")
        var tokenDelayMs: Long = 0L
        var failNextLoad: Boolean = false
        var failNextGenerate: Boolean = false

        var blockLoadLatch: CountDownLatch? = null
        var onLoadEntered: (() -> Unit)? = null
        var blockGenerateUntilLatch: CountDownLatch? = null
        var onGenerateEntered: (() -> Unit)? = null
        var onAfterFirstToken: (() -> Unit)? = null

        override fun isLibraryLoaded(): Boolean = true

        override fun createHandle(): Long {
            val h = nextHandle.getAndIncrement()
            liveHandles.add(h)
            return h
        }

        override fun loadModel(
            handle: Long,
            modelPath: String,
            configuration: RuntimeConfiguration
        ): NativeModelMetadata {
            loadCount.incrementAndGet()
            onLoadEntered?.invoke()
            blockLoadLatch?.await(2, TimeUnit.SECONDS)
            if (cancelledHandles.isCancelled(handle)) {
                throw NativeRuntimeException(RuntimeErrorCode.CANCELLED, "Load cancelled.")
            }
            if (failNextLoad) {
                throw NativeRuntimeException(RuntimeErrorCode.NATIVE_LOAD_FAILED, "Simulated native load failure.")
            }
            return NativeModelMetadata(
                vocabSize = 151936,
                trainedContextLength = 32768,
                hasChatTemplate = true,
                kleidiAiEnabled = true,
                modelLoadDurationMs = 12.5,
                contextInitDurationMs = 2.0
            )
        }

        override fun generate(
            handle: Long,
            messages: List<ChatMessage>,
            maxOutputTokens: Int,
            sampling: SamplingParameters,
            sink: NativeTokenSink
        ): NativeGenerationSummary {
            activelyGenerating.set(true)
            try {
                onGenerateEntered?.invoke()
                blockGenerateUntilLatch?.await(2, TimeUnit.SECONDS)

                if (failNextGenerate) {
                    return NativeGenerationSummary(
                        promptTokenCount = 12,
                        generatedTokenCount = 0,
                        timeToFirstTokenMs = null,
                        promptEvalDurationMs = 20.0,
                        generationDurationMs = 0.0,
                        totalDurationMs = 20.0,
                        finishReason = FinishReason.ERROR,
                        peakRssBytes = 1_500_000_000L,
                        currentRssBytes = 1_200_000_000L,
                        errorMessage = "Simulated native decode failure"
                    )
                }

                var emitted = 0
                for ((idx, text) in tokensToEmit.take(maxOutputTokens).withIndex()) {
                    if (cancelledHandles.isCancelled(handle)) {
                        return NativeGenerationSummary(
                            promptTokenCount = 24,
                            generatedTokenCount = emitted,
                            timeToFirstTokenMs = if (emitted > 0) 40.0 else null,
                            promptEvalDurationMs = 30.0,
                            generationDurationMs = 25.0,
                            totalDurationMs = 65.0,
                            finishReason = FinishReason.CANCELLED,
                            peakRssBytes = 1_500_000_000L,
                            currentRssBytes = 1_200_000_000L
                        )
                    }
                    if (tokenDelayMs > 0) Thread.sleep(tokenDelayMs)
                    val keepGoing = sink.onToken(text.toByteArray(Charsets.UTF_8), 100 + idx, idx)
                    emitted++
                    if (idx == 0) onAfterFirstToken?.invoke()
                    if (!keepGoing || cancelledHandles.isCancelled(handle)) {
                        return NativeGenerationSummary(
                            promptTokenCount = 24,
                            generatedTokenCount = emitted,
                            timeToFirstTokenMs = 40.0,
                            promptEvalDurationMs = 30.0,
                            generationDurationMs = 25.0,
                            totalDurationMs = 65.0,
                            finishReason = FinishReason.CANCELLED,
                            peakRssBytes = 1_500_000_000L,
                            currentRssBytes = 1_200_000_000L
                        )
                    }
                }
                val reason = if (tokensToEmit.size > maxOutputTokens) FinishReason.MAX_TOKENS else FinishReason.EOS
                return NativeGenerationSummary(
                    promptTokenCount = 24,
                    generatedTokenCount = emitted,
                    timeToFirstTokenMs = 150.0,
                    promptEvalDurationMs = 120.0,
                    generationDurationMs = 180.0,
                    totalDurationMs = 330.0,
                    finishReason = reason,
                    peakRssBytes = 1_500_000_000L,
                    currentRssBytes = 1_200_000_000L
                )
            } finally {
                activelyGenerating.set(false)
            }
        }

        override fun cancel(handle: Long) {
            cancelCount.incrementAndGet()
            cancelledHandles.set(handle, true)
            blockLoadLatch?.countDown()
        }

        override fun resetCancel(handle: Long) {
            cancelledHandles.set(handle, false)
        }

        override fun releaseHandle(handle: Long) {
            if (activelyGenerating.get()) {
                releasedWhileGenerating.set(true)
            }
            liveHandles.remove(handle)
            releaseCount.incrementAndGet()
        }

        class ConcurrentHandleFlags {
            private val flags = java.util.concurrent.ConcurrentHashMap<Long, Boolean>()
            fun set(handle: Long, v: Boolean) { flags[handle] = v }
            fun isCancelled(handle: Long): Boolean = flags[handle] == true
        }
    }
}

