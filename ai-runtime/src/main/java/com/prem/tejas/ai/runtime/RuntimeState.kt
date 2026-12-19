package com.prem.tejas.ai.runtime

/** Metadata describing the currently loaded GGUF model. */
data class LoadedModelInfo(
    val modelPath: String,
    val fileSizeBytes: Long,
    val ggufVersion: Int,
    val tensorCount: Long,
    val contextLength: Int,
    val threadCount: Int,
    val vocabSize: Int,
    val trainedContextLength: Int,
    val hasChatTemplate: Boolean,
    val kleidiAiEnabled: Boolean,
    val loadDurationMs: Double
)

/** Categorized non-crashing error codes produced by [LocalModelRuntime]. */
enum class RuntimeErrorCode {
    INVALID_CONFIGURATION,
    INVALID_REQUEST,
    INVALID_MODEL_FILE,
    MODEL_NOT_FOUND,
    MODEL_UNREADABLE,
    INSUFFICIENT_MEMORY,
    CANCELLED,
    RUNTIME_BUSY,
    RUNTIME_NOT_READY,
    RUNTIME_CLOSED,
    CONTEXT_LIMIT_EXCEEDED,
    NATIVE_LOAD_FAILED,
    NATIVE_INFERENCE_FAILED
}

/** Structured error payload surfaced through [RuntimeState.Error] and [AiRuntimeException]. */
data class RuntimeError(
    val code: RuntimeErrorCode,
    val message: String,
    val recoverable: Boolean = true,
    val causeClassName: String? = null
)

/** Checked runtime exception carrying a structured [RuntimeError]. */
class AiRuntimeException(
    val error: RuntimeError,
    cause: Throwable? = null
) : IllegalStateException("[${error.code}] ${error.message}", cause)

/** Outcome of [LocalModelRuntime.initialize]. */
sealed interface RuntimeInitResult {
    data class Loaded(val modelInfo: LoadedModelInfo) : RuntimeInitResult
    data class AlreadyLoaded(val modelInfo: LoadedModelInfo) : RuntimeInitResult
    data class Failed(val error: RuntimeError) : RuntimeInitResult
}

/** Observable lifecycle states of [LocalModelRuntime]. */
sealed interface RuntimeState {
    data object Uninitialized : RuntimeState
    data class Initializing(val modelPath: String) : RuntimeState
    data class Ready(val modelInfo: LoadedModelInfo) : RuntimeState
    data class Generating(val modelPath: String, val requestId: String) : RuntimeState
    data class Cancelling(val modelPath: String, val requestId: String) : RuntimeState
    data class Error(
        val error: RuntimeError,
        val previousModelPath: String? = null
    ) : RuntimeState
    data object Closed : RuntimeState
}

