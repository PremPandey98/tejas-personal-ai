package com.prem.tejas.ai.runtime.nativebridge

import com.prem.tejas.ai.runtime.ChatMessage
import com.prem.tejas.ai.runtime.FinishReason
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeError
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import com.prem.tejas.ai.runtime.SamplingParameters

/** Native metadata returned right after loading a GGUF model and initializing its context. */
data class NativeModelMetadata(
    val vocabSize: Int,
    val trainedContextLength: Int,
    val hasChatTemplate: Boolean,
    val kleidiAiEnabled: Boolean,
    val modelLoadDurationMs: Double,
    val contextInitDurationMs: Double
)

/** Native completion metrics captured at the end of a generation call. */
data class NativeGenerationSummary(
    val promptTokenCount: Int,
    val generatedTokenCount: Int,
    val timeToFirstTokenMs: Double?,
    val promptEvalDurationMs: Double,
    val generationDurationMs: Double,
    val totalDurationMs: Double,
    val finishReason: FinishReason,
    val peakRssBytes: Long?,
    val currentRssBytes: Long?,
    val errorMessage: String? = null
)

/** Incremental callback invoked synchronously on the calling native thread per generated piece. */
interface NativeTokenSink {
    /** Return `true` to continue decoding, or `false` to abort immediately. */
    fun onToken(textBytes: ByteArray, tokenId: Int, index: Int): Boolean
}

/** Runtime exception thrown by [LlamaNativeEngine] when a native operation fails. */
class NativeRuntimeException(
    val errorCode: RuntimeErrorCode,
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

/**
 * Internal seam separating the coroutine/Flow runtime from JNI/C++ calls so state machines,
 * cancellation races, and error handling can be deterministically verified on JVM and device.
 */
interface LlamaNativeEngine {
    fun isLibraryLoaded(): Boolean
    fun createHandle(): Long
    fun loadModel(handle: Long, modelPath: String, configuration: RuntimeConfiguration): NativeModelMetadata
    fun generate(
        handle: Long,
        messages: List<ChatMessage>,
        maxOutputTokens: Int,
        sampling: SamplingParameters,
        sink: NativeTokenSink
    ): NativeGenerationSummary
    fun cancel(handle: Long)
    fun resetCancel(handle: Long)
    fun releaseHandle(handle: Long)
}

/**
 * Production JNI bridge loading `libtejas_llama.so`.
 *
 * Native method parameters avoid passing unsafe JNI references across threads; every call uses
 * primitive types, `String`, arrays, and a stack-scoped `NativeTokenSink` callback.
 */
class JniLlamaNativeBridge : LlamaNativeEngine {

    override fun isLibraryLoaded(): Boolean = nativeLibraryLoadError == null

    override fun createHandle(): Long {
        ensureNativeLoaded()
        val handle = nativeCreateHandle()
        if (handle == 0L) {
            throw NativeRuntimeException(
                RuntimeErrorCode.NATIVE_LOAD_FAILED,
                "Failed allocating native llama runtime handle."
            )
        }
        return handle
    }

    override fun loadModel(
        handle: Long,
        modelPath: String,
        configuration: RuntimeConfiguration
    ): NativeModelMetadata {
        ensureNativeLoaded()
        return nativeLoadModel(
            handle = handle,
            modelPath = modelPath,
            nCtx = configuration.contextLength,
            nThreads = configuration.threadCount,
            nBatch = configuration.batchSize,
            useMmap = configuration.useMmap,
            flashAttnAuto = configuration.flashAttentionAuto
        ) ?: throw NativeRuntimeException(
            RuntimeErrorCode.NATIVE_LOAD_FAILED,
            "Native model initialization returned null."
        )
    }

    override fun generate(
        handle: Long,
        messages: List<ChatMessage>,
        maxOutputTokens: Int,
        sampling: SamplingParameters,
        sink: NativeTokenSink
    ): NativeGenerationSummary {
        ensureNativeLoaded()
        val roles = Array(messages.size) { i -> messages[i].role.wireRole }
        val contents = Array(messages.size) { i -> messages[i].content }
        return nativeGenerate(
            handle = handle,
            roles = roles,
            contents = contents,
            maxOutputTokens = maxOutputTokens,
            temperature = sampling.temperature,
            topP = sampling.topP,
            topK = sampling.topK,
            minP = sampling.minP,
            repeatPenalty = sampling.repeatPenalty,
            repeatLastN = sampling.repeatLastN,
            seed = sampling.seed,
            grammar = sampling.grammar,
            grammarRoot = sampling.grammarRoot,
            callback = sink
        ) ?: throw NativeRuntimeException(
            RuntimeErrorCode.NATIVE_INFERENCE_FAILED,
            "Native generation returned null summary."
        )
    }

    override fun cancel(handle: Long) {
        if (handle != 0L && nativeLibraryLoadError == null) {
            nativeCancel(handle)
        }
    }

    override fun resetCancel(handle: Long) {
        if (handle != 0L && nativeLibraryLoadError == null) {
            nativeResetCancel(handle)
        }
    }

    override fun releaseHandle(handle: Long) {
        if (handle != 0L && nativeLibraryLoadError == null) {
            nativeReleaseHandle(handle)
        }
    }

    private fun ensureNativeLoaded() {
        val err = nativeLibraryLoadError
        if (err != null) {
            throw NativeRuntimeException(
                RuntimeErrorCode.NATIVE_LOAD_FAILED,
                "Failed loading native library 'tejas_llama': ${err.message}",
                err
            )
        }
    }

    /** Called by JNI to construct [NativeModelMetadata] safely without string-based parsing. */
    @Suppress("unused")
    private external fun nativeCreateHandle(): Long

    private external fun nativeLoadModel(
        handle: Long,
        modelPath: String,
        nCtx: Int,
        nThreads: Int,
        nBatch: Int,
        useMmap: Boolean,
        flashAttnAuto: Boolean
    ): NativeModelMetadata?

    private external fun nativeGenerate(
        handle: Long,
        roles: Array<String>,
        contents: Array<String>,
        maxOutputTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        minP: Float,
        repeatPenalty: Float,
        repeatLastN: Int,
        seed: Int,
        grammar: String?,
        grammarRoot: String,
        callback: NativeTokenSink
    ): NativeGenerationSummary?

    private external fun nativeCancel(handle: Long)
    private external fun nativeResetCancel(handle: Long)
    private external fun nativeReleaseHandle(handle: Long)

    companion object {
        const val NATIVE_LIBRARY_NAME: String = "tejas_llama"

        private val nativeLibraryLoadError: Throwable? = try {
            System.loadLibrary(NATIVE_LIBRARY_NAME)
            null
        } catch (t: Throwable) {
            t
        }

        /** Static helper invoked from JNI to construct [NativeModelMetadata]. */
        @JvmStatic
        @Suppress("unused")
        fun createModelMetadata(
            vocabSize: Int,
            trainedContextLength: Int,
            hasChatTemplate: Boolean,
            kleidiAiEnabled: Boolean,
            modelLoadDurationMs: Double,
            contextInitDurationMs: Double
        ): NativeModelMetadata = NativeModelMetadata(
            vocabSize = vocabSize,
            trainedContextLength = trainedContextLength,
            hasChatTemplate = hasChatTemplate,
            kleidiAiEnabled = kleidiAiEnabled,
            modelLoadDurationMs = modelLoadDurationMs,
            contextInitDurationMs = contextInitDurationMs
        )

        /** Static helper invoked from JNI to construct [NativeGenerationSummary]. */
        @JvmStatic
        @Suppress("unused")
        fun createGenerationSummary(
            promptTokenCount: Int,
            generatedTokenCount: Int,
            hasFirstToken: Boolean,
            timeToFirstTokenMs: Double,
            promptEvalDurationMs: Double,
            generationDurationMs: Double,
            totalDurationMs: Double,
            finishReasonCode: Int,
            peakRssBytes: Long,
            currentRssBytes: Long,
            errorMessage: String?
        ): NativeGenerationSummary = NativeGenerationSummary(
            promptTokenCount = promptTokenCount,
            generatedTokenCount = generatedTokenCount,
            timeToFirstTokenMs = if (hasFirstToken && timeToFirstTokenMs >= 0.0) timeToFirstTokenMs else null,
            promptEvalDurationMs = promptEvalDurationMs,
            generationDurationMs = generationDurationMs,
            totalDurationMs = totalDurationMs,
            finishReason = FinishReason.entries.getOrElse(finishReasonCode) { FinishReason.ERROR },
            peakRssBytes = if (peakRssBytes > 0L) peakRssBytes else null,
            currentRssBytes = if (currentRssBytes > 0L) currentRssBytes else null,
            errorMessage = errorMessage
        )
    }
}

