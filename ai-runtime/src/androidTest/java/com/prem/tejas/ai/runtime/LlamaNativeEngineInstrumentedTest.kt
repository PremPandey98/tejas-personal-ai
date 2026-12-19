package com.prem.tejas.ai.runtime

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prem.tejas.ai.runtime.engine.LlamaCppLocalModelRuntime
import com.prem.tejas.ai.runtime.memory.AndroidMemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.nativebridge.JniLlamaNativeBridge
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Real-device JNI + llama.cpp verification suite.
 *
 * Tests 1 (library loading) & 9 (invalid model handling) always run unconditionally.
 * Tests 2..8 & 10 require an external GGUF test file (outside APK assets) passed via
 * `-e tejasModelPath <path>` or placed in `/data/local/tmp/tejas_ai_test/qwen2.5-1.5b-instruct-q4_k_m.gguf`,
 * and enforce Android Thermal Status == NONE (0) before starting inference.
 */
@RunWith(AndroidJUnit4::class)
class LlamaNativeEngineInstrumentedTest {

    private lateinit var context: Context
    private lateinit var bridge: JniLlamaNativeBridge
    private lateinit var memoryProvider: AndroidMemoryAvailabilityProvider
    private lateinit var runtime: LlamaCppLocalModelRuntime
    private var hostActivity: Activity? = null

    @Before
    fun setUp() {
        val instr = InstrumentationRegistry.getInstrumentation()
        context = instr.targetContext
        hostActivity = runCatching {
            instr.startActivitySync(
                Intent(context, TestHostActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            )
        }.getOrNull()
        bridge = JniLlamaNativeBridge()
        memoryProvider = AndroidMemoryAvailabilityProvider(context)
        runtime = LlamaCppLocalModelRuntime(
            nativeEngine = bridge,
            modelFileValidator = ModelFileValidator(),
            memoryProvider = memoryProvider
        )
    }

    @After
    fun tearDown() {
        runtime.close()
        hostActivity?.let { act ->
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                if (!act.isFinishing && !act.isDestroyed) {
                    act.finish()
                }
            }
        }
    }

    @Test
    fun nativeLibraryLoadsCleanly() {
        assertTrue("libtejas_llama.so must load cleanly on ARM64", bridge.isLibraryLoaded())
    }

    @Test
    fun invalidAndCorruptModelsFailGracefullyWithoutCrash() = runBlocking {
        val missingResult = runtime.initialize("/data/local/tmp/does_not_exist_12345.gguf")
        assertTrue(missingResult is RuntimeInitResult.Failed)
        assertEquals(RuntimeErrorCode.MODEL_NOT_FOUND, (missingResult as RuntimeInitResult.Failed).error.code)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Error)

        val badFile = File(context.cacheDir, "corrupt_stub.gguf").apply {
            writeBytes(ByteArray(1024) { 0x55 })
        }
        try {
            val badResult = runtime.initialize(badFile.absolutePath)
            assertTrue(badResult is RuntimeInitResult.Failed)
            assertEquals(RuntimeErrorCode.INVALID_MODEL_FILE, (badResult as RuntimeInitResult.Failed).error.code)
            assertTrue(runtime.getRuntimeState() is RuntimeState.Error)
        } finally {
            badFile.delete()
        }
    }

    @Test
    fun realDeviceFullInferenceLifecycleAndCancellation() = runBlocking {
        val modelPath = resolveStagedModelPath()
        assumeTrue("Skipping real-model device test; no staged GGUF found at $modelPath", modelPath != null && File(modelPath).exists())
        val validPath = requireNotNull(modelPath)

        val thermalStatus = readThermalStatus()
        assumeTrue("Thermal safety gate requires NONE (0); current thermal=$thermalStatus", thermalStatus == 0)

        val memBefore = memoryProvider.getProcessMemorySnapshot()
        val cfg = RuntimeConfiguration(
            modelPath = validPath,
            contextLength = 2048,
            threadCount = 4,
            maxOutputTokens = 64,
            sampling = SamplingParameters(temperature = 0.0f)
        )

        // 1. Model initialization
        Log.i(TAG, "STEP_1 initializing $validPath thermal=$thermalStatus")
        val initRes = runtime.initialize(validPath, cfg)
        assertTrue("Expected Loaded but got $initRes", initRes is RuntimeInitResult.Loaded)
        val info = (initRes as RuntimeInitResult.Loaded).modelInfo
        Log.i(TAG, "STEP_1_DONE loadMs=${info.loadDurationMs} vocab=${info.vocabSize} kleidiAi=${info.kleidiAiEnabled}")
        assertTrue("KleidiAI should be enabled in ARM64 build", info.kleidiAiEnabled)
        assertTrue("Expected positive vocabSize", info.vocabSize > 1000)

        // Repeated initialize returns AlreadyLoaded without double-loading
        assertTrue(runtime.initialize(validPath, cfg) is RuntimeInitResult.AlreadyLoaded)

        // 2 & 3. Short prompt inference + streaming verification
        Log.i(TAG, "STEP_2 generating short prompt")
        val tokens1 = runtime.generate(
            GenerationRequest(
                systemPrompt = "You are concise.",
                userPrompt = "Reply with exactly three words: Local AI works.",
                maxOutputTokens = 24
            )
        ).toList()

        val textTokens1 = tokens1.filter { !it.isFinal }
        assertTrue("Expected multiple streamed chunks, got ${textTokens1.size}", textTokens1.size >= 2)
        assertTrue(tokens1.last().isFinal)
        val output1 = textTokens1.joinToString("") { it.text }.trim()
        assertTrue("Expected non-empty model text output", output1.isNotEmpty())
        val metrics1 = requireNotNull(runtime.getInferenceMetrics())
        assertTrue(metrics1.promptTokenCount > 0)
        assertTrue(metrics1.generatedTokenCount > 0)
        assertNotNull(metrics1.timeToFirstTokenMs)
        Log.i(TAG, "PASS1 output='$output1' ppTps=${metrics1.promptProcessingSpeedTokPerSec} tgTps=${metrics1.generationSpeedTokPerSec} peakRss=${metrics1.peakRssBytes}")

        // 4. Repeated generation on same model cleanly resets KV cache
        val tokens2 = runtime.generate(
            GenerationRequest(
                userPrompt = "What is 2 + 2? Answer with the digit only.",
                maxOutputTokens = 16
            )
        ).toList()
        val output2 = tokens2.filter { !it.isFinal }.joinToString("") { it.text }.trim()
        assertTrue("Second turn output was empty", output2.contains("4"))

        // 5. Mid-generation cancellation check
        val cancelGate = CountDownLatch(1)
        val streamedDuringCancel = CopyOnWriteArrayList<Token>()
        val cancelJob = async(Dispatchers.Default) {
            runtime.generate(
                GenerationRequest(
                    userPrompt = "Count slowly from 1 to 100 separated by commas.",
                    maxOutputTokens = 128
                )
            ).collect { tok ->
                streamedDuringCancel.add(tok)
                if (!tok.isFinal && streamedDuringCancel.size >= 4) {
                    cancelGate.countDown()
                }
            }
        }
        assertTrue("Timed out waiting for 4th token before cancel", cancelGate.await(15, TimeUnit.SECONDS))
        runtime.cancel()
        cancelJob.await()
        assertTrue(streamedDuringCancel.isNotEmpty())
        assertEquals(FinishReason.CANCELLED, streamedDuringCancel.last().finishReason)
        assertTrue(runtime.getRuntimeState() is RuntimeState.Ready)
        Log.i(TAG, "CANCEL_PASS stopped at ${streamedDuringCancel.size} emissions (<128)")

        val memLoaded = memoryProvider.getProcessMemorySnapshot()

        // 6. Close releases model memory cleanly
        Log.i(TAG, "STEP_6 closing runtime")
        runtime.close()
        assertEquals(RuntimeState.Closed, runtime.getRuntimeState())

        val memClosed = memoryProvider.getProcessMemorySnapshot()
        Log.i(
            TAG,
            "RSS_MB before=${(memBefore.currentRssBytes ?: 0) / (1024 * 1024)} " +
                "loaded=${(memLoaded.currentRssBytes ?: 0) / (1024 * 1024)} " +
                "afterClose=${(memClosed.currentRssBytes ?: 0) / (1024 * 1024)}"
        )
        if (memLoaded.currentRssBytes != null && memClosed.currentRssBytes != null) {
            assertTrue(
                "Expected RSS to drop after close() (loaded=${memLoaded.currentRssBytes}, afterClose=${memClosed.currentRssBytes})",
                memClosed.currentRssBytes < memLoaded.currentRssBytes
            )
        }

        // 7. Reload after close succeeds and runs inference cleanly
        Log.i(TAG, "STEP_7 reloading after close")
        val reloaded = runtime.initialize(validPath, cfg)
        Log.i(TAG, "STEP_7A initResult=$reloaded")
        assertTrue(reloaded is RuntimeInitResult.Loaded)
        Log.i(TAG, "STEP_7B generating Say OK")
        val tokens3 = runtime.generate(
            GenerationRequest(userPrompt = "Say OK.", maxOutputTokens = 8)
        ).toList()
        Log.i(TAG, "STEP_7C done count=${tokens3.size}")
        assertFalse(tokens3.isEmpty())
    }

    private fun resolveStagedModelPath(): String? {
        val args = InstrumentationRegistry.getArguments()
        val fromArgs = args.getString("tejasModelPath")
        if (!fromArgs.isNullOrBlank()) return fromArgs
        val candidates = listOf(
            File(context.filesDir, "tejas_test_model.gguf"),
            File(context.cacheDir, "tejas_test_model.gguf"),
            File("/data/local/tmp/tejas_ai_test/qwen2.5-1.5b-instruct-q4_k_m.gguf")
        )
        return candidates.firstOrNull { it.exists() && it.canRead() }?.absolutePath
    }

    private fun readThermalStatus(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val pm = context.getSystemService(PowerManager::class.java) ?: return -1
        return pm.currentThermalStatus
    }

    companion object {
        private const val TAG = "TejasLlamaInstrTest"
    }
}

